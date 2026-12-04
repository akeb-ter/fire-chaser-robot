package com.firechaser.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress

data class DiscoveryResult(
    val resolvedHost: String,
    val port: Int,
    val sourceLabel: String,
    val boundNetwork: Network?
)

class MdnsResolver(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val nsdManager =
        appContext.getSystemService(Context.NSD_SERVICE) as NsdManager

    @Suppress("DEPRECATION")
    suspend fun resolveEsp32(
        hostname: String,
        preferredPort: Int,
        fallbackHost: String
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        val cleanHost = hostname.trim().lowercase().removeSuffix(".local").ifEmpty { "firechaser" }
        val cleanFallback = fallbackHost.trim().ifEmpty { "192.168.4.1" }

        // 1. Obtain active Wi-Fi Network so SoftAP traffic is never routed via cellular data
        val wifiNetwork = findOrRequestWifiNetwork()

        // 2. Try Android NsdManager discovery for _firechaser._tcp or _ws._tcp matching hostname
        val nsdHit = discoverViaNsd(cleanHost, preferredPort, timeoutMs = 1500L)
        if (nsdHit != null) {
            return@withContext nsdHit.copy(boundNetwork = wifiNetwork)
        }

        // 3. Fallback: try direct <hostname>.local DNS resolution (works on Android 12+ mDNS resolver)
        val dotLocalHost = "$cleanHost.local"
        val resolvedDotLocal = resolveViaSystemDns(dotLocalHost, wifiNetwork)
        if (resolvedDotLocal != null) {
            return@withContext DiscoveryResult(
                resolvedHost = resolvedDotLocal,
                port = preferredPort,
                sourceLabel = "mDNS ($dotLocalHost)",
                boundNetwork = wifiNetwork
            )
        }

        // 4. Final deterministic fallback: SoftAP gateway IP (192.168.4.1)
        DiscoveryResult(
            resolvedHost = cleanFallback,
            port = preferredPort,
            sourceLabel = "AP Fallback ($cleanFallback)",
            boundNetwork = wifiNetwork
        )
    }

    private suspend fun findOrRequestWifiNetwork(): Network? {
        // Fast check of existing Wi-Fi network
        val current = connectivityManager.allNetworks.firstOrNull { net ->
            val caps = connectivityManager.getNetworkCapabilities(net)
            caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }
        if (current != null) return current

        val deferred = CompletableDeferred<Network?>()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                deferred.complete(network)
            }

            override fun onUnavailable() {
                deferred.complete(null)
            }
        }

        return try {
            connectivityManager.requestNetwork(request, callback)
            withTimeoutOrNull(800L) { deferred.await() }
        } catch (_: Exception) {
            null
        } finally {
            try {
                connectivityManager.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun discoverViaNsd(
        targetHost: String,
        defaultPort: Int,
        timeoutMs: Long
    ): DiscoveryResult? {
        return discoverServiceType("_firechaser._tcp.", targetHost, defaultPort, timeoutMs)
            ?: discoverServiceType("_ws._tcp.", targetHost, defaultPort, timeoutMs / 2)
    }

    @Suppress("DEPRECATION")
    private suspend fun discoverServiceType(
        serviceType: String,
        targetHost: String,
        defaultPort: Int,
        timeoutMs: Long
    ): DiscoveryResult? {
        val resultDeferred = CompletableDeferred<DiscoveryResult?>()
        var discoveryListener: NsdManager.DiscoveryListener? = null

        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                // Keep waiting for other candidates until timeout
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                val hostAddr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    serviceInfo.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                        ?: serviceInfo.hostAddresses.firstOrNull()?.hostAddress
                } else {
                    serviceInfo.host?.hostAddress
                }
                if (!hostAddr.isNullOrBlank()) {
                    val port = if (serviceInfo.port > 0) serviceInfo.port else defaultPort
                    resultDeferred.complete(
                        DiscoveryResult(
                            resolvedHost = hostAddr,
                            port = port,
                            sourceLabel = "NSD mDNS (${serviceInfo.serviceName})",
                            boundNetwork = null
                        )
                    )
                }
            }
        }

        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                val nameLower = service.serviceName.lowercase()
                if (nameLower.contains(targetHost) || serviceType.startsWith("_firechaser")) {
                    try {
                        nsdManager.resolveService(service, resolveListener)
                    } catch (_: Exception) {
                    }
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                resultDeferred.complete(null)
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

        return try {
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            withTimeoutOrNull(timeoutMs) { resultDeferred.await() }
        } catch (_: Exception) {
            null
        } finally {
            try {
                nsdManager.stopServiceDiscovery(discoveryListener)
            } catch (_: Exception) {
            }
        }
    }

    private fun resolveViaSystemDns(fqdn: String, wifiNetwork: Network?): String? {
        return try {
            val addrs: Array<InetAddress> = if (wifiNetwork != null) {
                wifiNetwork.getAllByName(fqdn)
            } else {
                InetAddress.getAllByName(fqdn)
            }
            addrs.firstOrNull { it is Inet4Address }?.hostAddress
                ?: addrs.firstOrNull()?.hostAddress
        } catch (_: Exception) {
            null
        }
    }
}

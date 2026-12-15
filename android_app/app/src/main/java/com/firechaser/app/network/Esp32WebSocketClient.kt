package com.firechaser.app.network

import android.net.Network
import com.firechaser.app.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.*
import org.json.JSONObject
import java.net.InetAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/**
 * Low-latency WebSocket transport to ESP32 FireChaser controller:
 *  - TCP_NODELAY enabled (no Nagle buffering on drive/pump packets)
 *  - Binds sockets to the resolved Wi-Fi Network so SoftAP traffic bypasses cellular
 *  - Single unified listener (prevents duplicate sockets on reconnect)
 *  - Tracks live RTT ping/pong, telemetry Hz, RX/TX counts, and ring-buffer JSON logs
 */
class Esp32WebSocketClient(
    private val coroutineScope: CoroutineScope
) {
    private var boundWifiNetwork: Network? = null
    private var okHttpClient: OkHttpClient = buildClient(null)

    private var webSocket: WebSocket? = null
    private var isIntentionalDisconnect = false
    private var reconnectJob: Job? = null
    private var pingJob: Job? = null

    private var currentHost: String = "192.168.4.1"
    private var currentPort: Int = 81
    private var currentDiscoverySource: String = "Default"
    private var currentUrl: String = "ws://192.168.4.1:81"

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _telemetry = MutableStateFlow(RobotTelemetry())
    val telemetry: StateFlow<RobotTelemetry> = _telemetry.asStateFlow()

    private val _diagnostics = MutableStateFlow(ConnectionDiagnostics())
    val diagnostics: StateFlow<ConnectionDiagnostics> = _diagnostics.asStateFlow()

    private val _syncedConfig = MutableSharedFlow<Pair<String, JSONObject>>(extraBufferCapacity = 16)
    val syncedConfig: SharedFlow<Pair<String, JSONObject>> = _syncedConfig.asSharedFlow()

    private val _logs = MutableStateFlow<List<WebSocketLogEntry>>(emptyList())
    val logs: StateFlow<List<WebSocketLogEntry>> = _logs.asStateFlow()

    private val logSeq = AtomicLong(0L)
    private val logBuffer = ArrayDeque<WebSocketLogEntry>(80)
    private var logPaused = false

    private var lastRxWindowStartMs = System.currentTimeMillis()
    private var rxInWindowCount = 0
    private var totalRx = 0L
    private var totalTx = 0L

    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private fun buildClient(network: Network?): OkHttpClient {
        val lowLatencyFactory = object : SocketFactory() {
            private val delegate = network?.socketFactory ?: getDefault()

            private fun tune(s: Socket): Socket = s.apply {
                try {
                    tcpNoDelay = true
                } catch (_: Exception) {
                }
            }

            override fun createSocket(): Socket = tune(delegate.createSocket())
            override fun createSocket(host: String?, port: Int): Socket = tune(delegate.createSocket(host, port))
            override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
                tune(delegate.createSocket(host, port, localHost, localPort))
            override fun createSocket(host: InetAddress?, port: Int): Socket = tune(delegate.createSocket(host, port))
            override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
                tune(delegate.createSocket(address, port, localAddress, localPort))
        }

        return OkHttpClient.Builder()
            .socketFactory(lowLatencyFactory)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(5, TimeUnit.SECONDS)
            .build()
    }

    fun setDiscoveringState(label: String) {
        _connectionStatus.value = ConnectionStatus.DISCOVERING
        _diagnostics.value = _diagnostics.value.copy(
            discoverySource = label,
            lastError = null
        )
        appendLog("SYS", "Discovering ESP32 ($label)...")
    }

    fun setLogsPaused(paused: Boolean) {
        logPaused = paused
    }

    fun clearLogs() {
        synchronized(logBuffer) {
            logBuffer.clear()
            _logs.value = emptyList()
        }
    }

    fun connect(
        host: String,
        port: Int = 81,
        sourceLabel: String = "Manual Host",
        wifiNetwork: Network? = null
    ) {
        reconnectJob?.cancel()
        isIntentionalDisconnect = false

        currentHost = host.ifBlank { "192.168.4.1" }
        currentPort = port
        currentDiscoverySource = sourceLabel
        currentUrl = "ws://$currentHost:$currentPort"

        if (wifiNetwork != boundWifiNetwork) {
            boundWifiNetwork = wifiNetwork
            okHttpClient = buildClient(wifiNetwork)
        }

        _connectionStatus.value = ConnectionStatus.CONNECTING
        _diagnostics.value = _diagnostics.value.copy(
            resolvedUri = currentUrl,
            discoverySource = currentDiscoverySource,
            boundWifi = (boundWifiNetwork != null),
            lastError = null
        )

        openSocket()
    }

    private fun openSocket() {
        pingJob?.cancel()
        webSocket?.cancel()
        webSocket = null

        val request = Request.Builder().url(currentUrl).build()
        appendLog("SYS", "Connecting -> $currentUrl ($currentDiscoverySource)")

        webSocket = okHttpClient.newWebSocket(request, createListener())
    }

    private fun createListener(): WebSocketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            _connectionStatus.value = ConnectionStatus.CONNECTED
            _diagnostics.value = _diagnostics.value.copy(lastError = null)
            appendLog("SYS", "Connected ($currentUrl)")
            startPingLoop()
            requestSettingsSync()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleIncomingMessage(text)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            pingJob?.cancel()
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            pingJob?.cancel()
            appendLog("SYS", "Disconnected ($code ${reason.ifBlank { "closed" }})")
            scheduleReconnect()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            pingJob?.cancel()
            val err = t.message ?: "Socket failure"
            _diagnostics.value = _diagnostics.value.copy(lastError = err)
            appendLog("SYS", "Failure: $err")
            scheduleReconnect()
        }
    }

    fun disconnect() {
        isIntentionalDisconnect = true
        reconnectJob?.cancel()
        pingJob?.cancel()
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        _connectionStatus.value = ConnectionStatus.DISCONNECTED
        appendLog("SYS", "Disconnected by app")
    }

    private fun scheduleReconnect() {
        if (isIntentionalDisconnect) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = coroutineScope.launch {
            delay(2500)
            if (!isIntentionalDisconnect && _connectionStatus.value == ConnectionStatus.DISCONNECTED) {
                _connectionStatus.value = ConnectionStatus.CONNECTING
                openSocket()
            }
        }
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = coroutineScope.launch {
            while (isActive && _connectionStatus.value == ConnectionStatus.CONNECTED) {
                sendPing(System.currentTimeMillis())
                delay(2000)
            }
        }
    }

    private fun handleIncomingMessage(jsonString: String) {
        totalRx++
        rxInWindowCount++

        val nowMs = System.currentTimeMillis()
        val elapsed = nowMs - lastRxWindowStartMs
        val hz = if (elapsed >= 1000L) {
            val computed = (rxInWindowCount * 1000f) / elapsed.toFloat()
            rxInWindowCount = 0
            lastRxWindowStartMs = nowMs
            computed
        } else {
            _diagnostics.value.telemetryHz
        }

        try {
            val json = JSONObject(jsonString)
            val msgType = json.optString("type", "telemetry")

            when (msgType) {
                "pong" -> {
                    val sentTs = json.optLong("ts", 0L)
                    if (sentTs > 0L) {
                        val rtt = (nowMs - sentTs).coerceAtLeast(0L)
                        _diagnostics.value = _diagnostics.value.copy(
                            lastRttMs = rtt,
                            packetsRx = totalRx,
                            telemetryHz = hz
                        )
                    }
                    return // Keep noisy ping/pong out of raw JSON log
                }

                "config_sync", "settings_ack" -> {
                    appendLog("RX", jsonString)
                    _syncedConfig.tryEmit(msgType to json)
                }

                else -> {
                    val updated = RobotTelemetry(
                        mode = json.optString("mode", "AUTO"),
                        state = json.optString("state", "IDLE_SCAN"),
                        flameLeft = json.optInt("flame_l", 4095),
                        flameCenter = json.optInt("flame_c", 4095),
                        flameRight = json.optInt("flame_r", 4095),
                        flameCloseDetected = json.optBoolean("flame_close", false),
                        flameClosePinHigh = json.optInt("flame_close_pin", 1) != 0,
                        smokeLevel = json.optInt("smoke", 0),
                        isPumpActive = json.optBoolean("pump", false),
                        servoAngle = RobotTelemetry.clampServoAngle(json.optInt("servo", RobotTelemetry.SERVO_CENTER_ANGLE)),
                        isServoSweeping = json.optBoolean("servo_sweep", false),
                        fireDurationSec = json.optDouble("fire_dur", 0.0).toFloat(),
                        isAlarmTriggered = json.optBoolean("alarm", false),
                        escalation = json.optString("escalation", "OPTION_1"),
                        leftMotorDir = json.optInt("l_dir", 0),
                        rightMotorDir = json.optInt("r_dir", 0),
                        inPinsMask = json.optInt("in_pins", 0),
                        turningLogic = json.optString("turn_logic", "DIFF_ARC"),
                        relayPinHigh = json.optInt("relay_pin", 1) != 0,
                        buzzerActive = json.optBoolean("buzzer_active", false),
                        pumpRunSec = json.optDouble("pump_run_s", 0.0).toFloat(),
                        uptimeMs = json.optLong("uptime_ms", 0L),
                        wifiRssi = json.optInt("rssi", 0),
                        wifiMode = json.optString("wifi_mode", "AP"),
                        apIp = json.optString("ap_ip", "192.168.4.1"),
                        staConnected = json.optBoolean("sta_connected", false),
                        staIp = json.optString("sta_ip", ""),
                        heartbeatAgeMs = json.optLong("hb_age_ms", 0L)
                    )
                    _telemetry.value = updated
                    _diagnostics.value = _diagnostics.value.copy(
                        telemetryHz = hz,
                        packetsRx = totalRx
                    )
                    // Log telemetry periodically (every ~10th packet) so log remains readable
                    if (totalRx % 10L == 1L) {
                        appendLog("RX", jsonString)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun sendDriveCommand(fwd: Boolean, back: Boolean, left: Boolean, right: Boolean) {
        val json = JSONObject().apply {
            put("cmd", "drive")
            put("fwd", fwd)
            put("back", back)
            put("left", left)
            put("right", right)
        }
        sendText(json.toString(), skipLog = true)
    }

    fun sendSetMode(mode: String) {
        val json = JSONObject().apply {
            put("cmd", "set_mode")
            put("mode", mode)
        }
        sendText(json.toString())
    }

    fun sendPumpToggle(enable: Boolean) {
        val json = JSONObject().apply {
            put("cmd", "pump")
            put("state", enable)
        }
        sendText(json.toString())
    }

    fun sendServoAngle(angle: Int, skipLog: Boolean = false) {
        val clamped = RobotTelemetry.clampServoAngle(angle)
        val json = JSONObject().apply {
            put("cmd", "servo")
            put("angle", clamped)
        }
        sendText(json.toString(), skipLog = skipLog)
    }

    fun sendServoSweep(enabled: Boolean) {
        val json = JSONObject().apply {
            put("cmd", "servo_sweep")
            put("enabled", enabled)
        }
        sendText(json.toString())
    }

    fun sendSettings(settings: AppSettings, updateStaPass: Boolean) {
        val escStr = if (settings.escalation == EscalationOption.OPTION_2) "OPTION_2" else "OPTION_1"
        val json = JSONObject().apply {
            put("cmd", "settings")
            put("invert_left", settings.invertLeftMotors)
            put("invert_right", settings.invertRightMotors)
            put("swap_channels", settings.swapMotorChannels)
            put("turn_logic", settings.turningLogic.wireValue)
            put("retreat_ms", settings.retreatDurationMs)
            put("heartbeat_ms", settings.heartbeatTimeoutMs)
            put("relay_active_low", settings.relayActiveLow)
            put("close_active_low", settings.flameCloseActiveLow)
            put("pump_max_sec", settings.pumpMaxRunSec)
            put("timeout_sec", settings.fireTimeoutSec)
            put("escalation", escStr)
            put("buzzer_enabled", settings.buzzerEnabled)
            put("mdns_host", settings.normalizedMdnsHost)
            put("sta_ssid", settings.wifiStaSsid.trim())
            put("sta_pass", settings.wifiStaPassword)
            put("update_sta_pass", updateStaPass)
        }
        sendText(json.toString())
    }

    fun requestSettingsSync() {
        val json = JSONObject().apply {
            put("cmd", "get_settings")
        }
        sendText(json.toString())
    }

    fun sendSilenceAlarm() {
        val json = JSONObject().apply {
            put("cmd", "silence_alarm")
        }
        sendText(json.toString())
    }

    private fun sendPing(ts: Long) {
        val json = JSONObject().apply {
            put("cmd", "ping")
            put("ts", ts)
        }
        sendText(json.toString(), skipLog = true)
    }

    private fun sendText(text: String, skipLog: Boolean = false) {
        if (_connectionStatus.value == ConnectionStatus.CONNECTED) {
            val sent = webSocket?.send(text) ?: false
            if (sent) {
                totalTx++
                _diagnostics.value = _diagnostics.value.copy(packetsTx = totalTx)
                if (!skipLog) appendLog("TX", text)
            }
        }
    }

    private fun appendLog(direction: String, payload: String) {
        if (logPaused) return
        val entry = WebSocketLogEntry(
            id = logSeq.incrementAndGet(),
            timestampLabel = timeFmt.format(Date()),
            direction = direction,
            payload = payload
        )
        synchronized(logBuffer) {
            if (logBuffer.size >= 80) logBuffer.removeFirst()
            logBuffer.addLast(entry)
            _logs.value = logBuffer.toList().asReversed()
        }
    }
}

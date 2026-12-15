package com.firechaser.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.firechaser.app.model.*
import com.firechaser.app.network.Esp32WebSocketClient
import com.firechaser.app.network.MdnsResolver
import com.firechaser.app.util.AlarmFeedbackManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject

class FireChaserViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("fire_chaser_prefs", Context.MODE_PRIVATE)
    private val mdnsResolver = MdnsResolver(application)
    val webSocketClient = Esp32WebSocketClient(viewModelScope)
    val alarmManager = AlarmFeedbackManager(application)

    private val _settings = MutableStateFlow(loadSettingsFromPrefs())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _configSyncState = MutableStateFlow(ConfigSyncState.IDLE)
    val configSyncState: StateFlow<ConfigSyncState> = _configSyncState.asStateFlow()

    val connectionStatus: StateFlow<ConnectionStatus> = webSocketClient.connectionStatus
    val telemetry: StateFlow<RobotTelemetry> = webSocketClient.telemetry
    val diagnostics: StateFlow<ConnectionDiagnostics> = webSocketClient.diagnostics
    val logs: StateFlow<List<WebSocketLogEntry>> = webSocketClient.logs

    private val _driveState = MutableStateFlow(DriveDirectionState())
    val driveState: StateFlow<DriveDirectionState> = _driveState.asStateFlow()

    private val _servoAngleUi = MutableStateFlow(RobotTelemetry.SERVO_CENTER_ANGLE)
    val servoAngleUi: StateFlow<Int> = _servoAngleUi.asStateFlow()

    private var isServoDragging = false
    private var servoSyncHoldUntilMs = 0L
    private var lastServoTxMs = 0L
    private var lastSentServoAngle = -1

    private var driveStreamingJob: Job? = null
    private var connectJob: Job? = null
    private var syncTimeoutJob: Job? = null

    init {
        reconnectWithDiscovery()

        viewModelScope.launch {
            combine(telemetry, _settings) { t, s -> t.isAlarmTriggered && s.phoneAlarmEnabled }
                .distinctUntilChanged()
                .collect { shouldSound ->
                    if (shouldSound) {
                        alarmManager.startEmergencyAlarm(viewModelScope)
                    } else {
                        alarmManager.stopEmergencyAlarm()
                    }
                }
        }

        viewModelScope.launch {
            webSocketClient.syncedConfig.collect { (msgType, json) ->
                applySyncedConfigFromEsp32(msgType, json)
            }
        }

        viewModelScope.launch {
            telemetry.collect { t ->
                if (!isServoDragging && System.currentTimeMillis() >= servoSyncHoldUntilMs) {
                    _servoAngleUi.value = RobotTelemetry.clampServoAngle(t.servoAngle)
                }
            }
        }
    }

    fun reconnectWithDiscovery() {
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            val s = _settings.value
            val mdnsTarget = "${s.normalizedMdnsHost}.local"
            webSocketClient.setDiscoveringState(mdnsTarget)
            val discovered = mdnsResolver.resolveEsp32(
                hostname = s.normalizedMdnsHost,
                preferredPort = s.websocketPort,
                fallbackHost = s.fallbackHost
            )
            webSocketClient.connect(
                host = discovered.resolvedHost,
                port = discovered.port,
                sourceLabel = discovered.sourceLabel,
                wifiNetwork = discovered.boundNetwork
            )
        }
    }

    private fun applySyncedConfigFromEsp32(msgType: String, json: JSONObject) {
        syncTimeoutJob?.cancel()
        val current = _settings.value
        val escStr = json.optString("escalation", if (current.escalation == EscalationOption.OPTION_2) "OPTION_2" else "OPTION_1")
        val turnStr = json.optString("turn_logic", current.turningLogic.wireValue)
        val merged = current.copy(
            invertLeftMotors = json.optBoolean("invert_left", current.invertLeftMotors),
            invertRightMotors = json.optBoolean("invert_right", current.invertRightMotors),
            swapMotorChannels = json.optBoolean("swap_channels", current.swapMotorChannels),
            turningLogic = TurningLogic.fromWire(turnStr),
            retreatDurationMs = json.optInt("retreat_ms", current.retreatDurationMs),
            heartbeatTimeoutMs = json.optInt("heartbeat_ms", current.heartbeatTimeoutMs),
            relayActiveLow = json.optBoolean("relay_active_low", current.relayActiveLow),
            flameCloseActiveLow = json.optBoolean("close_active_low", current.flameCloseActiveLow),
            pumpMaxRunSec = json.optInt("pump_max_sec", current.pumpMaxRunSec),
            fireTimeoutSec = json.optInt("timeout_sec", current.fireTimeoutSec),
            escalation = if (escStr == "OPTION_2") EscalationOption.OPTION_2 else EscalationOption.OPTION_1,
            buzzerEnabled = json.optBoolean("buzzer_enabled", current.buzzerEnabled),
            mdnsHostname = json.optString("mdns_host", current.mdnsHostname),
            wifiStaSsid = json.optString("sta_ssid", current.wifiStaSsid),
            hasSavedStaPass = json.optBoolean("has_sta_pass", current.hasSavedStaPass)
        )
        _settings.value = merged
        persistSettingsToPrefs(merged)
        _configSyncState.value = ConfigSyncState.SYNCED
        if (msgType == "settings_ack") {
            // Ensure status stays clean SYNCED after explicit save
            _configSyncState.value = ConfigSyncState.SYNCED
        }
    }

    private fun loadSettingsFromPrefs(): AppSettings {
        val escOrd = prefs.getInt("escalation", 0)
        return AppSettings(
            invertLeftMotors = prefs.getBoolean("inv_left", false),
            invertRightMotors = prefs.getBoolean("inv_right", false),
            swapMotorChannels = prefs.getBoolean("swap_lr", false),
            turningLogic = TurningLogic.fromWire(prefs.getString("turn_logic", TurningLogic.DIFF_ARC.wireValue)),
            retreatDurationMs = prefs.getInt("retreat_ms", 1200),
            heartbeatTimeoutMs = prefs.getInt("hb_ms", 1200),
            relayActiveLow = prefs.getBoolean("relay_low", true),
            flameCloseActiveLow = prefs.getBoolean("close_low", true),
            pumpMaxRunSec = prefs.getInt("pump_max_sec", 45),
            fireTimeoutSec = prefs.getInt("fire_timeout", 15),
            escalation = if (escOrd == 1) EscalationOption.OPTION_2 else EscalationOption.OPTION_1,
            buzzerEnabled = prefs.getBoolean("buzzer_en", true),
            phoneAlarmEnabled = prefs.getBoolean("phone_alarm_en", true),
            mdnsHostname = prefs.getString("mdns_host", "firechaser") ?: "firechaser",
            wifiStaSsid = prefs.getString("sta_ssid", "") ?: "",
            wifiStaPassword = "",
            hasSavedStaPass = prefs.getBoolean("has_sta_pass", false),
            fallbackHost = prefs.getString("fallback_host", "192.168.4.1") ?: "192.168.4.1",
            websocketPort = prefs.getInt("ws_port", 81)
        )
    }

    private fun persistSettingsToPrefs(s: AppSettings) {
        prefs.edit().apply {
            putBoolean("inv_left", s.invertLeftMotors)
            putBoolean("inv_right", s.invertRightMotors)
            putBoolean("swap_lr", s.swapMotorChannels)
            putString("turn_logic", s.turningLogic.wireValue)
            putInt("retreat_ms", s.retreatDurationMs)
            putInt("hb_ms", s.heartbeatTimeoutMs)
            putBoolean("relay_low", s.relayActiveLow)
            putBoolean("close_low", s.flameCloseActiveLow)
            putInt("pump_max_sec", s.pumpMaxRunSec)
            putInt("fire_timeout", s.fireTimeoutSec)
            putInt("escalation", if (s.escalation == EscalationOption.OPTION_2) 1 else 0)
            putBoolean("buzzer_en", s.buzzerEnabled)
            putBoolean("phone_alarm_en", s.phoneAlarmEnabled)
            putString("mdns_host", s.normalizedMdnsHost)
            putString("sta_ssid", s.wifiStaSsid.trim())
            putBoolean("has_sta_pass", s.hasSavedStaPass || s.wifiStaPassword.isNotEmpty())
            putString("fallback_host", s.fallbackHost.trim().ifEmpty { "192.168.4.1" })
            putInt("ws_port", s.websocketPort)
            apply()
        }
    }

    fun saveSettings(newSettings: AppSettings) {
        val prev = _settings.value
        val networkChanged = prev.normalizedMdnsHost != newSettings.normalizedMdnsHost ||
            prev.wifiStaSsid.trim() != newSettings.wifiStaSsid.trim() ||
            newSettings.wifiStaPassword.isNotEmpty() ||
            prev.fallbackHost.trim() != newSettings.fallbackHost.trim() ||
            prev.websocketPort != newSettings.websocketPort

        val updatePass = newSettings.wifiStaPassword.isNotEmpty()
        val sanitized = newSettings.copy(
            mdnsHostname = newSettings.normalizedMdnsHost,
            wifiStaSsid = newSettings.wifiStaSsid.trim(),
            fallbackHost = newSettings.fallbackHost.trim().ifEmpty { "192.168.4.1" },
            hasSavedStaPass = newSettings.hasSavedStaPass || updatePass
        )

        _settings.value = sanitized
        persistSettingsToPrefs(sanitized)

        if (connectionStatus.value == ConnectionStatus.CONNECTED) {
            _configSyncState.value = ConfigSyncState.SYNCING
            webSocketClient.sendSettings(sanitized, updateStaPass = updatePass)

            syncTimeoutJob?.cancel()
            syncTimeoutJob = viewModelScope.launch {
                delay(3500)
                if (_configSyncState.value == ConfigSyncState.SYNCING) {
                    _configSyncState.value = ConfigSyncState.ERROR
                }
            }

            if (networkChanged) {
                viewModelScope.launch {
                    delay(450)
                    reconnectWithDiscovery()
                }
            }
        } else {
            _configSyncState.value = ConfigSyncState.IDLE
            if (networkChanged) {
                reconnectWithDiscovery()
            }
        }
    }

    fun requestSettingsSync() {
        if (connectionStatus.value == ConnectionStatus.CONNECTED) {
            _configSyncState.value = ConfigSyncState.SYNCING
            webSocketClient.requestSettingsSync()
        }
    }

    // Split Left/Right tactile inputs with immediate edge-triggered transmission
    fun setForwardPressed(pressed: Boolean) {
        if (_driveState.value.forward == pressed) return
        _driveState.value = _driveState.value.copy(forward = pressed)
        updateDriveStreaming()
    }

    fun setBackwardPressed(pressed: Boolean) {
        if (_driveState.value.backward == pressed) return
        _driveState.value = _driveState.value.copy(backward = pressed)
        updateDriveStreaming()
    }

    fun setLeftPressed(pressed: Boolean) {
        if (_driveState.value.left == pressed) return
        _driveState.value = _driveState.value.copy(left = pressed)
        updateDriveStreaming()
    }

    fun setRightPressed(pressed: Boolean) {
        if (_driveState.value.right == pressed) return
        _driveState.value = _driveState.value.copy(right = pressed)
        updateDriveStreaming()
    }

    fun stopAllDriving() {
        driveStreamingJob?.cancel()
        _driveState.value = DriveDirectionState()
        webSocketClient.sendDriveCommand(fwd = false, back = false, left = false, right = false)
    }

    private fun updateDriveStreaming() {
        val s = _driveState.value
        val isAnyActive = s.forward || s.backward || s.left || s.right

        driveStreamingJob?.cancel()
        if (isAnyActive) {
            // Immediate packet on press/edge, followed by 10 Hz watchdog keepalive
            driveStreamingJob = viewModelScope.launch {
                while (isActive) {
                    val state = _driveState.value
                    webSocketClient.sendDriveCommand(
                        fwd = state.forward,
                        back = state.backward,
                        left = state.left,
                        right = state.right
                    )
                    delay(100)
                }
            }
        } else {
            webSocketClient.sendDriveCommand(fwd = false, back = false, left = false, right = false)
        }
    }

    fun toggleMode() {
        stopAllDriving()
        val nextMode = if (telemetry.value.mode == "AUTO") "MANUAL" else "AUTO"
        webSocketClient.sendSetMode(nextMode)
        if (nextMode == "MANUAL") {
            silenceAlarm()
        }
    }

    fun togglePump() {
        val nextState = !telemetry.value.isPumpActive
        webSocketClient.sendPumpToggle(nextState)
    }

    fun onServoSliderChange(angle: Int) {
        val clamped = RobotTelemetry.clampServoAngle(angle)
        isServoDragging = true
        _servoAngleUi.value = clamped

        val now = System.currentTimeMillis()
        if (clamped != lastSentServoAngle && (now - lastServoTxMs) >= 50L) {
            lastServoTxMs = now
            lastSentServoAngle = clamped
            webSocketClient.sendServoAngle(clamped, skipLog = true)
        }
    }

    fun onServoSliderFinished() {
        val finalAngle = RobotTelemetry.clampServoAngle(_servoAngleUi.value)
        isServoDragging = false
        servoSyncHoldUntilMs = System.currentTimeMillis() + 300L
        lastServoTxMs = System.currentTimeMillis()
        lastSentServoAngle = finalAngle
        webSocketClient.sendServoAngle(finalAngle, skipLog = false)
    }

    fun centerServo() {
        val center = RobotTelemetry.SERVO_CENTER_ANGLE
        isServoDragging = false
        _servoAngleUi.value = center
        servoSyncHoldUntilMs = System.currentTimeMillis() + 300L
        lastServoTxMs = System.currentTimeMillis()
        lastSentServoAngle = center
        webSocketClient.sendServoAngle(center, skipLog = false)
    }

    fun toggleServoSweep() {
        isServoDragging = false
        servoSyncHoldUntilMs = 0L
        webSocketClient.sendServoSweep(!telemetry.value.isServoSweeping)
    }

    fun takeManualControl() {
        stopAllDriving()
        webSocketClient.sendSetMode("MANUAL")
        silenceAlarm()
    }

    fun silenceAlarm() {
        alarmManager.stopEmergencyAlarm()
        webSocketClient.sendSilenceAlarm()
    }

    fun setDebugLogsPaused(paused: Boolean) = webSocketClient.setLogsPaused(paused)
    fun clearDebugLogs() = webSocketClient.clearLogs()

    override fun onCleared() {
        super.onCleared()
        stopAllDriving()
        alarmManager.release()
        webSocketClient.disconnect()
    }
}

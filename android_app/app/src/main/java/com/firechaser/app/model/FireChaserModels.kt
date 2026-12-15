package com.firechaser.app.model

enum class ConnectionStatus {
    DISCONNECTED,
    DISCOVERING,
    CONNECTING,
    CONNECTED
}

enum class EscalationOption {
    OPTION_1, // Hold in place & spray + alarm
    OPTION_2  // Auto-retreat to safe distance + alarm + manual handover
}

enum class TurningLogic(
    val wireValue: String,
    val label: String,
    val description: String
) {
    DIFF_ARC(
        wireValue = "DIFF_ARC",
        label = "Differential Arc (PWM)",
        description = "Both sides roll forward (35%/100% turn, 55%/100% diag) to avoid 4WD scrub stall"
    ),
    PIVOT_COAST(
        wireValue = "PIVOT_COAST",
        label = "Pivot Coast (0% / +100%)",
        description = "Inside wheels float (IN=LOW/LOW) while outside wheels drive full speed"
    ),
    PIVOT_BRAKE(
        wireValue = "PIVOT_BRAKE",
        label = "Pivot Active Brake (BRK / +100%)",
        description = "Shorts inside motors (IN=HIGH/HIGH) to anchor pivot point cleanly"
    ),
    WIGGLE_KTURN(
        wireValue = "WIGGLE_KTURN",
        label = "K-Turn Wiggle (240ms Pulse)",
        description = "Alternates fwd & rev swing pivots to rotate without stalling all 4 wheels"
    ),
    SKID_SPIN(
        wireValue = "SKID_SPIN",
        label = "Skid Spin (-100% / +100%)",
        description = "Classic counter-rotation in place (best for slick tiles or taped rear tires)"
    );

    companion object {
        fun fromWire(raw: String?): TurningLogic =
            entries.firstOrNull { it.wireValue == raw } ?: DIFF_ARC
    }
}

enum class ConfigSyncState {
    IDLE,
    SYNCING,
    SYNCED,
    ERROR
}

data class RobotTelemetry(
    val mode: String = "AUTO",
    val state: String = "IDLE_SCAN",
    val flameLeft: Int = 4095,
    val flameCenter: Int = 4095,
    val flameRight: Int = 4095,
    val flameCloseDetected: Boolean = false,
    val flameClosePinHigh: Boolean = true,
    val smokeLevel: Int = 0,
    val isPumpActive: Boolean = false,
    val servoAngle: Int = SERVO_CENTER_ANGLE,
    val isServoSweeping: Boolean = false,
    val fireDurationSec: Float = 0.0f,
    val isAlarmTriggered: Boolean = false,
    val escalation: String = "OPTION_1",
    // Hardware & diagnostic state (4-pin L298N IN1-IN4 LEDC/Digital + NVS/Network)
    val leftMotorDir: Int = 0,
    val rightMotorDir: Int = 0,
    val inPinsMask: Int = 0,
    val turningLogic: String = "DIFF_ARC",
    val relayPinHigh: Boolean = true,
    val buzzerActive: Boolean = false,
    val pumpRunSec: Float = 0.0f,
    val uptimeMs: Long = 0L,
    val wifiRssi: Int = 0,
    val wifiMode: String = "AP",
    val apIp: String = "192.168.4.1",
    val staConnected: Boolean = false,
    val staIp: String = "",
    val heartbeatAgeMs: Long = 0L
) {
    val in1High: Boolean get() = (inPinsMask and 1) != 0
    val in2High: Boolean get() = (inPinsMask and 2) != 0
    val in3High: Boolean get() = (inPinsMask and 4) != 0
    val in4High: Boolean get() = (inPinsMask and 8) != 0

    companion object {
        const val SERVO_MIN_ANGLE = 45
        const val SERVO_CENTER_ANGLE = 90
        const val SERVO_MAX_ANGLE = 135

        fun clampServoAngle(angle: Int): Int = angle.coerceIn(SERVO_MIN_ANGLE, SERVO_MAX_ANGLE)
    }
}

data class DriveDirectionState(
    val forward: Boolean = false,
    val backward: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false
)

data class AppSettings(
    // Motor Driver (4-Pin LEDC/Digital IN1-IN4; ENA/ENB jumpered 5V)
    val invertLeftMotors: Boolean = false,
    val invertRightMotors: Boolean = false,
    val swapMotorChannels: Boolean = false,
    val turningLogic: TurningLogic = TurningLogic.DIFF_ARC,
    val retreatDurationMs: Int = 1200,
    val heartbeatTimeoutMs: Int = 1200,
    // Relay & Pump / Triggers
    val relayActiveLow: Boolean = true,
    val flameCloseActiveLow: Boolean = true,
    val pumpMaxRunSec: Int = 45,
    // Alarm, Watchdog & Network
    val fireTimeoutSec: Int = 15,
    val escalation: EscalationOption = EscalationOption.OPTION_1,
    val buzzerEnabled: Boolean = true,
    val phoneAlarmEnabled: Boolean = true,
    val mdnsHostname: String = "firechaser",
    val wifiStaSsid: String = "",
    val wifiStaPassword: String = "",
    val hasSavedStaPass: Boolean = false,
    val fallbackHost: String = "192.168.4.1",
    val websocketPort: Int = 81
) {
    val normalizedMdnsHost: String
        get() {
            val cleaned = mdnsHostname.trim().lowercase().removeSuffix(".local")
            return if (cleaned.isNotEmpty()) cleaned else "firechaser"
        }
}

data class ConnectionDiagnostics(
    val resolvedUri: String = "ws://192.168.4.1:81",
    val discoverySource: String = "Not connected",
    val boundWifi: Boolean = false,
    val lastRttMs: Long? = null,
    val telemetryHz: Float = 0.0f,
    val packetsRx: Long = 0L,
    val packetsTx: Long = 0L,
    val lastError: String? = null
)

data class WebSocketLogEntry(
    val id: Long,
    val timestampLabel: String,
    val direction: String, // "RX" or "TX" or "SYS"
    val payload: String
)

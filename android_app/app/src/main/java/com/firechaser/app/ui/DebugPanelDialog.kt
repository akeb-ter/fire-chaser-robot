package com.firechaser.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.firechaser.app.model.*

@Composable
fun DebugPanelDialog(
    telemetry: RobotTelemetry,
    diagnostics: ConnectionDiagnostics,
    settings: AppSettings,
    syncState: ConfigSyncState,
    logs: List<WebSocketLogEntry>,
    onToggleLogsPaused: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    var paused by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f),
            shape = RoundedCornerShape(16.dp),
            color = ThemeTokens.SurfaceBg,
            border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "LIVE HARDWARE & TELEMETRY DEBUG CONSOLE",
                            color = ThemeTokens.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Rate: ${"%.1f".format(diagnostics.telemetryHz)} Hz  |  " +
                                "RTT: ${diagnostics.lastRttMs?.let { "${it} ms" } ?: "--"}  |  " +
                                "RX: ${diagnostics.packetsRx}  TX: ${diagnostics.packetsTx}  |  " +
                                "Motors Stopped While Inspecting",
                            color = ThemeTokens.AccentCyan,
                            style = ThemeTokens.MonoSmall
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                paused = !paused
                                onToggleLogsPaused(paused)
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ThemeTokens.SurfaceElevated
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                tint = ThemeTokens.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (paused) "Resume Log" else "Pause Log", fontSize = 11.sp, color = ThemeTokens.TextPrimary)
                        }

                        FilledTonalButton(
                            onClick = onClearLogs,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ThemeTokens.SurfaceElevated
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = ThemeTokens.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear", fontSize = 11.sp, color = ThemeTokens.TextPrimary)
                        }

                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Debug", tint = ThemeTokens.TextPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Body: Left structured tables | Right live JSON stream
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Side: Tables
                    Column(
                        modifier = Modifier
                            .weight(0.60f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorsDebugTable(telemetry, settings)
                        ActuatorsDebugTable(telemetry, settings)
                        NetworkAndWatchdogTable(telemetry, diagnostics, syncState)
                    }

                    // Right Side: Live Frame Inspector
                    Surface(
                        modifier = Modifier
                            .weight(0.40f)
                            .fillMaxHeight(),
                        color = ThemeTokens.SurfacePanel,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            Text(
                                text = "WEBSOCKET FRAME LOG (NEWEST TOP)",
                                color = ThemeTokens.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(logs, key = { it.id }) { item ->
                                    LogEntryRow(item)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorsDebugTable(telemetry: RobotTelemetry, settings: AppSettings) {
    DebugTableCard(title = "1. FLAME & GAS SENSORS (ADC1 + DIGITAL CLOSE STOP)") {
        TableHeaderRow(
            columns = listOf("Sensor" to 1.2f, "GPIO" to 0.7f, "Raw" to 0.8f, "Volts" to 0.8f, "Thresh" to 0.9f, "State" to 1.0f)
        )
        SensorRow("Flame Left", "34", telemetry.flameLeft, "<2800", classifyFlame(telemetry.flameLeft))
        SensorRow("Flame Center", "35", telemetry.flameCenter, "<2800", classifyFlame(telemetry.flameCenter))
        SensorRow("Flame Right", "32", telemetry.flameRight, "<2800", classifyFlame(telemetry.flameRight))
        TableDataRow(
            listOf(
                ("Flame Close DO" to 1.2f) to ThemeTokens.TextPrimary,
                ("25" to 0.7f) to ThemeTokens.TextMuted,
                ((if (telemetry.flameClosePinHigh) "HIGH" else "LOW") to 0.8f) to ThemeTokens.AccentCyan,
                ((if (telemetry.flameClosePinHigh) "3.30V" else "0.00V") to 0.8f) to ThemeTokens.TextSecondary,
                ((if (settings.flameCloseActiveLow) "Act-LOW" else "Act-HI") to 0.9f) to ThemeTokens.TextMuted,
                ((if (telemetry.flameCloseDetected) "STOP+SPRAY" else "CLEAR") to 1.0f) to
                    if (telemetry.flameCloseDetected) ThemeTokens.AccentFlame else ThemeTokens.AccentSafe
            )
        )
        SensorRow(
            name = "MQ-2 Smoke",
            gpio = "33",
            raw = telemetry.smokeLevel,
            thresh = ">1500",
            state = when {
                telemetry.smokeLevel > 2400 -> "HIGH GAS" to ThemeTokens.AccentFlame
                telemetry.smokeLevel > 1500 -> "ELEVATED" to ThemeTokens.AccentWarn
                else -> "NORMAL" to ThemeTokens.AccentSafe
            }
        )
    }
}

@Composable
private fun ActuatorsDebugTable(telemetry: RobotTelemetry, settings: AppSettings) {
    DebugTableCard(title = "2. ACTUATORS & HARDWARE PINS (4-PIN L298N)") {
        TableHeaderRow(
            columns = listOf("Subsystem" to 1.2f, "Pins" to 1.0f, "Output" to 1.0f, "Config" to 1.0f, "State" to 0.9f)
        )
        TableDataRow(
            listOf(
                ("L298N Left" to 1.2f) to ThemeTokens.TextPrimary,
                ("27 / 16" to 1.0f) to ThemeTokens.TextSecondary,
                ("IN1=${bitStr(telemetry.in1High)} IN2=${bitStr(telemetry.in2High)}" to 1.0f) to ThemeTokens.AccentCyan,
                ((if (settings.invertLeftMotors) "INV" else "NORM") to 1.0f) to ThemeTokens.TextMuted,
                (dirLabel(telemetry.leftMotorDir) to 0.9f) to if (telemetry.leftMotorDir != 0) ThemeTokens.AccentSafe else ThemeTokens.TextMuted
            )
        )
        TableDataRow(
            listOf(
                ("L298N Right" to 1.2f) to ThemeTokens.TextPrimary,
                ("17 / 18" to 1.0f) to ThemeTokens.TextSecondary,
                ("IN3=${bitStr(telemetry.in3High)} IN4=${bitStr(telemetry.in4High)}" to 1.0f) to ThemeTokens.AccentCyan,
                ((if (settings.invertRightMotors) "INV" else "NORM") to 1.0f) to ThemeTokens.TextMuted,
                (dirLabel(telemetry.rightMotorDir) to 0.9f) to if (telemetry.rightMotorDir != 0) ThemeTokens.AccentSafe else ThemeTokens.TextMuted
            )
        )
        TableDataRow(
            listOf(
                ("L298N Enable" to 1.2f) to ThemeTokens.TextPrimary,
                ("ENA / ENB" to 1.0f) to ThemeTokens.TextSecondary,
                ("+5V Jumper" to 1.0f) to ThemeTokens.AccentSafe,
                ("LEDC 1kHz PWM" to 1.0f) to ThemeTokens.TextMuted,
                (telemetry.turningLogic to 0.9f) to ThemeTokens.AccentCyan
            )
        )
        TableDataRow(
            listOf(
                ("Pump Relay" to 1.2f) to ThemeTokens.TextPrimary,
                ("GPIO 23" to 1.0f) to ThemeTokens.TextSecondary,
                ("Pin=${if (telemetry.relayPinHigh) "HIGH" else "LOW"}" to 1.0f) to ThemeTokens.AccentCyan,
                ((if (settings.relayActiveLow) "Active-LOW" else "Active-HIGH") to 1.0f) to ThemeTokens.TextMuted,
                ((if (telemetry.isPumpActive) "ON (${"%.1f".format(telemetry.pumpRunSec)}s)" else "OFF") to 0.9f) to
                    if (telemetry.isPumpActive) ThemeTokens.AccentWater else ThemeTokens.TextMuted
            )
        )
        TableDataRow(
            listOf(
                ("Nozzle Servo" to 1.2f) to ThemeTokens.TextPrimary,
                ("GPIO 21" to 1.0f) to ThemeTokens.TextSecondary,
                ("${telemetry.servoAngle} deg" to 1.0f) to ThemeTokens.AccentCyan,
                ("45-135 deg" to 1.0f) to ThemeTokens.TextMuted,
                ((if (telemetry.isServoSweeping) "SWEEPING" else "HOLD") to 0.9f) to
                    if (telemetry.isServoSweeping) ThemeTokens.AccentCyan else ThemeTokens.AccentSafe
            )
        )
        TableDataRow(
            listOf(
                ("Active Buzzer" to 1.2f) to ThemeTokens.TextPrimary,
                ("GPIO 22" to 1.0f) to ThemeTokens.TextSecondary,
                ((if (telemetry.buzzerActive) "PULSING" else "LOW") to 1.0f) to ThemeTokens.AccentCyan,
                ((if (settings.buzzerEnabled) "Enabled" else "Muted") to 1.0f) to ThemeTokens.TextMuted,
                ((if (telemetry.buzzerActive) "ALARMING" else "SILENT") to 0.9f) to
                    if (telemetry.buzzerActive) ThemeTokens.AccentFlame else ThemeTokens.TextMuted
            )
        )
    }
}

@Composable
private fun NetworkAndWatchdogTable(
    telemetry: RobotTelemetry,
    diagnostics: ConnectionDiagnostics,
    syncState: ConfigSyncState
) {
    DebugTableCard(title = "3. NETWORK, NVS SYNC & WATCHDOGS") {
        TableHeaderRow(columns = listOf("Metric" to 1.1f, "Value" to 1.9f))
        MetricRow("WebSocket URI", diagnostics.resolvedUri)
        MetricRow("Discovery Source", diagnostics.discoverySource + if (diagnostics.boundWifi) " [Wi-Fi Bound]" else "")
        MetricRow("Wi-Fi Mode / AP IP", "${telemetry.wifiMode} â€¢ AP ${telemetry.apIp}")
        MetricRow(
            "Router STA / RSSI",
            if (telemetry.staConnected) "${telemetry.staIp} (${telemetry.wifiRssi} dBm)" else "Not connected"
        )
        MetricRow("NVS Config Sync", syncState.name)
        MetricRow("HB Watchdog Age", "${telemetry.heartbeatAgeMs} ms")
        MetricRow("ESP32 Uptime", "${telemetry.uptimeMs / 1000} s")
        if (!diagnostics.lastError.isNullOrBlank()) {
            MetricRow("Last Error", diagnostics.lastError, ThemeTokens.AccentFlame)
        }
    }
}

@Composable
private fun DebugTableCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ThemeTokens.SurfacePanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(title, color = ThemeTokens.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun TableHeaderRow(columns: List<Pair<String, Float>>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ThemeTokens.SurfaceElevated, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        columns.forEach { (label, weight) ->
            Text(
                text = label,
                color = ThemeTokens.TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(weight),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TableDataRow(cells: List<Pair<Pair<String, Float>, Color>>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, ThemeTokens.BorderSubtle.copy(alpha = 0.4f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        cells.forEach { (pair, color) ->
            Text(
                text = pair.first,
                color = color,
                style = ThemeTokens.MonoSmall,
                modifier = Modifier.weight(pair.second),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SensorRow(
    name: String,
    gpio: String,
    raw: Int,
    thresh: String,
    state: Pair<String, Color>
) {
    val volts = (raw.coerceIn(0, 4095) / 4095.0f) * 3.30f
    TableDataRow(
        listOf(
            (name to 1.2f) to ThemeTokens.TextPrimary,
            (gpio to 0.7f) to ThemeTokens.TextMuted,
            ("$raw" to 0.8f) to ThemeTokens.AccentCyan,
            ("${"%.2f".format(volts)}V" to 0.8f) to ThemeTokens.TextSecondary,
            (thresh to 0.9f) to ThemeTokens.TextMuted,
            (state.first to 1.0f) to state.second
        )
    )
}

@Composable
private fun MetricRow(label: String, value: String, valueColor: Color = ThemeTokens.TextPrimary) {
    TableDataRow(
        listOf(
            (label to 1.1f) to ThemeTokens.TextSecondary,
            (value to 1.9f) to valueColor
        )
    )
}

@Composable
private fun LogEntryRow(entry: WebSocketLogEntry) {
    val dirColor = when (entry.direction) {
        "RX" -> ThemeTokens.AccentSafe
        "TX" -> ThemeTokens.AccentCyan
        else -> ThemeTokens.AccentWarn
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(ThemeTokens.SurfaceCard)
            .padding(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(entry.direction, color = dirColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(entry.timestampLabel, color = ThemeTokens.TextMuted, style = ThemeTokens.MonoSmall)
        }
        Text(
            text = entry.payload,
            color = ThemeTokens.TextPrimary,
            style = ThemeTokens.MonoSmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun classifyFlame(raw: Int): Pair<String, Color> = when {
    raw < 900 -> "CLOSE SAT" to ThemeTokens.AccentFlame
    raw < 2800 -> "DETECTED" to ThemeTokens.AccentWarn
    else -> "CLEAR" to ThemeTokens.AccentSafe
}

private fun dirLabel(dir: Int): String = when {
    dir == 127 -> "BRAKE"
    dir > 0 -> "FWD (+${dir}%)"
    dir < 0 -> "REV (${dir}%)"
    else -> "COAST (0)"
}

private fun bitStr(high: Boolean): String = if (high) "1" else "0"

package com.firechaser.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.firechaser.app.model.*
import kotlin.math.roundToInt

@Composable
fun SettingsDialog(
    currentSettings: AppSettings,
    connectionStatus: ConnectionStatus,
    syncState: ConfigSyncState,
    onRequestSync: () -> Unit,
    onRediscover: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (AppSettings) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    // Motor Driver State (4-Pin IN1-IN4 LEDC/Digital)
    var invertLeft by remember(currentSettings) { mutableStateOf(currentSettings.invertLeftMotors) }
    var invertRight by remember(currentSettings) { mutableStateOf(currentSettings.invertRightMotors) }
    var swapChannels by remember(currentSettings) { mutableStateOf(currentSettings.swapMotorChannels) }
    var turningLogic by remember(currentSettings) { mutableStateOf(currentSettings.turningLogic) }
    var retreatMs by remember(currentSettings) { mutableFloatStateOf(currentSettings.retreatDurationMs.toFloat()) }
    var heartbeatMs by remember(currentSettings) { mutableFloatStateOf(currentSettings.heartbeatTimeoutMs.toFloat()) }

    // Relay & Pump / Triggers State
    var relayActiveLow by remember(currentSettings) { mutableStateOf(currentSettings.relayActiveLow) }
    var flameCloseActiveLow by remember(currentSettings) { mutableStateOf(currentSettings.flameCloseActiveLow) }
    var pumpMaxSec by remember(currentSettings) { mutableFloatStateOf(currentSettings.pumpMaxRunSec.toFloat()) }

    // Alarm & Network State
    var fireTimeoutSec by remember(currentSettings) { mutableFloatStateOf(currentSettings.fireTimeoutSec.toFloat()) }
    var escalation by remember(currentSettings) { mutableStateOf(currentSettings.escalation) }
    var buzzerEnabled by remember(currentSettings) { mutableStateOf(currentSettings.buzzerEnabled) }
    var phoneAlarmEnabled by remember(currentSettings) { mutableStateOf(currentSettings.phoneAlarmEnabled) }
    var mdnsHost by remember(currentSettings) { mutableStateOf(currentSettings.normalizedMdnsHost) }
    var wsPortStr by remember(currentSettings) { mutableStateOf(currentSettings.websocketPort.toString()) }
    var fallbackIp by remember(currentSettings) { mutableStateOf(currentSettings.fallbackHost) }
    var staSsid by remember(currentSettings) { mutableStateOf(currentSettings.wifiStaSsid) }
    var staPass by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(16.dp),
            color = ThemeTokens.SurfaceBg,
            border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ESP32 & App Configuration",
                            color = ThemeTokens.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Saves locally & syncs to ESP32 NVS Flash upon Save",
                            color = ThemeTokens.TextMuted,
                            fontSize = 11.sp
                        )
                    }

                    val syncText = when {
                        connectionStatus != ConnectionStatus.CONNECTED -> "OFFLINE (WILL SAVE LOCALLY)"
                        syncState == ConfigSyncState.SYNCED -> "ESP32 SYNCED"
                        syncState == ConfigSyncState.SYNCING -> "SYNCING..."
                        syncState == ConfigSyncState.ERROR -> "SYNC TIMEOUT"
                        else -> "CONNECTED"
                    }
                    val syncColor = when {
                        connectionStatus != ConnectionStatus.CONNECTED -> ThemeTokens.AccentWarn
                        syncState == ConfigSyncState.SYNCED -> ThemeTokens.AccentSafe
                        syncState == ConfigSyncState.ERROR -> ThemeTokens.AccentFlame
                        else -> ThemeTokens.AccentCyan
                    }
                    Surface(
                        color = syncColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = syncText,
                            color = syncColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 3-Tab Header
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = ThemeTokens.SurfacePanel,
                    contentColor = ThemeTokens.AccentCyan
                ) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Motor Driver") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Relay & Triggers") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Alarm & Network") })
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tab Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                ) {
                    when (selectedTab) {
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                color = ThemeTokens.SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ThemeTokens.BorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "L298N Mode: 4-Pin LEDC/Digital Control (IN1=27, IN2=16, IN3=17, IN4=18 | ENA/ENB jumpered to +5V). Zero rewiring needed.",
                                    color = ThemeTokens.TextSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            Text(
                                text = "4WD Skid-Steer Turning Logic (AUTO + MANUAL)",
                                color = ThemeTokens.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                TurningLogic.entries.forEach { option ->
                                    PolarityChoiceCard(
                                        title = option.label,
                                        subtitle = option.description,
                                        selected = turningLogic == option,
                                        onClick = { turningLogic = option },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            HorizontalDivider(color = ThemeTokens.BorderSubtle)

                            SettingSwitchRow(
                                title = "Invert Left Motors Polarity",
                                subtitle = "Flip IN1/IN2 direction if left wheels spin backwards",
                                checked = invertLeft,
                                onCheckedChange = { invertLeft = it }
                            )
                            SettingSwitchRow(
                                title = "Invert Right Motors Polarity",
                                subtitle = "Flip IN3/IN4 direction if right wheels spin backwards",
                                checked = invertRight,
                                onCheckedChange = { invertRight = it }
                            )
                            SettingSwitchRow(
                                title = "Swap Left & Right Channels",
                                subtitle = "Swaps left and right wheel outputs in firmware",
                                checked = swapChannels,
                                onCheckedChange = { swapChannels = it }
                            )

                            SettingSliderRow(
                                label = "Option 2 Auto-Retreat Duration: ${(retreatMs.roundToInt() / 100) * 100} ms",
                                value = retreatMs,
                                range = 400f..3000f,
                                steps = 25,
                                onValueChange = { retreatMs = it }
                            )
                            SettingSliderRow(
                                label = "Manual Safety Watchdog Timeout: ${(heartbeatMs.roundToInt() / 100) * 100} ms",
                                value = heartbeatMs,
                                range = 500f..3000f,
                                steps = 24,
                                onValueChange = { heartbeatMs = it }
                            )
                        }

                        1 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Pump Relay Trigger Polarity (GPIO 23)",
                                color = ThemeTokens.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PolarityChoiceCard(
                                    title = "Active-LOW (Default)",
                                    subtitle = "0V triggers relay ON (most optocoupler relay modules)",
                                    selected = relayActiveLow,
                                    onClick = { relayActiveLow = true },
                                    modifier = Modifier.weight(1f)
                                )
                                PolarityChoiceCard(
                                    title = "Active-HIGH",
                                    subtitle = "3.3V triggers relay ON",
                                    selected = !relayActiveLow,
                                    onClick = { relayActiveLow = false },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            HorizontalDivider(color = ThemeTokens.BorderSubtle)

                            Text(
                                text = "Close-Range Flame Stop Sensor Polarity (GPIO 25 DO)",
                                color = ThemeTokens.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PolarityChoiceCard(
                                    title = "Active-LOW (Default)",
                                    subtitle = "DO drops to LOW (0V) when flame is close -> stop & spray",
                                    selected = flameCloseActiveLow,
                                    onClick = { flameCloseActiveLow = true },
                                    modifier = Modifier.weight(1f)
                                )
                                PolarityChoiceCard(
                                    title = "Active-HIGH",
                                    subtitle = "DO rises to 3.3V when flame is close -> stop & spray",
                                    selected = !flameCloseActiveLow,
                                    onClick = { flameCloseActiveLow = false },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            HorizontalDivider(color = ThemeTokens.BorderSubtle)

                            val cutoffSec = pumpMaxSec.roundToInt()
                            SettingSliderRow(
                                label = if (cutoffSec == 0) {
                                    "Max Continuous Pump Safety Cutoff: Disabled (0s)"
                                } else {
                                    "Max Continuous Pump Safety Cutoff: ${cutoffSec}s (anti dry-run)"
                                },
                                value = pumpMaxSec,
                                range = 0f..120f,
                                steps = 23,
                                onValueChange = { pumpMaxSec = it }
                            )
                        }

                        2 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingSliderRow(
                                label = "Prolonged Fire Timeout: ${fireTimeoutSec.roundToInt()} seconds",
                                value = fireTimeoutSec,
                                range = 5f..60f,
                                steps = 10,
                                onValueChange = { fireTimeoutSec = it }
                            )

                            Text(
                                text = "Timeout Escalation Policy",
                                color = ThemeTokens.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PolarityChoiceCard(
                                    title = "Option 1: Keep Pumping",
                                    subtitle = "Hold position, sweep spray, sound alarms",
                                    selected = escalation == EscalationOption.OPTION_1,
                                    onClick = { escalation = EscalationOption.OPTION_1 },
                                    modifier = Modifier.weight(1f)
                                )
                                PolarityChoiceCard(
                                    title = "Option 2: Auto-Retreat",
                                    subtitle = "Stop pump, reverse safely, hand off to Manual",
                                    selected = escalation == EscalationOption.OPTION_2,
                                    onClick = { escalation = EscalationOption.OPTION_2 },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            SettingSwitchRow(
                                title = "ESP32 Onboard 5V Buzzer (GPIO 22)",
                                subtitle = "Sound physical robot alarm on fire timeout",
                                checked = buzzerEnabled,
                                onCheckedChange = { buzzerEnabled = it }
                            )
                            SettingSwitchRow(
                                title = "Phone Audio & Vibration Alarm",
                                subtitle = "Sound local Android alarm when telemetry flags alarm",
                                checked = phoneAlarmEnabled,
                                onCheckedChange = { phoneAlarmEnabled = it }
                            )

                            HorizontalDivider(color = ThemeTokens.BorderSubtle)

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = mdnsHost,
                                    onValueChange = { mdnsHost = it },
                                    label = { Text("mDNS Hostname (.local)") },
                                    supportingText = { Text("Connects to ${mdnsHost.trim().lowercase().removeSuffix(".local").ifEmpty { "firechaser" }}.local") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = wsPortStr,
                                    onValueChange = { wsPortStr = it },
                                    label = { Text("WS Port") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.6f)
                                )
                                OutlinedTextField(
                                    value = fallbackIp,
                                    onValueChange = { fallbackIp = it },
                                    label = { Text("AP Fallback IP") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = staSsid,
                                    onValueChange = { staSsid = it },
                                    label = { Text("Router Wi-Fi SSID (Optional AP+STA)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = staPass,
                                    onValueChange = { staPass = it },
                                    label = {
                                        Text(
                                            if (currentSettings.hasSavedStaPass) "Router Password (saved, leave blank to keep)"
                                            else "Router Password"
                                        )
                                    },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Footer Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRequestSync,
                            enabled = connectionStatus == ConnectionStatus.CONNECTED
                        ) {
                            Text("Pull ESP32 Config", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = onRediscover) {
                            Text("Re-Discover mDNS", fontSize = 11.sp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("Close", color = ThemeTokens.TextSecondary)
                        }
                        Button(
                            onClick = {
                                val next = AppSettings(
                                    invertLeftMotors = invertLeft,
                                    invertRightMotors = invertRight,
                                    swapMotorChannels = swapChannels,
                                    turningLogic = turningLogic,
                                    retreatDurationMs = (retreatMs.roundToInt() / 100) * 100,
                                    heartbeatTimeoutMs = (heartbeatMs.roundToInt() / 100) * 100,
                                    relayActiveLow = relayActiveLow,
                                    flameCloseActiveLow = flameCloseActiveLow,
                                    pumpMaxRunSec = (pumpMaxSec.roundToInt() / 5) * 5,
                                    fireTimeoutSec = fireTimeoutSec.roundToInt(),
                                    escalation = escalation,
                                    buzzerEnabled = buzzerEnabled,
                                    phoneAlarmEnabled = phoneAlarmEnabled,
                                    mdnsHostname = mdnsHost.trim().lowercase().removeSuffix(".local").ifEmpty { "firechaser" },
                                    wifiStaSsid = staSsid.trim(),
                                    wifiStaPassword = staPass,
                                    hasSavedStaPass = currentSettings.hasSavedStaPass || staPass.isNotEmpty(),
                                    fallbackHost = fallbackIp.trim().ifEmpty { "192.168.4.1" },
                                    websocketPort = wsPortStr.toIntOrNull()?.coerceIn(1, 65535) ?: 81
                                )
                                onSave(next)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ThemeTokens.AccentSafe)
                        ) {
                            Text("Save & Sync to ESP32", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = ThemeTokens.SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, color = ThemeTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = ThemeTokens.TextMuted, fontSize = 11.sp)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Surface(
        color = ThemeTokens.SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, color = ThemeTokens.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onValueChange,
                valueRange = range,
                steps = steps
            )
        }
    }
}

@Composable
private fun PolarityChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = if (selected) ThemeTokens.AccentCyan.copy(alpha = 0.14f) else ThemeTokens.SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) ThemeTokens.AccentCyan else ThemeTokens.BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(title, color = ThemeTokens.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = ThemeTokens.TextMuted, fontSize = 10.sp)
            }
        }
    }
}

package com.firechaser.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firechaser.app.model.*
import kotlin.math.roundToInt

@Composable
fun ControllerScreen(
    viewModel: FireChaserViewModel,
    onOpenDebug: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val telemetry by viewModel.telemetry.collectAsState()
    val connStatus by viewModel.connectionStatus.collectAsState()
    val diagnostics by viewModel.diagnostics.collectAsState()
    val driveState by viewModel.driveState.collectAsState()
    val servoAngleUi by viewModel.servoAngleUi.collectAsState()
    val syncState by viewModel.configSyncState.collectAsState()
    val settings by viewModel.settings.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ThemeTokens.SurfaceBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            TopHeaderBar(
                telemetry = telemetry,
                connectionStatus = connStatus,
                diagnostics = diagnostics,
                syncState = syncState,
                mdnsHost = settings.normalizedMdnsHost,
                onReconnect = { viewModel.reconnectWithDiscovery() },
                onToggleMode = { viewModel.toggleMode() },
                onOpenDebug = onOpenDebug,
                onOpenSettings = onOpenSettings
            )

            AnimatedVisibility(visible = telemetry.isAlarmTriggered) {
                EmergencyAlarmBanner(
                    fireDurationSec = telemetry.fireDurationSec,
                    escalation = telemetry.escalation,
                    onTakeManualControl = { viewModel.takeManualControl() },
                    onSilence = { viewModel.silenceAlarm() }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main Split Landscape Cockpit:
            // Left Panel: Forward & Backward | Center: Tactical Console | Right Panel: Left & Right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LeftThrottlePanel(
                    isForwardHeld = driveState.forward,
                    isBackwardHeld = driveState.backward,
                    onForwardChange = { viewModel.setForwardPressed(it) },
                    onBackwardChange = { viewModel.setBackwardPressed(it) }
                )

                CenterTacticalConsole(
                    modifier = Modifier.weight(1f),
                    telemetry = telemetry,
                    driveState = driveState,
                    servoAngleUi = servoAngleUi,
                    onTogglePump = { viewModel.togglePump() },
                    onServoAngleChange = { viewModel.onServoSliderChange(it) },
                    onServoAngleFinished = { viewModel.onServoSliderFinished() },
                    onCenterServo = { viewModel.centerServo() },
                    onToggleServoSweep = { viewModel.toggleServoSweep() }
                )

                RightSteeringPanel(
                    isLeftHeld = driveState.left,
                    isRightHeld = driveState.right,
                    onLeftChange = { viewModel.setLeftPressed(it) },
                    onRightChange = { viewModel.setRightPressed(it) }
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    telemetry: RobotTelemetry,
    connectionStatus: ConnectionStatus,
    diagnostics: ConnectionDiagnostics,
    syncState: ConfigSyncState,
    mdnsHost: String,
    onReconnect: () -> Unit,
    onToggleMode: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ThemeTokens.SurfacePanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Connection, DNS Discovery & RTT Latency
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                val (badgeColor, statusText) = when (connectionStatus) {
                    ConnectionStatus.CONNECTED -> ThemeTokens.AccentSafe to "LIVE"
                    ConnectionStatus.CONNECTING -> ThemeTokens.AccentWarn to "CONNECTING"
                    ConnectionStatus.DISCOVERING -> ThemeTokens.AccentCyan to "DNS SCAN"
                    ConnectionStatus.DISCONNECTED -> ThemeTokens.AccentFlame to "OFFLINE"
                }

                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusText,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (connectionStatus == ConnectionStatus.CONNECTED) {
                        "${diagnostics.discoverySource} â€¢ ${diagnostics.lastRttMs?.let { "${it}ms" } ?: "--"}"
                    } else {
                        "$mdnsHost.local"
                    },
                    color = ThemeTokens.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = onReconnect,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Re-discover ESP32",
                        tint = ThemeTokens.AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Center: Robot State & Sync Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val stateColor = when (telemetry.state) {
                    "ALARM" -> ThemeTokens.AccentFlame
                    "EXTINGUISHING" -> ThemeTokens.AccentCyan
                    "APPROACHING" -> ThemeTokens.AccentWarn
                    "RETREATING" -> Color(0xFFFF7043)
                    else -> ThemeTokens.TextPrimary
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ThemeTokens.SurfaceCard)
                        .border(1.dp, ThemeTokens.BorderSubtle, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "STATE: ${telemetry.state}",
                        color = stateColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val (syncColor, syncText) = when (syncState) {
                    ConfigSyncState.SYNCED -> ThemeTokens.AccentSafe to "SYNCED"
                    ConfigSyncState.SYNCING -> ThemeTokens.AccentWarn to "SYNCING"
                    ConfigSyncState.ERROR -> ThemeTokens.AccentFlame to "SYNC ERR"
                    ConfigSyncState.IDLE -> ThemeTokens.TextMuted to "LOCAL"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(syncColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(syncText, color = syncColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Right: Mode Switch + Debug + Settings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onToggleMode,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.mode == "AUTO") Color(0xFF1F7A47) else Color(0xFFD95B16)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = "MODE: ${telemetry.mode}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = Color.White
                    )
                }

                OutlinedButton(
                    onClick = onOpenDebug,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ThemeTokens.AccentCyan.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        Icons.Default.BugReport,
                        contentDescription = "Debug Panel",
                        tint = ThemeTokens.AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("DEBUG", color = ThemeTokens.AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                FilledTonalIconButton(
                    onClick = onOpenSettings,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = ThemeTokens.SurfaceElevated
                    ),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = ThemeTokens.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmergencyAlarmBanner(
    fireDurationSec: Float,
    escalation: String,
    onTakeManualControl: () -> Unit,
    onSilence: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "AlarmPulse")
    val bannerColor by infiniteTransition.animateColor(
        initialValue = Color(0xFF991B1B),
        targetValue = Color(0xFFDC2626),
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "AlarmColor"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        colors = CardDefaults.cardColors(containerColor = bannerColor),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "FIRE TIMEOUT ALARM â€¢ ${"%.1f".format(fireDurationSec)}s elapsed",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Policy: $escalation â€¢ Manual takeover ready",
                        color = Color(0xFFFEE2E2),
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onTakeManualControl,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.White)
                ) {
                    Text("TAKE MANUAL", color = Color(0xFF991B1B), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onSilence,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Silence", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun LeftThrottlePanel(
    isForwardHeld: Boolean,
    isBackwardHeld: Boolean,
    onForwardChange: (Boolean) -> Unit,
    onBackwardChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier
            .width(138.dp)
            .fillMaxHeight(),
        color = ThemeTokens.SurfacePanel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("THROTTLE", color = ThemeTokens.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            HoldPaddleButton(
                icon = Icons.Default.KeyboardArrowUp,
                label = "FWD",
                isPressed = isForwardHeld,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                onPressChanged = onForwardChange
            )
            HoldPaddleButton(
                icon = Icons.Default.KeyboardArrowDown,
                label = "BACK",
                isPressed = isBackwardHeld,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                onPressChanged = onBackwardChange
            )
        }
    }
}

@Composable
private fun RightSteeringPanel(
    isLeftHeld: Boolean,
    isRightHeld: Boolean,
    onLeftChange: (Boolean) -> Unit,
    onRightChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier
            .width(204.dp)
            .fillMaxHeight(),
        color = ThemeTokens.SurfacePanel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("STEERING", color = ThemeTokens.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoldPaddleButton(
                    icon = Icons.Default.KeyboardArrowLeft,
                    label = "LEFT",
                    isPressed = isLeftHeld,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(0.72f),
                    onPressChanged = onLeftChange
                )
                HoldPaddleButton(
                    icon = Icons.Default.KeyboardArrowRight,
                    label = "RIGHT",
                    isPressed = isRightHeld,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(0.72f),
                    onPressChanged = onRightChange
                )
            }
        }
    }
}

@Composable
private fun HoldPaddleButton(
    icon: ImageVector,
    label: String,
    isPressed: Boolean,
    modifier: Modifier = Modifier,
    onPressChanged: (Boolean) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val bgColor = if (isPressed) ThemeTokens.AccentFlame else ThemeTokens.SurfaceElevated
    val borderColor = if (isPressed) Color(0xFFFCA5A5) else ThemeTokens.BorderSubtle
    val contentColor = if (isPressed) Color.White else ThemeTokens.TextPrimary

    val latestOnPressChanged by rememberUpdatedState(onPressChanged)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.5.dp, borderColor, RoundedCornerShape(14.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnPressChanged(true)
                    waitForUpOrCancellation()
                    latestOnPressChanged(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun CenterTacticalConsole(
    modifier: Modifier = Modifier,
    telemetry: RobotTelemetry,
    driveState: DriveDirectionState,
    servoAngleUi: Int,
    onTogglePump: () -> Unit,
    onServoAngleChange: (Int) -> Unit,
    onServoAngleFinished: () -> Unit,
    onCenterServo: () -> Unit,
    onToggleServoSweep: () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = ThemeTokens.SurfacePanel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ThemeTokens.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Live Sensor Strip (3-Zone Flame Bars + Close Stop Trigger + MQ-2 Smoke)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SensorIntensityCard(
                    title = "FLAME L",
                    rawValue = telemetry.flameLeft,
                    intensityFraction = ((4095 - telemetry.flameLeft).coerceIn(0, 4095)) / 4095f,
                    isWarning = telemetry.flameLeft < 2800,
                    isCritical = false,
                    modifier = Modifier.weight(1f)
                )
                SensorIntensityCard(
                    title = "FLAME C",
                    rawValue = telemetry.flameCenter,
                    intensityFraction = ((4095 - telemetry.flameCenter).coerceIn(0, 4095)) / 4095f,
                    isWarning = telemetry.flameCenter < 2800,
                    isCritical = false,
                    modifier = Modifier.weight(1f)
                )
                SensorIntensityCard(
                    title = "FLAME R",
                    rawValue = telemetry.flameRight,
                    intensityFraction = ((4095 - telemetry.flameRight).coerceIn(0, 4095)) / 4095f,
                    isWarning = telemetry.flameRight < 2800,
                    isCritical = false,
                    modifier = Modifier.weight(1f)
                )
                SensorIntensityCard(
                    title = "CLOSE IO25",
                    rawValue = if (telemetry.flameClosePinHigh) 1 else 0,
                    valueOverride = if (telemetry.flameCloseDetected) "TRIGGER" else "CLEAR",
                    intensityFraction = if (telemetry.flameCloseDetected) 1f else 0f,
                    isWarning = telemetry.flameCloseDetected,
                    isCritical = telemetry.flameCloseDetected,
                    modifier = Modifier.weight(1f)
                )
                SensorIntensityCard(
                    title = "MQ-2 GAS",
                    rawValue = telemetry.smokeLevel,
                    intensityFraction = telemetry.smokeLevel.coerceIn(0, 4095) / 4095f,
                    isWarning = telemetry.smokeLevel > 1500,
                    isCritical = telemetry.smokeLevel > 2400,
                    modifier = Modifier.weight(1f)
                )
            }

            // 2. Drive Command Vector + Fire Stopwatch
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (telemetry.fireDurationSec > 0f) ThemeTokens.AccentWarn else ThemeTokens.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Fire Timer: ${"%.1f".format(telemetry.fireDurationSec)}s",
                            color = if (telemetry.fireDurationSec > 10f) ThemeTokens.AccentFlame else ThemeTokens.TextPrimary,
                            style = ThemeTokens.MonoValue
                        )
                    }

                    val driveLabel = when {
                        driveState.forward && driveState.left -> "TURN FWD-L (${telemetry.turningLogic})"
                        driveState.forward && driveState.right -> "TURN FWD-R (${telemetry.turningLogic})"
                        driveState.backward && driveState.left -> "TURN REV-L (${telemetry.turningLogic})"
                        driveState.backward && driveState.right -> "TURN REV-R (${telemetry.turningLogic})"
                        driveState.forward -> "FORWARD (+100%)"
                        driveState.backward -> "REVERSE (-100%)"
                        driveState.left -> "LEFT (${telemetry.turningLogic})"
                        driveState.right -> "RIGHT (${telemetry.turningLogic})"
                        else -> "L:${dirText(telemetry.leftMotorDir)} R:${dirText(telemetry.rightMotorDir)} [${telemetry.turningLogic}]"
                    }
                    Text(
                        text = "DRIVE: $driveLabel",
                        color = ThemeTokens.AccentCyan,
                        style = ThemeTokens.MonoSmall
                    )
                }
            }

            // 3. Water Pump & Nozzle Servo Control Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onTogglePump,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.isPumpActive) ThemeTokens.AccentWater else ThemeTokens.SurfaceElevated
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (telemetry.isPumpActive) Icons.Default.WaterDrop else Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (telemetry.isPumpActive) "PUMP ON" else "PUMP OFF",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (telemetry.isServoSweeping) "Nozzle Sweep" else "Nozzle Aim",
                            fontSize = 11.sp,
                            color = if (telemetry.isServoSweeping) ThemeTokens.AccentCyan else ThemeTokens.TextSecondary
                        )
                        Text(
                            text = "${servoAngleUi}\u00B0",
                            style = ThemeTokens.MonoValue,
                            color = ThemeTokens.AccentCyan
                        )
                    }
                    Slider(
                        value = servoAngleUi.toFloat().coerceIn(
                            RobotTelemetry.SERVO_MIN_ANGLE.toFloat(),
                            RobotTelemetry.SERVO_MAX_ANGLE.toFloat()
                        ),
                        onValueChange = { onServoAngleChange(it.roundToInt()) },
                        onValueChangeFinished = onServoAngleFinished,
                        valueRange = RobotTelemetry.SERVO_MIN_ANGLE.toFloat()..RobotTelemetry.SERVO_MAX_ANGLE.toFloat(),
                        modifier = Modifier.height(28.dp)
                    )
                }

                FilledTonalButton(
                    onClick = onCenterServo,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = ThemeTokens.SurfaceElevated
                    )
                ) {
                    Text("90\u00B0", color = ThemeTokens.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onToggleServoSweep,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.isServoSweeping) ThemeTokens.AccentCyan else ThemeTokens.SurfaceElevated
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Toggle Nozzle Sweep",
                        tint = if (telemetry.isServoSweeping) ThemeTokens.SurfaceBg else ThemeTokens.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "SWEEP",
                        color = if (telemetry.isServoSweeping) ThemeTokens.SurfaceBg else ThemeTokens.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorIntensityCard(
    title: String,
    rawValue: Int,
    intensityFraction: Float,
    isWarning: Boolean,
    isCritical: Boolean,
    modifier: Modifier = Modifier,
    valueOverride: String? = null
) {
    val bgColor = when {
        isCritical -> ThemeTokens.AccentCriticalBg
        isWarning -> Color(0xFF3A240E)
        else -> ThemeTokens.SurfaceCard
    }
    val accent = when {
        isCritical -> ThemeTokens.AccentFlame
        isWarning -> ThemeTokens.AccentWarn
        else -> ThemeTokens.AccentSafe
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, ThemeTokens.BorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(title, fontSize = 9.sp, color = ThemeTokens.TextMuted, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(valueOverride ?: "$rawValue", style = ThemeTokens.MonoValue, color = ThemeTokens.TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { intensityFraction.coerceIn(0f, 1f) },
            color = accent,
            trackColor = ThemeTokens.SurfaceBg,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

private fun dirText(dir: Int): String = when {
    dir == 127 -> "BRK"
    dir > 0 -> "+${dir}%"
    dir < 0 -> "${dir}%"
    else -> "STP"
}

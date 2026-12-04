package com.firechaser.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.firechaser.app.ui.*

class MainActivity : ComponentActivity() {
    private val viewModel: FireChaserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var showDebugPanel by remember { mutableStateOf(false) }
                var showSettingsDialog by remember { mutableStateOf(false) }

                val currentSettings by viewModel.settings.collectAsState()
                val connStatus by viewModel.connectionStatus.collectAsState()
                val syncState by viewModel.configSyncState.collectAsState()
                val telemetry by viewModel.telemetry.collectAsState()
                val diagnostics by viewModel.diagnostics.collectAsState()
                val logs by viewModel.logs.collectAsState()

                ControllerScreen(
                    viewModel = viewModel,
                    onOpenDebug = {
                        viewModel.stopAllDriving()
                        showDebugPanel = true
                    },
                    onOpenSettings = {
                        viewModel.stopAllDriving()
                        showSettingsDialog = true
                    }
                )

                if (showDebugPanel) {
                    DebugPanelDialog(
                        telemetry = telemetry,
                        diagnostics = diagnostics,
                        settings = currentSettings,
                        syncState = syncState,
                        logs = logs,
                        onToggleLogsPaused = { viewModel.setDebugLogsPaused(it) },
                        onClearLogs = { viewModel.clearDebugLogs() },
                        onDismiss = { showDebugPanel = false }
                    )
                }

                if (showSettingsDialog) {
                    SettingsDialog(
                        currentSettings = currentSettings,
                        connectionStatus = connStatus,
                        syncState = syncState,
                        onRequestSync = { viewModel.requestSettingsSync() },
                        onRediscover = { viewModel.reconnectWithDiscovery() },
                        onDismiss = { showSettingsDialog = false },
                        onSave = { updatedSettings ->
                            viewModel.saveSettings(updatedSettings)
                        }
                    )
                }
            }
        }
        window.decorView.post { hideSystemBars() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        viewModel.stopAllDriving()
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

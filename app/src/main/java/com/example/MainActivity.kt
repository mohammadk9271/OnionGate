package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tor.TorConnectionState
import com.example.ui.OnionGateViewModel
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.OnionGateTheme
import kotlinx.coroutines.launch

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CONNECT(R.string.nav_connect, Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_connect"),
    LOGS(R.string.nav_logs, Icons.Rounded.Terminal, Icons.Outlined.Terminal, "nav_logs"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OnionGateTheme {
                OnionGateApp()
            }
        }
    }
}

@Composable
fun OnionGateApp(viewModel: OnionGateViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val vpnDeniedMessage = stringResource(R.string.vpn_permission_denied)

    var currentTab by rememberSaveable { mutableStateOf(AppTab.CONNECT) }
    var pendingConnectAfterVpn by remember { mutableStateOf(false) }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            if (pendingConnectAfterVpn) {
                pendingConnectAfterVpn = false
                viewModel.toggleConnection()
            } else {
                viewModel.setVpnEnabled(true)
                viewModel.startVpnIfReady()
            }
        } else {
            pendingConnectAfterVpn = false
            viewModel.setVpnEnabled(false)
            viewModel.showMessage(vpnDeniedMessage)
        }
    }

    val proceedWithTorToggle = {
        val isStartingFromOff = uiState.connectionState == TorConnectionState.OFF ||
            uiState.connectionState == TorConnectionState.ERROR
        if (isStartingFromOff && settings.vpnEnabled) {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                pendingConnectAfterVpn = true
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.toggleConnection()
            }
        } else {
            viewModel.toggleConnection()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        proceedWithTorToggle()
    }

    val handleToggleConnection = {
        val isStartingFromOff = uiState.connectionState == TorConnectionState.OFF ||
            uiState.connectionState == TorConnectionState.ERROR
        if (isStartingFromOff && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                proceedWithTorToggle()
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            proceedWithTorToggle()
        }
    }

    val handleToggleVpnMode: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                pendingConnectAfterVpn = false
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.setVpnEnabled(true)
            }
        } else {
            viewModel.setVpnEnabled(false)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = currentTab != AppTab.CONNECT) {
        currentTab = AppTab.CONNECT
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                when (currentTab) {
                    AppTab.CONNECT -> ConnectScreen(
                        uiState = uiState,
                        vpnEnabled = settings.vpnEnabled,
                        vpnState = vpnState,
                        onToggleConnection = handleToggleConnection,
                        onToggleVpnMode = handleToggleVpnMode,
                        onNewIdentity = viewModel::requestNewIdentity,
                        onVerifyExitIp = viewModel::verifyExitIp,
                        onCopyText = { label, addr ->
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Copied $label: $addr")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.LOGS -> LogsScreen(
                        uiState = uiState,
                        onSelectFilter = viewModel::setLogFilter,
                        onClearLogs = viewModel::clearLogs,
                        onLogsCopied = {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Copied logs to clipboard")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        connectionState = uiState.connectionState,
                        onSaveSettings = viewModel::saveSettings,
                        onClearCache = viewModel::clearTorCache,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.tor.LogFilter
import com.example.tor.TorConnectionState
import com.example.tor.TorController
import com.example.tor.TorSettings
import com.example.tor.TorUiState
import com.example.vpn.OnionGateVpnService
import com.example.vpn.VpnStateHolder
import com.example.vpn.VpnStatus
import com.example.vpn.VpnUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OnionGateViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val torController = TorController(appContext, settingsRepository)

    val uiState: StateFlow<TorUiState> = torController.uiState
    val vpnState: StateFlow<VpnUiState> = VpnStateHolder.state

    val settings: StateFlow<TorSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TorSettings()
    )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(uiState, settings) { tor, cfg -> Triple(tor.connectionState, tor.socksPort, cfg.vpnEnabled) }
                .collect { (connState, socksPort, vpnEnabled) ->
                    when (connState) {
                        TorConnectionState.ON -> {
                            if (vpnEnabled && socksPort > 0 &&
                                vpnState.value.status == VpnStatus.OFF
                            ) {
                                startVpnService(socksPort)
                            }
                        }

                        TorConnectionState.OFF,
                        TorConnectionState.STOPPING,
                        TorConnectionState.ERROR -> {
                            if (vpnState.value.status != VpnStatus.OFF) {
                                stopVpnService()
                            }
                        }

                        TorConnectionState.STARTING -> Unit
                    }
                }
        }
    }

    fun toggleConnection() {
        when (uiState.value.connectionState) {
            TorConnectionState.OFF,
            TorConnectionState.ERROR -> torController.startTor(settings.value)

            TorConnectionState.STARTING,
            TorConnectionState.ON -> {
                stopVpnService()
                torController.stopTor()
            }

            TorConnectionState.STOPPING -> Unit
        }
    }

    fun setVpnEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val updated = settings.value.copy(vpnEnabled = enabled)
            settingsRepository.save(updated)
            if (enabled) {
                val socksPort = uiState.value.socksPort
                if (uiState.value.connectionState == TorConnectionState.ON && socksPort > 0) {
                    startVpnService(socksPort)
                }
            } else {
                stopVpnService()
            }
        }
    }

    fun startVpnIfReady() {
        val socksPort = uiState.value.socksPort
        if (settings.value.vpnEnabled &&
            uiState.value.connectionState == TorConnectionState.ON &&
            socksPort > 0
        ) {
            startVpnService(socksPort)
        }
    }

    fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun requestNewIdentity() {
        viewModelScope.launch {
            torController.requestNewIdentity()
                .onSuccess { _messages.tryEmit("Requested a new Tor circuit") }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Unable to rotate circuit") }
        }
    }

    fun verifyExitIp() {
        torController.verifyExitIp()
    }

    fun setLogFilter(filter: LogFilter) {
        torController.setLogFilter(filter)
    }

    fun clearLogs() {
        torController.clearLogs()
        _messages.tryEmit("Cleared log buffer")
    }

    fun saveSettings(updated: TorSettings) {
        viewModelScope.launch {
            settingsRepository.save(updated)
            _messages.tryEmit("Settings saved — restart Tor to apply")
        }
    }

    fun clearTorCache() {
        viewModelScope.launch {
            torController.clearTorCache()
                .onSuccess { _messages.tryEmit("Tor cache cleared") }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Could not clear cache") }
        }
    }

    private fun startVpnService(socksPort: Int) {
        val intent = Intent(appContext, OnionGateVpnService::class.java).apply {
            action = OnionGateVpnService.ACTION_START
            putExtra(OnionGateVpnService.EXTRA_SOCKS_PORT, socksPort)
        }
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }.onFailure { err ->
            VpnStateHolder.setError(err.message ?: "Failed to start VPN service")
        }
    }

    private fun stopVpnService() {
        val intent = Intent(appContext, OnionGateVpnService::class.java).apply {
            action = OnionGateVpnService.ACTION_STOP
        }
        runCatching { appContext.startService(intent) }
        VpnStateHolder.setOff()
    }

    override fun onCleared() {
        torController.release()
        super.onCleared()
    }
}

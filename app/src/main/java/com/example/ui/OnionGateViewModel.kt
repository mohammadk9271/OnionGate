package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.tor.LogFilter
import com.example.tor.TorConnectionState
import com.example.tor.TorController
import com.example.tor.TorSettings
import com.example.tor.TorUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OnionGateViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application.applicationContext)
    private val torController = TorController(application.applicationContext, settingsRepository)

    val uiState: StateFlow<TorUiState> = torController.uiState

    val settings: StateFlow<TorSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TorSettings()
    )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun toggleConnection() {
        when (uiState.value.connectionState) {
            TorConnectionState.OFF,
            TorConnectionState.ERROR -> torController.startTor(settings.value)

            TorConnectionState.STARTING,
            TorConnectionState.ON -> torController.stopTor()

            TorConnectionState.STOPPING -> Unit
        }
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

    override fun onCleared() {
        torController.release()
        super.onCleared()
    }
}

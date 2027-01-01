package com.example.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class VpnStatus {
    OFF,
    STARTING,
    ACTIVE,
    ERROR
}

data class VpnUiState(
    val status: VpnStatus = VpnStatus.OFF,
    val txBytes: Long = 0L,
    val rxBytes: Long = 0L,
    val errorMessage: String? = null
)

object VpnStateHolder {
    private val _state = MutableStateFlow(VpnUiState())
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    fun setStarting() {
        _state.update { VpnUiState(status = VpnStatus.STARTING) }
    }

    fun setActive(txBytes: Long = 0L, rxBytes: Long = 0L) {
        _state.update {
            it.copy(
                status = VpnStatus.ACTIVE,
                txBytes = txBytes,
                rxBytes = rxBytes,
                errorMessage = null
            )
        }
    }

    fun updateStats(txBytes: Long, rxBytes: Long) {
        _state.update {
            if (it.status == VpnStatus.ACTIVE) {
                it.copy(txBytes = txBytes, rxBytes = rxBytes)
            } else {
                it
            }
        }
    }

    fun setError(message: String) {
        _state.update {
            VpnUiState(
                status = VpnStatus.ERROR,
                errorMessage = message
            )
        }
    }

    fun setOff() {
        _state.value = VpnUiState(status = VpnStatus.OFF)
    }
}

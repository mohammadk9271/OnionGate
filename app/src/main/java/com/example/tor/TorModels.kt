package com.example.tor

enum class TorConnectionState {
    OFF,
    STARTING,
    ON,
    STOPPING,
    ERROR
}

enum class LogLevel {
    INFO,
    BOOTSTRAP,
    WARN,
    ERROR
}

enum class LogFilter {
    ALL,
    BOOTSTRAP,
    WARNINGS
}

data class TorLogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val message: String
)

sealed interface ExitCheckState {
    data object Idle : ExitCheckState
    data object Checking : ExitCheckState
    data class Success(val ip: String, val isTor: Boolean) : ExitCheckState
    data class Failure(val message: String) : ExitCheckState
}

data class ExitCountryOption(
    val code: String,
    val label: String
)

val ExitCountryOptions = listOf(
    ExitCountryOption("", "Auto"),
    ExitCountryOption("ch", "CH"),
    ExitCountryOption("de", "DE"),
    ExitCountryOption("nl", "NL"),
    ExitCountryOption("se", "SE"),
    ExitCountryOption("fr", "FR"),
    ExitCountryOption("ca", "CA"),
    ExitCountryOption("us", "US"),
    ExitCountryOption("jp", "JP")
)

data class TorSettings(
    val enableHttpTunnel: Boolean = true,
    val useFixedSocksPort: Boolean = false,
    val exitCountryCode: String = "",
    val customTorrc: String = "",
    val vpnEnabled: Boolean = false
)

data class TorUiState(
    val connectionState: TorConnectionState = TorConnectionState.OFF,
    val bootstrapPercent: Int = 0,
    val bootstrapSummary: String = "Ready to connect",
    val socksPort: Int = -1,
    val httpTunnelPort: Int = -1,
    val errorMessage: String? = null,
    val exitCheckState: ExitCheckState = ExitCheckState.Idle,
    val logs: List<TorLogEntry> = emptyList(),
    val logFilter: LogFilter = LogFilter.ALL,
    val circuitRefreshCount: Int = 0
)

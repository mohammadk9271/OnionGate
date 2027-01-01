package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.tor.TorSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.onionGateDataStore by preferencesDataStore(name = "oniongate_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ENABLE_HTTP_TUNNEL = booleanPreferencesKey("enable_http_tunnel")
        val USE_FIXED_SOCKS_PORT = booleanPreferencesKey("use_fixed_socks_port")
        val EXIT_COUNTRY_CODE = stringPreferencesKey("exit_country_code")
        val CUSTOM_TORRC = stringPreferencesKey("custom_torrc")
        val VPN_ENABLED = booleanPreferencesKey("vpn_enabled")
    }

    val settings: Flow<TorSettings> = context.onionGateDataStore.data.map { prefs ->
        TorSettings(
            enableHttpTunnel = prefs[Keys.ENABLE_HTTP_TUNNEL] ?: true,
            useFixedSocksPort = prefs[Keys.USE_FIXED_SOCKS_PORT] ?: false,
            exitCountryCode = prefs[Keys.EXIT_COUNTRY_CODE] ?: "",
            customTorrc = prefs[Keys.CUSTOM_TORRC] ?: "",
            vpnEnabled = prefs[Keys.VPN_ENABLED] ?: false
        )
    }

    suspend fun save(settings: TorSettings) {
        context.onionGateDataStore.edit { prefs ->
            prefs[Keys.ENABLE_HTTP_TUNNEL] = settings.enableHttpTunnel
            prefs[Keys.USE_FIXED_SOCKS_PORT] = settings.useFixedSocksPort
            prefs[Keys.EXIT_COUNTRY_CODE] = settings.exitCountryCode
            prefs[Keys.CUSTOM_TORRC] = settings.customTorrc
            prefs[Keys.VPN_ENABLED] = settings.vpnEnabled
        }
    }

    fun buildTorrcContent(settings: TorSettings): String {
        val torCacheDir = java.io.File(context.cacheDir, "TorService")
        if (torCacheDir.exists() && !torCacheDir.isDirectory) {
            torCacheDir.delete()
        }
        if (!torCacheDir.exists()) {
            torCacheDir.mkdirs()
        }
        val cachePath = torCacheDir.absolutePath.let { path ->
            if (path.contains(' ')) "\"$path\"" else path
        }

        val lines = mutableListOf<String>()
        lines.add("CacheDirectory $cachePath")
        lines.add("AvoidDiskWrites 0")
        lines.add(if (settings.useFixedSocksPort) "SocksPort 9050" else "SocksPort auto")
        if (settings.enableHttpTunnel) {
            lines.add("HTTPTunnelPort auto")
        } else {
            lines.add("HTTPTunnelPort 0")
        }
        if (settings.exitCountryCode.isNotBlank()) {
            val safeCode = settings.exitCountryCode.trim().lowercase().filter { it.isLetter() }
            if (safeCode.length == 2) {
                lines.add("ExitNodes {$safeCode}")
                lines.add("StrictNodes 0")
            }
        }
        lines.add("ClientOnly 1")
        settings.customTorrc.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { lines.add(it) }
        return lines.joinToString("\n") + "\n"
    }
}

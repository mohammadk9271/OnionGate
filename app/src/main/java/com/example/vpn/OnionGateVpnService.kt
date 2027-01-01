package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.wgtunnel.hevtunnel.TProxyService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class OnionGateVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var statsJob: Job? = null
    private var isTunnelRunning = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnTunnel()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val socksPort = intent.getIntExtra(EXTRA_SOCKS_PORT, -1)
                if (socksPort <= 0) {
                    VpnStateHolder.setError("Tor SOCKS5 port is not ready")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundWithNotification()
                startVpnTunnel(socksPort)
                return START_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onRevoke() {
        stopVpnTunnel()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpnTunnel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startVpnTunnel(socksPort: Int) {
        if (isTunnelRunning) {
            stopVpnTunnel()
        }

        VpnStateHolder.setStarting()

        try {
            val builder = Builder()
                .setSession("OnionGate")
                .setMtu(TUN_MTU)
                .addAddress(TUN_IPV4, 24)
                .addDnsServer(MAP_DNS_ADDRESS)
                .addRoute("0.0.0.0", 0)

            // Prevent OnionGate's own Tor daemon traffic from looping back into the VPN tunnel.
            runCatching { builder.addDisallowedApplication(packageName) }

            val tunInterface = builder.establish()
                ?: throw IllegalStateException("Failed to establish VPN interface")
            vpnInterface = tunInterface

            val configFile = writeHevConfig(socksPort)
            val started = TProxyService.TProxyStartService(configFile.absolutePath, tunInterface.fd)
            if (!started) {
                throw IllegalStateException("tun2socks tunnel failed to start")
            }

            isTunnelRunning = true
            VpnStateHolder.setActive(0L, 0L)
            startStatsPolling()
        } catch (t: Throwable) {
            val msg = t.message ?: "Unable to start Tor VPN tunnel"
            stopVpnTunnel()
            VpnStateHolder.setError(msg)
            stopSelf()
        }
    }

    private fun stopVpnTunnel() {
        statsJob?.cancel()
        statsJob = null

        if (isTunnelRunning || runCatching { TProxyService.TProxyIsRunning() }.getOrDefault(false)) {
            runCatching { TProxyService.TProxyStopService() }
        }
        isTunnelRunning = false

        runCatching { vpnInterface?.close() }
        vpnInterface = null

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }

        if (VpnStateHolder.state.value.status != VpnStatus.ERROR) {
            VpnStateHolder.setOff()
        }
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && isTunnelRunning) {
                val stats = runCatching { TProxyService.TProxyGetStats() }.getOrNull()
                if (stats != null && stats.size >= 4) {
                    // hev-socks5-tunnel returns [tx_packets, tx_bytes, rx_packets, rx_bytes]
                    VpnStateHolder.updateStats(txBytes = stats[1], rxBytes = stats[3])
                }
                delay(1500)
            }
        }
    }

    private fun writeHevConfig(socksPort: Int): File {
        val dir = File(filesDir, "vpn")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val configFile = File(dir, "hev-socks5-tunnel.yml")
        val yaml = buildString {
            appendLine("tunnel:")
            appendLine("  name: tun0")
            appendLine("  mtu: $TUN_MTU")
            appendLine("  multi-queue: false")
            appendLine("  ipv4: $TUN_IPV4")
            appendLine("socks5:")
            appendLine("  port: $socksPort")
            appendLine("  address: 127.0.0.1")
            appendLine("  udp: 'udp'")
            appendLine("mapdns:")
            appendLine("  address: $MAP_DNS_ADDRESS")
            appendLine("  port: 53")
            appendLine("  network: 100.64.0.0")
            appendLine("  netmask: 255.192.0.0")
            appendLine("  cache-size: 10000")
            appendLine("misc:")
            appendLine("  task-stack-size: 81920")
            appendLine("  log-level: warn")
        }
        configFile.writeText(yaml)
        return configFile
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, OnionGateVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(getString(R.string.vpn_notification_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(0, getString(R.string.action_disconnect), stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_START = "com.example.vpn.ACTION_START"
        const val ACTION_STOP = "com.example.vpn.ACTION_STOP"
        const val EXTRA_SOCKS_PORT = "extra_socks_port"

        private const val CHANNEL_ID = "oniongate_vpn"
        private const val NOTIFICATION_ID = 4201
        private const val TUN_MTU = 1500
        private const val TUN_IPV4 = "10.10.10.2"
        private const val MAP_DNS_ADDRESS = "10.10.10.1"
    }
}

package com.example.tor

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Build
import android.os.FileObserver
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.freehaven.tor.control.RawEventListener
import net.freehaven.tor.control.TorControlConnection
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.torproject.jni.TorService
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class TorController(
    private val context: Context,
    private val settingsRepository: SettingsRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val logIdCounter = AtomicLong(1L)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _uiState = MutableStateFlow(TorUiState())
    val uiState: StateFlow<TorUiState> = _uiState.asStateFlow()

    private var torService: TorService? = null
    private var isBound = false
    private var isReceiverRegistered = false
    private var attachedControlConnection: TorControlConnection? = null
    private var monitorJob: Job? = null
    private var cacheObserver: FileObserver? = null

    private val progressRegex = Regex("""PROGRESS=(\d+)""")
    private val summaryRegex = Regex("""SUMMARY="([^"]+)"""")

    private val rawEventListener = RawEventListener { keyword, data ->
        handleControlEvent(keyword, data)
    }

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != TorService.ACTION_STATUS) return
            val status = intent.getStringExtra(TorService.EXTRA_STATUS) ?: return
            when (status) {
                TorService.STATUS_OFF -> {
                    _uiState.update {
                        it.copy(
                            connectionState = TorConnectionState.OFF,
                            bootstrapPercent = 0,
                            bootstrapSummary = "Ready to connect",
                            socksPort = -1,
                            httpTunnelPort = -1,
                            exitCheckState = ExitCheckState.Idle
                        )
                    }
                    detachEventListener()
                    appendLog(LogLevel.INFO, "Tor daemon stopped")
                }

                TorService.STATUS_STARTING -> {
                    ensureTorDirectories(logIfRecreated = true)
                    startCacheObserver()
                    _uiState.update {
                        it.copy(
                            connectionState = TorConnectionState.STARTING,
                            errorMessage = null,
                            bootstrapSummary = if (it.bootstrapPercent == 0) "Launching Tor daemon…" else it.bootstrapSummary
                        )
                    }
                    appendLog(LogLevel.BOOTSTRAP, "Tor service starting…")
                    startControlMonitor()
                }

                TorService.STATUS_ON -> {
                    ensureTorDirectories(logIfRecreated = true)
                    val socks = runCatching { torService?.socksPort ?: -1 }.getOrDefault(-1)
                    val http = runCatching { torService?.httpTunnelPort ?: -1 }.getOrDefault(-1)
                    _uiState.update {
                        it.copy(
                            connectionState = TorConnectionState.ON,
                            bootstrapPercent = 100,
                            bootstrapSummary = "Circuit established",
                            socksPort = socks,
                            httpTunnelPort = http,
                            errorMessage = null
                        )
                    }
                    appendLog(
                        LogLevel.BOOTSTRAP,
                        "Tor is connected (SOCKS5: ${if (socks > 0) socks else "auto"}, HTTP: ${if (http > 0) http else "off"})"
                    )
                    attachEventListenerIfReady()
                }

                TorService.STATUS_STOPPING -> {
                    _uiState.update {
                        it.copy(
                            connectionState = TorConnectionState.STOPPING,
                            bootstrapSummary = "Shutting down…"
                        )
                    }
                    appendLog(LogLevel.INFO, "Stopping Tor daemon…")
                }
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? TorService.LocalBinder ?: return
            torService = binder.service
            isBound = true
            startControlMonitor()
            val currentSocks = runCatching { torService?.socksPort ?: -1 }.getOrDefault(-1)
            val currentHttp = runCatching { torService?.httpTunnelPort ?: -1 }.getOrDefault(-1)
            if (currentSocks > 0) {
                _uiState.update {
                    it.copy(
                        socksPort = currentSocks,
                        httpTunnelPort = currentHttp
                    )
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            detachEventListener()
            torService = null
            isBound = false
        }
    }

    init {
        registerReceiverSafely()
    }

    fun startTor(settings: TorSettings) {
        if (_uiState.value.connectionState == TorConnectionState.STARTING ||
            _uiState.value.connectionState == TorConnectionState.ON
        ) {
            return
        }

        _uiState.update {
            it.copy(
                connectionState = TorConnectionState.STARTING,
                bootstrapPercent = 5,
                bootstrapSummary = "Preparing torrc configuration…",
                errorMessage = null,
                exitCheckState = ExitCheckState.Idle
            )
        }

        scope.launch {
            try {
                writeTorrc(settings)
                appendLog(LogLevel.INFO, "Updated torrc configuration")

                withContext(Dispatchers.Main) {
                    val intent = Intent(appContext, TorService::class.java).apply {
                        action = TorService.ACTION_START
                    }
                    if (!isBound) {
                        appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
                    }
                    appContext.startService(intent)
                }
                startControlMonitor()
            } catch (t: Throwable) {
                val msg = t.message ?: "Failed to start Tor service"
                appendLog(LogLevel.ERROR, msg)
                _uiState.update {
                    it.copy(
                        connectionState = TorConnectionState.ERROR,
                        errorMessage = msg,
                        bootstrapSummary = "Start failed"
                    )
                }
            }
        }
    }

    fun stopTor() {
        _uiState.update {
            it.copy(
                connectionState = TorConnectionState.STOPPING,
                bootstrapSummary = "Disconnecting…",
                exitCheckState = ExitCheckState.Idle
            )
        }
        monitorJob?.cancel()
        stopCacheObserver()
        detachEventListener()

        if (isBound) {
            runCatching { appContext.unbindService(serviceConnection) }
            isBound = false
        }
        runCatching { appContext.stopService(Intent(appContext, TorService::class.java)) }
        torService = null

        _uiState.update {
            it.copy(
                connectionState = TorConnectionState.OFF,
                bootstrapPercent = 0,
                bootstrapSummary = "Ready to connect",
                socksPort = -1,
                httpTunnelPort = -1
            )
        }
        appendLog(LogLevel.INFO, "Disconnected from Tor")
    }

    suspend fun requestNewIdentity(): Result<Unit> = withContext(Dispatchers.IO) {
        val control = torService?.torControlConnection
            ?: return@withContext Result.failure(IllegalStateException("Tor control port is not ready"))
        return@withContext runCatching {
            control.signal("NEWNYM")
            _uiState.update {
                it.copy(
                    circuitRefreshCount = it.circuitRefreshCount + 1,
                    exitCheckState = ExitCheckState.Idle
                )
            }
            appendLog(LogLevel.BOOTSTRAP, "Sent SIGNAL NEWNYM (new Tor circuit requested)")
        }
    }

    fun verifyExitIp() {
        val socksPort = _uiState.value.socksPort
        if (socksPort <= 0 || _uiState.value.connectionState != TorConnectionState.ON) {
            _uiState.update {
                it.copy(exitCheckState = ExitCheckState.Failure("Connect to Tor before verifying exit IP"))
            }
            return
        }

        _uiState.update { it.copy(exitCheckState = ExitCheckState.Checking) }
        appendLog(LogLevel.INFO, "Verifying exit IP via SOCKS5 127.0.0.1:$socksPort…")

        scope.launch {
            try {
                val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort))
                val client = OkHttpClient.Builder()
                    .proxy(proxy)
                    .connectTimeout(25, TimeUnit.SECONDS)
                    .readTimeout(25, TimeUnit.SECONDS)
                    .build()

                val request = Request.Builder()
                    .url("https://check.torproject.org/api/ip")
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = "Check failed (HTTP ${response.code})"
                        appendLog(LogLevel.WARN, err)
                        _uiState.update { it.copy(exitCheckState = ExitCheckState.Failure(err)) }
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val isTor = json.optBoolean("IsTor", false)
                    val ip = json.optString("IP", "Unknown")
                    _uiState.update {
                        it.copy(exitCheckState = ExitCheckState.Success(ip = ip, isTor = isTor))
                    }
                    appendLog(
                        if (isTor) LogLevel.BOOTSTRAP else LogLevel.WARN,
                        "Exit check complete: $ip (IsTor=$isTor)"
                    )
                }
            } catch (t: Throwable) {
                val err = t.message ?: "Exit IP check failed"
                appendLog(LogLevel.WARN, "Exit check error: $err")
                _uiState.update { it.copy(exitCheckState = ExitCheckState.Failure(err)) }
            }
        }
    }

    suspend fun clearTorCache(): Result<Unit> = withContext(Dispatchers.IO) {
        if (_uiState.value.connectionState == TorConnectionState.ON ||
            _uiState.value.connectionState == TorConnectionState.STARTING
        ) {
            return@withContext Result.failure(IllegalStateException("Disconnect Tor before clearing cache"))
        }
        return@withContext runCatching {
            val torDir = runCatching { TorService.getTorrc(appContext).parentFile }
                .getOrNull()
                ?: File(appContext.filesDir, "tor")
            val cacheDir = File(appContext.cacheDir, "TorService")
            val dirs = listOf(torDir, cacheDir)
            val cacheFileNames = listOf(
                "cached-certs",
                "cached-certs.tmp",
                "cached-consensus",
                "cached-microdesc-consensus",
                "unverified-microdesc-consensus",
                "unverified-microdesc-consensus.tmp",
                "cached-microdescs",
                "cached-microdescs.new",
                "state"
            )
            var deleted = 0
            dirs.forEach { dir ->
                cacheFileNames.forEach { name ->
                    val file = File(dir, name)
                    if (file.exists() && file.deleteRecursively()) {
                        deleted++
                    }
                }
            }
            ensureTorDirectories()
            appendLog(LogLevel.INFO, "Cleared $deleted cached Tor state files")
        }
    }

    fun setLogFilter(filter: LogFilter) {
        _uiState.update { it.copy(logFilter = filter) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun release() {
        monitorJob?.cancel()
        stopCacheObserver()
        detachEventListener()
        if (isReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(statusReceiver) }
            isReceiverRegistered = false
        }
        if (isBound) {
            runCatching { appContext.unbindService(serviceConnection) }
            isBound = false
        }
        scope.cancel()
    }

    private fun registerReceiverSafely() {
        if (isReceiverRegistered) return
        val filter = IntentFilter(TorService.ACTION_STATUS)
        ContextCompat.registerReceiver(
            appContext,
            statusReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isReceiverRegistered = true
    }

    private fun ensureTorDirectories(logIfRecreated: Boolean = false) {
        val torrcParent = runCatching { TorService.getTorrc(appContext).parentFile }.getOrNull()
        val torDataDir = torrcParent?.let { File(it, "data") }
        val torCacheDir = File(appContext.cacheDir, "TorService")
        val torFilesDir = File(appContext.filesDir, "TorService")

        listOfNotNull(appContext.cacheDir, torrcParent, torDataDir, torCacheDir, torFilesDir).forEach { dir ->
            val wasMissing = !dir.exists() || !dir.isDirectory
            if (dir.exists() && !dir.isDirectory) {
                runCatching { dir.delete() }
            }
            if (!dir.exists()) {
                val created = runCatching { dir.mkdirs() }.getOrDefault(false)
                if (!created && !dir.exists()) {
                    appendLog(LogLevel.WARN, "Could not create Tor directory: ${dir.absolutePath}")
                    return@forEach
                }
            }
            runCatching {
                dir.setReadable(true, true)
                dir.setWritable(true, true)
                dir.setExecutable(true, true)
            }
            if (logIfRecreated && wasMissing && dir == torCacheDir) {
                appendLog(LogLevel.INFO, "Recreated missing Tor cache directory")
            }
        }

        if (torCacheDir.exists() && torCacheDir.isDirectory) {
            if (!torCacheDir.canWrite()) {
                appendLog(LogLevel.WARN, "Tor cache directory is not writable: ${torCacheDir.absolutePath}")
            }
            val journal = File(torCacheDir, "cached-microdescs.new")
            if (!journal.exists() && _uiState.value.connectionState != TorConnectionState.ON) {
                runCatching {
                    journal.createNewFile()
                    journal.setReadable(true, true)
                    journal.setWritable(true, true)
                }.onFailure { err ->
                    appendLog(LogLevel.WARN, "Could not pre-create microdesc journal: ${err.message}")
                }
            }
        }
    }

    private fun startCacheObserver() {
        if (cacheObserver != null) return
        val parentCache = appContext.cacheDir
        if (!parentCache.exists()) {
            parentCache.mkdirs()
        }
        val mask = FileObserver.DELETE or FileObserver.DELETE_SELF or FileObserver.MOVED_FROM
        val onEvent: (Int, String?) -> Unit = { _, path ->
            if (path == null || path == "TorService") {
                ensureTorDirectories(logIfRecreated = true)
            }
        }
        val observer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(parentCache, mask) {
                override fun onEvent(event: Int, path: String?) {
                    onEvent(event, path)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            object : FileObserver(parentCache.absolutePath, mask) {
                override fun onEvent(event: Int, path: String?) {
                    onEvent(event, path)
                }
            }
        }
        runCatching {
            observer.startWatching()
            cacheObserver = observer
        }
    }

    private fun stopCacheObserver() {
        val existing = cacheObserver ?: return
        runCatching { existing.stopWatching() }
        cacheObserver = null
    }

    private fun writeTorrc(settings: TorSettings) {
        ensureTorDirectories(logIfRecreated = false)
        val torrcFile = TorService.getTorrc(appContext)
        torrcFile.parentFile?.mkdirs()
        torrcFile.writeText(settingsRepository.buildTorrcContent(settings))
    }

    private fun startControlMonitor() {
        if (monitorJob?.isActive == true) return
        startCacheObserver()
        monitorJob = scope.launch {
            while (isActive) {
                val torCacheDir = File(appContext.cacheDir, "TorService")
                if (!torCacheDir.isDirectory) {
                    ensureTorDirectories(logIfRecreated = true)
                }
                attachEventListenerIfReady()
                val svc = torService
                if (svc != null) {
                    val socks = runCatching { svc.socksPort }.getOrDefault(-1)
                    val http = runCatching { svc.httpTunnelPort }.getOrDefault(-1)
                    if (socks > 0 && socks != _uiState.value.socksPort) {
                        _uiState.update {
                            it.copy(
                                socksPort = socks,
                                httpTunnelPort = http
                            )
                        }
                    }
                }
                val state = _uiState.value.connectionState
                if (state == TorConnectionState.OFF || state == TorConnectionState.ERROR) {
                    break
                }
                delay(1500)
            }
        }
    }

    private fun attachEventListenerIfReady() {
        val control = runCatching { torService?.torControlConnection }.getOrNull() ?: return
        if (control === attachedControlConnection) return
        detachEventListener()
        runCatching {
            control.addRawEventListener(rawEventListener)
            control.setEvents(listOf("STATUS_CLIENT", "NOTICE", "WARN", "ERR"))
            attachedControlConnection = control
            appendLog(LogLevel.INFO, "Attached live Tor control listener")
        }.onFailure { err ->
            appendLog(LogLevel.WARN, "Control listener unavailable: ${err.message}")
        }
    }

    private fun detachEventListener() {
        val existing = attachedControlConnection ?: return
        runCatching { existing.removeRawEventListener(rawEventListener) }
        attachedControlConnection = null
    }

    private fun handleControlEvent(keyword: String, data: String) {
        when (keyword.uppercase(Locale.US)) {
            "STATUS_CLIENT" -> {
                if (data.contains("BOOTSTRAP")) {
                    val progress = progressRegex.find(data)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val summary = summaryRegex.find(data)?.groupValues?.getOrNull(1)
                    if (progress != null && progress in 30..60) {
                        ensureTorDirectories(logIfRecreated = true)
                    }
                    _uiState.update { current ->
                        current.copy(
                            bootstrapPercent = progress ?: current.bootstrapPercent,
                            bootstrapSummary = summary ?: current.bootstrapSummary,
                            connectionState = if (progress == 100) TorConnectionState.ON else current.connectionState
                        )
                    }
                    val display = buildString {
                        if (progress != null) append("[$progress%] ")
                        append(summary ?: data)
                    }
                    appendLog(LogLevel.BOOTSTRAP, display)
                } else {
                    appendLog(LogLevel.INFO, data)
                }
            }

            "WARN" -> {
                if (data.contains("cache/TorService", ignoreCase = true) ||
                    data.contains("No such file or directory", ignoreCase = true)
                ) {
                    ensureTorDirectories(logIfRecreated = true)
                }
                appendLog(LogLevel.WARN, data)
            }

            "ERR" -> {
                appendLog(LogLevel.ERROR, data)
                _uiState.update { it.copy(errorMessage = data) }
            }

            else -> appendLog(LogLevel.INFO, data)
        }
    }

    private fun appendLog(level: LogLevel, message: String) {
        _uiState.update { current ->
            val latest = current.logs.firstOrNull()
            if (latest != null && latest.level == level && latest.message == message) {
                return@update current
            }
            val entry = TorLogEntry(
                id = logIdCounter.getAndIncrement(),
                timestamp = timeFormatter.format(Date()),
                level = level,
                message = message
            )
            val updated = (listOf(entry) + current.logs).take(250)
            current.copy(logs = updated)
        }
    }
}

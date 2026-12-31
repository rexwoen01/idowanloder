package com.example.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import kotlin.random.Random

/**
 * Shared automatic retry, exponential backoff, network-recovery observer, and durable
 * multi-day resume metadata helper used by BOTH [VideoDownloadEngine] and [AdmDownloadEngine].
 */
object DownloadRetrySupport {

    val RETRY_BACKOFF_MS = longArrayOf(3_000L, 6_000L, 12_000L, 24_000L, 45_000L)
    const val MAX_AUTO_RETRIES = 5

    fun delayForAttempt(attemptIndex: Int): Long {
        val base = RETRY_BACKOFF_MS[attemptIndex.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)]
        // Add ±12% jitter so parallel downloads do not retry at the exact same millisecond
        val jitterFactor = 0.88 + (Random.nextDouble() * 0.24)
        return (base * jitterFactor).toLong().coerceAtLeast(1_500L)
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isExpiredLinkHttpCode(code: Int): Boolean =
        code == 401 || code == 403 || code == 404 || code == 410

    fun isRetryableHttpCode(code: Int): Boolean =
        code == 408 || code == 425 || code == 429 || code in 500..504 || code in 520..526

    fun extractHttpCodeFromMessage(message: String?): Int? {
        if (message.isNullOrBlank()) return null
        return Regex("""\bHTTP\s+(\d{3})\b""", RegexOption.IGNORE_CASE)
            .find(message)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
    }

    fun isRetryableError(error: Throwable?): Boolean {
        if (error == null) return false
        if (error is CancellationException) return false
        val msg = error.message.orEmpty()
        if (msg.contains("DRM", ignoreCase = true) ||
            msg.contains("کپچا", ignoreCase = true) ||
            msg.contains("CAPTCHA", ignoreCase = true) ||
            msg.contains("Invalid URL", ignoreCase = true) ||
            msg.contains("ذخیره فایل", ignoreCase = true) ||
            msg.contains("Storage write failed", ignoreCase = true)
        ) {
            return false
        }
        val httpCode = extractHttpCodeFromMessage(msg)
        if (httpCode != null) {
            return isRetryableHttpCode(httpCode)
        }
        return error is UnknownHostException ||
            error is SocketTimeoutException ||
            error is ConnectException ||
            error is NoRouteToHostException ||
            error is SocketException ||
            error is ProtocolException ||
            error is SSLException ||
            error is InterruptedIOException ||
            error is java.io.EOFException ||
            error is java.io.IOException ||
            msg.contains("timeout", ignoreCase = true) ||
            msg.contains("reset", ignoreCase = true) ||
            msg.contains("ناقص", ignoreCase = true) ||
            msg.contains("Connection", ignoreCase = true) ||
            msg.contains("network", ignoreCase = true) ||
            msg.contains("failed to connect", ignoreCase = true) ||
            msg.contains("unable to resolve host", ignoreCase = true)
    }

    fun parseTotalFromContentRange(contentRange: String?): Long? {
        if (contentRange.isNullOrBlank()) return null
        val raw = contentRange.substringAfterLast('/').trim()
        if (raw == "*" || raw.isBlank()) return null
        return raw.toLongOrNull()?.takeIf { it > 0L }
    }

    /** Returns only strong ETags (never weak `W/...`) suitable for `If-Range`. */
    fun strongEtag(raw: String?): String? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (clean.startsWith("W/", ignoreCase = true)) return null
        return clean
    }

    /** Returns the best validator header value for HTTP `If-Range`. */
    fun ifRangeValue(etag: String?, lastModified: String?): String? =
        strongEtag(etag) ?: lastModified?.trim()?.takeIf { it.isNotBlank() }

    /**
     * Checks whether a partial download from earlier (even days ago) still matches the server file.
     * Missing validators return true so CDNs that omit ETag/Last-Modified keep partial progress.
     */
    fun canResumeWithValidators(
        savedEtag: String?,
        savedLastModified: String?,
        serverEtag: String?,
        serverLastModified: String?
    ): Boolean {
        val sTag = strongEtag(savedEtag)
        val srvTag = strongEtag(serverEtag)
        if (sTag != null && srvTag != null) return sTag == srvTag
        val sLm = savedLastModified?.trim()?.takeIf { it.isNotBlank() }
        val srvLm = serverLastModified?.trim()?.takeIf { it.isNotBlank() }
        if (sLm != null && srvLm != null) return sLm == srvLm
        return true
    }

    /**
     * Sleeps for [delayMs], waking up early if [networkFlow] reports connectivity restoration.
     * Returns `true` if woken early by network restoration, `false` if timer elapsed.
     */
    suspend fun awaitDelayOrNetwork(delayMs: Long, networkFlow: SharedFlow<Unit>): Boolean {
        return withTimeoutOrNull(delayMs.coerceAtLeast(500L)) {
            networkFlow.first()
            true
        } ?: false
    }

    fun formatRetryCountdownMsg(delayMs: Long, attempt: Int, maxRetries: Int): String {
        val sec = ((delayMs + 500L) / 1000L).coerceAtLeast(1L)
        return "قطع اتصال — تلاش مجدد تا ${sec}ث دیگر ($attempt/$maxRetries)"
    }

    fun formatWaitingForNetworkMsg(): String =
        "در انتظار بازیابی اینترنت برای ادامه خودکار…"

    fun formatRefreshingLinkMsg(): String =
        "لینک قدیمی منقضی شده — در حال تازه‌سازی و ادامه…"

    /**
     * Process-wide debounced network-recovery signal so active retry timers wake up immediately
     * and offline-parked downloads resume automatically once connectivity returns.
     */
    class NetworkRecoveryMonitor(private val context: Context) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val registered = AtomicBoolean(false)
        private val wasOffline = AtomicBoolean(!isNetworkAvailable(context))
        private var debounceJob: Job? = null

        private val _onNetworkRestored = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        val onNetworkRestored: SharedFlow<Unit> = _onNetworkRestored.asSharedFlow()

        private val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                emitRestoredDebounced()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (online && wasOffline.getAndSet(false)) {
                    emitRestoredDebounced()
                } else if (!online) {
                    wasOffline.set(true)
                }
            }

            override fun onLost(network: Network) {
                if (!isNetworkAvailable(context)) {
                    wasOffline.set(true)
                }
            }
        }

        private fun emitRestoredDebounced() {
            wasOffline.set(false)
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(700L)
                _onNetworkRestored.tryEmit(Unit)
            }
        }

        fun ensureStarted() {
            if (!registered.compareAndSet(false, true)) return
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            runCatching {
                cm.registerDefaultNetworkCallback(callback)
            }.onFailure {
                runCatching {
                    val req = NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build()
                    cm.registerNetworkCallback(req, callback)
                }.onFailure {
                    registered.set(false)
                }
            }
        }
    }

    /** Durable sidecar metadata for multi-day resume resilience without Room migrations. */
    data class ResumeMeta(
        val effectiveUrl: String = "",
        val etag: String = "",
        val lastModified: String = "",
        val totalBytes: Long = 0L,
        val updatedAt: Long = System.currentTimeMillis()
    ) {
        companion object {
            fun read(file: File): ResumeMeta? {
                if (!file.exists()) return null
                return runCatching {
                    val props = Properties()
                    FileInputStream(file).use { props.load(it) }
                    ResumeMeta(
                        effectiveUrl = props.getProperty("effectiveUrl").orEmpty(),
                        etag = props.getProperty("etag").orEmpty(),
                        lastModified = props.getProperty("lastModified").orEmpty(),
                        totalBytes = props.getProperty("totalBytes")?.toLongOrNull() ?: 0L,
                        updatedAt = props.getProperty("updatedAt")?.toLongOrNull() ?: 0L
                    )
                }.getOrNull()
            }

            fun write(file: File, meta: ResumeMeta) {
                runCatching {
                    file.parentFile?.mkdirs()
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    val props = Properties().apply {
                        setProperty("effectiveUrl", meta.effectiveUrl)
                        setProperty("etag", meta.etag)
                        setProperty("lastModified", meta.lastModified)
                        setProperty("totalBytes", meta.totalBytes.toString())
                        setProperty("updatedAt", meta.updatedAt.toString())
                    }
                    FileOutputStream(tmp).use { props.store(it, "idowanloder resume meta") }
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                }
            }
        }
    }
}

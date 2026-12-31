package com.example.data.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.example.R
import com.example.data.extractor.SessionAndCaptchaGuard
import com.example.data.local.AdmDownloadEntity
import com.example.data.local.AdmRepository
import com.example.data.model.AdmCategory
import com.example.data.model.AdmFormatters
import com.example.data.model.AdmPostAction
import com.example.data.model.AdmProbeResult
import com.example.data.model.AdmSettings
import com.example.data.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private data class PartRange(
    val index: Int,
    val start: Long,
    val end: Long,
    val done: Long = 0L
) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
    val isComplete: Boolean get() = done >= length
}

private class CaptchaRequiredException : Exception("CAPTCHA required")
private class RangeRestartRequiredException(message: String) : Exception(message)
private class AlreadyCompleteException(val totalBytes: Long) : Exception("Already complete")

class AdmDownloadEngine(
    private val context: Context,
    private val repository: AdmRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channelId = DownloadForegroundService.CHANNEL_ID
    private val tmpDir: File by lazy {
        File(context.filesDir, "adm_tmp").apply { mkdirs() }
    }
    private val networkMonitor = DownloadRetrySupport.NetworkRecoveryMonitor(context)
    private val waitingForNetworkIds = ConcurrentHashMap<Long, AdmSettings>()

    private val client: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 128
            maxRequestsPerHost = 32
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val runGenerations = ConcurrentHashMap<Long, Long>()
    private val activeCalls = ConcurrentHashMap<Long, MutableSet<Call>>()
    private val dispatchMutex = Mutex()
    private val partMetaMutex = ConcurrentHashMap<Long, Mutex>()

    @Volatile
    private var latestSettings: AdmSettings = AdmSettings()
    private var schedulerJob: Job? = null
    private var lastScheduleKey: String = ""

    init {
        ensureNotificationChannel()
        networkMonitor.ensureStarted()
        scope.launch {
            networkMonitor.onNetworkRestored.collect {
                onNetworkRestored()
            }
        }
    }

    private fun onNetworkRestored() {
        val snapshot = waitingForNetworkIds.entries.toList()
        if (snapshot.isEmpty()) return
        scope.launch {
            var shouldDispatch = false
            for ((id, savedSettings) in snapshot) {
                val effectiveSettings = latestSettings
                if (!effectiveSettings.autoResumeOnError && !savedSettings.autoResumeOnError) {
                    waitingForNetworkIds.remove(id)
                    continue
                }
                if (effectiveSettings.wifiOnly && !isOnWifi()) continue
                if (effectiveSettings.stopOnLowBattery && getBatteryPercent() <= effectiveSettings.lowBatteryPercent) {
                    continue
                }
                val entity = repository.getById(id)
                if (entity == null ||
                    entity.status == DownloadStatus.COMPLETED.name ||
                    entity.status == DownloadStatus.CANCELLED.name ||
                    entity.status == DownloadStatus.PAUSED.name ||
                    entity.errorMessage == CAPTCHA_PAUSE_MSG
                ) {
                    waitingForNetworkIds.remove(id)
                    continue
                }
                waitingForNetworkIds.remove(id)
                repository.updateStatus(id, DownloadStatus.PENDING, error = null)
                shouldDispatch = true
            }
            if (shouldDispatch) {
                dispatchQueue(latestSettings)
            }
        }
    }

    fun updateSettingsSnapshot(settings: AdmSettings) {
        latestSettings = settings
        if (settings.schedulerEnabled) {
            ensureSchedulerRunning()
        } else {
            schedulerJob?.cancel()
            schedulerJob = null
        }
    }

    private fun nextRunGen(id: Long): Long {
        val next = (runGenerations[id] ?: 0L) + 1L
        runGenerations[id] = next
        return next
    }

    private fun isRunActive(id: Long, gen: Long): Boolean = runGenerations[id] == gen

    private fun registerCall(id: Long, call: Call) {
        val set = activeCalls.getOrPut(id) { ConcurrentHashMap.newKeySet() }
        set.add(call)
    }

    private fun unregisterCall(id: Long, call: Call) {
        activeCalls[id]?.remove(call)
    }

    private fun abortCalls(id: Long) {
        activeCalls.remove(id)?.forEach { call ->
            runCatching { call.cancel() }
        }
    }

    private fun tempFile(id: Long): File = File(tmpDir, "adm_${id}.part")
    private fun partsFile(id: Long): File = File(tmpDir, "adm_${id}.parts")
    private fun metaFile(id: Long): File = File(tmpDir, "adm_${id}.meta")

    private fun saveResumeMeta(
        id: Long,
        effectiveUrl: String,
        etag: String? = null,
        lastModified: String? = null,
        totalBytes: Long = 0L
    ) {
        val prev = DownloadRetrySupport.ResumeMeta.read(metaFile(id))
        DownloadRetrySupport.ResumeMeta.write(
            metaFile(id),
            DownloadRetrySupport.ResumeMeta(
                effectiveUrl = effectiveUrl.ifBlank { prev?.effectiveUrl.orEmpty() },
                etag = DownloadRetrySupport.strongEtag(etag) ?: prev?.etag.orEmpty(),
                lastModified = lastModified?.trim()?.takeIf { it.isNotBlank() } ?: prev?.lastModified.orEmpty(),
                totalBytes = totalBytes.takeIf { it > 0L } ?: prev?.totalBytes ?: 0L,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun cleanupTempFiles(id: Long) {
        waitingForNetworkIds.remove(id)
        runCatching { tempFile(id).delete() }
        runCatching { partsFile(id).delete() }
        runCatching { metaFile(id).delete() }
    }

    private fun ensureSchedulerRunning() {
        if (schedulerJob?.isActive == true) return
        schedulerJob = scope.launch {
            while (isActive) {
                delay(20_000L)
                val settings = latestSettings
                if (!settings.schedulerEnabled) continue
                val cal = java.util.Calendar.getInstance()
                val nowHm = String.format(
                    Locale.US,
                    "%02d:%02d",
                    cal.get(java.util.Calendar.HOUR_OF_DAY),
                    cal.get(java.util.Calendar.MINUTE)
                )
                val key = "${cal.get(java.util.Calendar.DAY_OF_YEAR)}-$nowHm"
                if (key == lastScheduleKey) continue
                if (nowHm == settings.scheduleStartTime.trim()) {
                    lastScheduleKey = key
                    startAll(settings)
                } else if (nowHm == settings.scheduleStopTime.trim()) {
                    lastScheduleKey = key
                    pauseAll()
                }
            }
        }
    }

    suspend fun probeUrl(
        rawUrl: String,
        userAgent: String = "",
        referer: String = ""
    ): Result<AdmProbeResult> = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
        }

        val ua = userAgent.ifBlank {
            SessionAndCaptchaGuard.userAgentFor(cleanUrl, referer, DEFAULT_USER_AGENT)
        }
        val cookies = SessionAndCaptchaGuard.cookiesFor(cleanUrl, referer)

        fun buildReq(methodHead: Boolean, addRange: Boolean): Request {
            return Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", ua)
                .apply {
                    if (referer.isNotBlank()) header("Referer", referer)
                    if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                    if (addRange) header("Range", "bytes=0-0")
                    if (methodHead) head() else get()
                }
                .build()
        }

        runCatching {
            var totalBytes = -1L
            var supportsRange = false
            var disposition: String? = null
            var contentType: String? = null
            var finalUrl = cleanUrl

            runCatching {
                client.newCall(buildReq(methodHead = true, addRange = false)).execute().use { resp ->
                    finalUrl = resp.request.url.toString()
                    disposition = resp.header("Content-Disposition")
                    contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()
                    totalBytes = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    supportsRange = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                }
            }

            if (totalBytes <= 0L || !supportsRange) {
                runCatching {
                    client.newCall(buildReq(methodHead = false, addRange = true)).execute().use { resp ->
                        finalUrl = resp.request.url.toString()
                        if (disposition.isNullOrBlank()) disposition = resp.header("Content-Disposition")
                        if (contentType.isNullOrBlank()) {
                            contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()
                        }
                        if (resp.code == 206) {
                            supportsRange = true
                            val rangeHeader = resp.header("Content-Range")
                            val totalFromRange = rangeHeader?.substringAfter('/')?.trim()?.toLongOrNull()
                            if (totalFromRange != null && totalFromRange > 0L) {
                                totalBytes = totalFromRange
                            }
                        } else if (resp.isSuccessful) {
                            val cl = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                            if (cl > 0L) totalBytes = cl
                            if (resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true) {
                                supportsRange = true
                            }
                        }
                    }
                }
            }

            val parsedName = parseDispositionFileName(disposition)
                ?: AdmFormatters.inferFileNameFromUrl(finalUrl)
            val category = AdmCategory.detect(parsedName, contentType)

            AdmProbeResult(
                finalUrl = finalUrl,
                fileName = AdmFormatters.sanitizeFileName(parsedName),
                totalBytes = totalBytes.coerceAtLeast(0L),
                mimeType = contentType,
                supportsRange = supportsRange,
                category = category
            )
        }
    }

    private fun parseDispositionFileName(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val utf8Match = Regex("filename\\*\\s*=\\s*(?:UTF-8''|utf-8'')([^;\\r\\n]+)").find(disposition)
        if (utf8Match != null) {
            val raw = utf8Match.groupValues[1].trim().trim('"')
            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            if (decoded.isNotBlank()) return decoded
        }
        val stdMatch = Regex("filename\\s*=\\s*\"?([^\";\\r\\n]+)\"?").find(disposition)
        return stdMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun getBatteryPercent(): Int {
        return runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) (level * 100) / scale else 100
        }.getOrDefault(100)
    }

    fun enqueueAndMaybeStart(id: Long, startNow: Boolean, settings: AdmSettings) {
        latestSettings = settings
        if (!startNow) return
        waitingForNetworkIds.remove(id)
        scope.launch {
            repository.updateStatus(id, DownloadStatus.PENDING, error = null)
            dispatchQueue(settings)
        }
    }

    fun pauseDownload(id: Long) {
        waitingForNetworkIds.remove(id)
        nextRunGen(id)
        activeJobs.remove(id)?.cancel()
        abortCalls(id)
        cancelNotification(id)
        DownloadForegroundService.reportFinished(context, "adm_$id")
        scope.launch {
            repository.updateStatus(id, DownloadStatus.PAUSED, error = null)
            dispatchQueue(latestSettings)
        }
    }

    fun restartDownload(id: Long, settings: AdmSettings) {
        latestSettings = settings
        waitingForNetworkIds.remove(id)
        nextRunGen(id)
        activeJobs.remove(id)?.cancel()
        abortCalls(id)
        cleanupTempFiles(id)
        VideoThumbnailGenerator.deleteAdmThumb(context, id)
        scope.launch {
            repository.resetForRestart(id)
            dispatchQueue(settings)
        }
    }

    fun deleteDownload(id: Long) {
        waitingForNetworkIds.remove(id)
        nextRunGen(id)
        activeJobs.remove(id)?.cancel()
        abortCalls(id)
        cancelNotification(id)
        DownloadForegroundService.reportFinished(context, "adm_$id")
        cleanupTempFiles(id)
        VideoThumbnailGenerator.deleteAdmThumb(context, id)
        scope.launch {
            repository.deleteById(id)
            dispatchQueue(latestSettings)
        }
    }

    fun startAll(settings: AdmSettings) {
        latestSettings = settings
        scope.launch {
            val items = repository.getAllOnce()
            items.filter {
                it.status == DownloadStatus.PAUSED.name || it.status == DownloadStatus.FAILED.name
            }.forEach { item ->
                repository.updateStatus(item.id, DownloadStatus.PENDING, error = null)
            }
            dispatchQueue(settings)
        }
    }

    fun pauseAll() {
        val ids = activeJobs.keys.toList()
        ids.forEach { id ->
            nextRunGen(id)
            activeJobs.remove(id)?.cancel()
            abortCalls(id)
            cancelNotification(id)
            DownloadForegroundService.reportFinished(context, "adm_$id")
        }
        scope.launch {
            val items = repository.getAllOnce()
            items.filter {
                it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PENDING.name
            }.forEach { item ->
                repository.updateStatus(item.id, DownloadStatus.PAUSED, error = null)
            }
        }
    }

    fun dispatchQueue(settings: AdmSettings = latestSettings) {
        latestSettings = settings
        scope.launch {
            dispatchMutex.withLock {
                if (settings.wifiOnly && !isOnWifi()) return@withLock
                if (settings.stopOnLowBattery && getBatteryPercent() <= settings.lowBatteryPercent) return@withLock

                val maxConcurrent = settings.simultaneousDownloads.coerceIn(1, 3)
                val runningCount = activeJobs.values.count { it.isActive }
                val slots = (maxConcurrent - runningCount).coerceAtLeast(0)
                if (slots == 0) return@withLock

                val pending = repository.getAllOnce()
                    .filter { it.status == DownloadStatus.PENDING.name && activeJobs[it.id]?.isActive != true }
                    .take(slots)

                pending.forEach { entity ->
                    val gen = nextRunGen(entity.id)
                    val job = scope.launch {
                        runDownloadTask(entity.id, gen, settings)
                    }
                    activeJobs[entity.id] = job
                }
            }
        }
    }

    private suspend fun runDownloadTask(id: Long, gen: Long, settings: AdmSettings) {
        var attempt = 0
        var rangeRestarted = false
        var linkRefreshed = false
        val maxRetries = if (settings.autoResumeOnError) DownloadRetrySupport.MAX_AUTO_RETRIES else 0
        try {
            while (isRunActive(id, gen)) {
                val entity = repository.getById(id) ?: return
                if (entity.status == DownloadStatus.PAUSED.name ||
                    entity.status == DownloadStatus.CANCELLED.name ||
                    entity.status == DownloadStatus.COMPLETED.name
                ) {
                    waitingForNetworkIds.remove(id)
                    return
                }

                if (settings.wifiOnly && !isOnWifi()) {
                    waitingForNetworkIds[id] = settings
                    repository.updateStatus(id, DownloadStatus.PAUSED, error = "Wi-Fi required")
                    return
                }
                if (settings.stopOnLowBattery && getBatteryPercent() <= settings.lowBatteryPercent) {
                    repository.updateStatus(id, DownloadStatus.PAUSED, error = "Low battery")
                    return
                }

                DownloadForegroundService.reportActive(
                    context = context,
                    key = "adm_$id",
                    title = entity.fileName,
                    downloadedBytes = entity.downloadedBytes,
                    totalBytes = entity.totalBytes,
                    speedBytesPerSec = 0L,
                    isVideo = false
                )

                val outcome = runSingleAttempt(entity, gen, settings, allowFreshUrlFallback = !linkRefreshed)
                if (outcome == AttemptResult.COMPLETED || outcome == AttemptResult.STOPPED) {
                    waitingForNetworkIds.remove(id)
                    return
                }
                if (!isRunActive(id, gen)) return

                if (outcome == AttemptResult.REFRESH_URL_AND_RETRY && !linkRefreshed) {
                    linkRefreshed = true
                    repository.updateStatus(id, DownloadStatus.PENDING, error = DownloadRetrySupport.formatRefreshingLinkMsg())
                    continue
                }
                if (outcome == AttemptResult.RESTART_FROM_ZERO && !rangeRestarted) {
                    rangeRestarted = true
                    repository.updateStatus(id, DownloadStatus.PENDING, error = "بازه فایل قدیمی تغییر کرده — شروع مجدد از ابتدا")
                    continue
                }

                if (outcome == AttemptResult.WAITING_NETWORK || !DownloadRetrySupport.isNetworkAvailable(context)) {
                    if (settings.autoResumeOnError) {
                        waitingForNetworkIds[id] = settings
                        repository.updateStatus(
                            id,
                            DownloadStatus.FAILED,
                            error = DownloadRetrySupport.formatWaitingForNetworkMsg()
                        )
                    }
                    DownloadForegroundService.reportFinished(context, "adm_$id")
                    return
                }

                if (attempt < maxRetries) {
                    val waitMs = DownloadRetrySupport.delayForAttempt(attempt)
                    attempt++
                    repository.updateStatus(
                        id,
                        DownloadStatus.PENDING,
                        error = DownloadRetrySupport.formatRetryCountdownMsg(waitMs, attempt, maxRetries)
                    )
                    DownloadRetrySupport.awaitDelayOrNetwork(waitMs, networkMonitor.onNetworkRestored)
                } else {
                    if (settings.autoResumeOnError) {
                        waitingForNetworkIds[id] = settings
                    }
                    return
                }
            }
        } catch (_: CancellationException) {
            // Normal pause/cancel
        } finally {
            activeCalls.remove(id)
            if (isRunActive(id, gen)) {
                activeJobs.remove(id)
                DownloadForegroundService.reportFinished(context, "adm_$id")
            }
            dispatchQueue(latestSettings)
        }
    }

    private enum class AttemptResult {
        COMPLETED,
        STOPPED,
        RETRYABLE_ERROR,
        WAITING_NETWORK,
        RESTART_FROM_ZERO,
        REFRESH_URL_AND_RETRY
    }

    private data class AdmHeaderProbe(
        val finalUrl: String,
        val totalBytes: Long,
        val supportsRange: Boolean,
        val etag: String?,
        val lastModified: String?,
        val httpCode: Int?
    )

    private fun quickHeaderProbe(
        url: String,
        ua: String,
        referer: String,
        cookies: String?
    ): AdmHeaderProbe? {
        fun executeProbe(head: Boolean): AdmHeaderProbe? {
            return runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .apply {
                        if (referer.isNotBlank()) header("Referer", referer)
                        if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                        if (head) head() else header("Range", "bytes=0-0").get()
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    val rangeTotal = DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                    val cl = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                    val acceptsRange = resp.code == 206 ||
                        resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    AdmHeaderProbe(
                        finalUrl = resp.request.url.toString(),
                        totalBytes = rangeTotal ?: cl ?: 0L,
                        supportsRange = acceptsRange,
                        etag = resp.header("ETag"),
                        lastModified = resp.header("Last-Modified"),
                        httpCode = resp.code
                    )
                }
            }.getOrNull()
        }
        val rangeRes = executeProbe(head = false)
        if (rangeRes != null && (rangeRes.totalBytes > 0L || (rangeRes.httpCode != null && DownloadRetrySupport.isExpiredLinkHttpCode(rangeRes.httpCode)))) {
            return rangeRes
        }
        return executeProbe(head = true) ?: rangeRes
    }

    private suspend fun runSingleAttempt(
        initialEntity: AdmDownloadEntity,
        gen: Long,
        settings: AdmSettings,
        allowFreshUrlFallback: Boolean
    ): AttemptResult {
        val id = initialEntity.id
        var totalBytes = initialEntity.totalBytes
        var supportsRange = initialEntity.supportsRange
        val savedMeta = DownloadRetrySupport.ResumeMeta.read(metaFile(id))
        var effectiveUrl = savedMeta?.effectiveUrl
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: initialEntity.url
        val ua = initialEntity.userAgent.ifBlank {
            SessionAndCaptchaGuard.userAgentFor(effectiveUrl, initialEntity.referer, DEFAULT_USER_AGENT)
        }
        val referer = initialEntity.referer
        val freshCookies = SessionAndCaptchaGuard.cookiesFor(effectiveUrl, referer)

        val partFile = tempFile(id)
        val partsMetaFile = partsFile(id)
        val hasExistingPartial = partFile.exists() && partFile.length() > 0L ||
            (partsMetaFile.exists() && loadParts(partsMetaFile).any { it.done > 0L })

        // Validate server state when resuming (especially multi-day stale downloads) or probing unknown size
        if (totalBytes <= 0L || hasExistingPartial) {
            val probe = quickHeaderProbe(effectiveUrl, ua, referer, freshCookies)
            if (probe != null) {
                if (probe.httpCode != null && DownloadRetrySupport.isExpiredLinkHttpCode(probe.httpCode)) {
                    // If our cached redirect URL expired after days, re-probe the original entry URL!
                    if (allowFreshUrlFallback && effectiveUrl != initialEntity.url) {
                        val origProbe = quickHeaderProbe(
                            initialEntity.url,
                            ua,
                            referer,
                            SessionAndCaptchaGuard.cookiesFor(initialEntity.url, referer)
                        )
                        if (origProbe != null && origProbe.httpCode != null && origProbe.httpCode in 200..299) {
                            effectiveUrl = origProbe.finalUrl
                            val sizeMismatch = totalBytes > 0L && origProbe.totalBytes > 0L && origProbe.totalBytes != totalBytes
                            if (sizeMismatch) {
                                runCatching { partFile.delete() }
                                runCatching { partsMetaFile.delete() }
                            }
                            if (origProbe.totalBytes > 0L) totalBytes = origProbe.totalBytes
                            supportsRange = origProbe.supportsRange
                            saveResumeMeta(id, effectiveUrl, origProbe.etag, origProbe.lastModified, totalBytes)
                        } else {
                            return AttemptResult.REFRESH_URL_AND_RETRY
                        }
                    } else if (allowFreshUrlFallback) {
                        return AttemptResult.REFRESH_URL_AND_RETRY
                    } else {
                        repository.updateStatus(id, DownloadStatus.FAILED, error = "HTTP ${probe.httpCode}")
                        return AttemptResult.STOPPED
                    }
                } else {
                    val serverChanged = hasExistingPartial && (
                        (totalBytes > 0L && probe.totalBytes > 0L && probe.totalBytes != totalBytes) ||
                            !DownloadRetrySupport.canResumeWithValidators(
                                savedEtag = savedMeta?.etag,
                                savedLastModified = savedMeta?.lastModified,
                                serverEtag = probe.etag,
                                serverLastModified = probe.lastModified
                            )
                        )
                    if (serverChanged) {
                        runCatching { partFile.delete() }
                        runCatching { partsMetaFile.delete() }
                    }
                    effectiveUrl = probe.finalUrl.ifBlank { effectiveUrl }
                    if (probe.totalBytes > 0L) totalBytes = probe.totalBytes
                    if (probe.supportsRange) supportsRange = true
                    saveResumeMeta(id, effectiveUrl, probe.etag, probe.lastModified, totalBytes)
                }
            } else if (!DownloadRetrySupport.isNetworkAvailable(context)) {
                return AttemptResult.WAITING_NETWORK
            }
        }

        val desiredThreads = initialEntity.threads.coerceIn(1, 9)
        val useMultipart = supportsRange && totalBytes >= 1_048_576L && desiredThreads > 1

        if (!isRunActive(id, gen)) return AttemptResult.STOPPED

        var parts = if (useMultipart) loadParts(partsMetaFile) else emptyList()
        if (useMultipart && (parts.isEmpty() || parts.sumOf { it.length } != totalBytes)) {
            parts = createPartRanges(totalBytes, desiredThreads)
            saveParts(partsMetaFile, parts)
        }

        // Pre-allocate empty file ("Creating file..." phase) if enabled and file is fresh
        val alreadyStarted = if (useMultipart) parts.any { it.done > 0L } else partFile.exists() && partFile.length() > 0L
        val freeBytes = AdmFormatters.getDeviceFreeBytes()
        if (initialEntity.preallocate && !alreadyStarted && totalBytes in 2_097_152L..(freeBytes - 50_000_000L)) {
            val okPre = preallocateWithProgress(id, gen, partFile, totalBytes, initialEntity.elapsedSeconds)
            if (!okPre) {
                return if (isRunActive(id, gen)) AttemptResult.RETRYABLE_ERROR else AttemptResult.STOPPED
            }
        }

        val baseElapsed = initialEntity.elapsedSeconds
        val startWallMs = System.currentTimeMillis()
        val liveBytes = AtomicLong(
            if (useMultipart) parts.sumOf { it.done }
            else if (partFile.exists()) partFile.length() else 0L
        )
        val smoothedSpeed = AtomicLong(0L)
        val failedFlag = AtomicBoolean(false)
        val rangeRestartFlag = AtomicBoolean(false)
        val refreshUrlFlag = AtomicBoolean(false)
        val alreadyCompleteFlag = AtomicBoolean(false)
        val lastError = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val bytesPerSecLimit = (initialEntity.speedLimitKbps.takeIf { it > 0 } ?: settings.speedLimitKbps)
            .toLong() * 1024L

        repository.updateProgress(
            id = id,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = liveBytes.get(),
            totalBytes = totalBytes,
            speedBytesPerSec = 0L,
            elapsedSeconds = baseElapsed,
            isPreallocating = false,
            supportsRange = supportsRange
        )

        val tickerJob = scope.launch {
            var prevBytes = liveBytes.get()
            var prevMs = System.currentTimeMillis()
            while (isActive && isRunActive(id, gen)) {
                delay(350L)
                if (!isRunActive(id, gen)) break
                val nowMs = System.currentTimeMillis()
                val curBytes = liveBytes.get()
                val dtMs = (nowMs - prevMs).coerceAtLeast(1L)
                val instant = ((curBytes - prevBytes).coerceAtLeast(0L) * 1000L) / dtMs
                val prevSmoothed = smoothedSpeed.get()
                val nextSmoothed = if (prevSmoothed == 0L) instant else (prevSmoothed * 3L + instant * 7L) / 10L
                smoothedSpeed.set(nextSmoothed)
                prevBytes = curBytes
                prevMs = nowMs

                val elapsed = baseElapsed + ((nowMs - startWallMs) / 1000L)
                repository.updateProgress(
                    id = id,
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = curBytes,
                    totalBytes = totalBytes,
                    speedBytesPerSec = nextSmoothed,
                    elapsedSeconds = elapsed,
                    isPreallocating = false,
                    supportsRange = supportsRange
                )
                DownloadForegroundService.reportActive(
                    context = context,
                    key = "adm_$id",
                    title = initialEntity.fileName,
                    downloadedBytes = curBytes,
                    totalBytes = totalBytes,
                    speedBytesPerSec = nextSmoothed,
                    isVideo = false
                )

                if (settings.stopOnLowBattery && getBatteryPercent() <= settings.lowBatteryPercent) {
                    pauseDownload(id)
                    break
                }
            }
        }

        try {
            if (useMultipart) {
                if (!partFile.exists()) {
                    RandomAccessFile(partFile, "rw").use { raf -> raf.setLength(totalBytes) }
                }
                val perThreadLimit = if (bytesPerSecLimit > 0L) (bytesPerSecLimit / parts.size.coerceAtLeast(1)) else 0L
                val mutex = partMetaMutex.getOrPut(id) { Mutex() }
                val mutableParts = parts.toMutableList()
                val cookies = SessionAndCaptchaGuard.cookiesFor(effectiveUrl, referer)
                val ifRange = DownloadRetrySupport.ifRangeValue(savedMeta?.etag, savedMeta?.lastModified)

                coroutineScope {
                    val jobs = mutableParts.filterNot { it.isComplete }.map { part ->
                        async(Dispatchers.IO) {
                            try {
                                downloadPartRange(
                                    id = id,
                                    gen = gen,
                                    url = effectiveUrl,
                                    ua = ua,
                                    referer = referer,
                                    cookies = cookies,
                                    ifRange = ifRange,
                                    file = partFile,
                                    part = part,
                                    totalBytes = totalBytes,
                                    limitBytesPerSec = perThreadLimit,
                                    liveBytes = liveBytes,
                                    onPartUpdated = { updated ->
                                        mutex.withLock {
                                            val idx = mutableParts.indexOfFirst { it.index == updated.index }
                                            if (idx >= 0) {
                                                mutableParts[idx] = updated
                                                saveParts(partsMetaFile, mutableParts)
                                            }
                                        }
                                    }
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: CaptchaRequiredException) {
                                failedFlag.set(true)
                                lastError.set(CAPTCHA_PAUSE_MSG)
                                abortCalls(id)
                                throw CancellationException("CAPTCHA required")
                            } catch (_: RangeRestartRequiredException) {
                                rangeRestartFlag.set(true)
                                abortCalls(id)
                                throw CancellationException("Range restart")
                            } catch (e: Exception) {
                                val code = DownloadRetrySupport.extractHttpCodeFromMessage(e.message)
                                if (allowFreshUrlFallback && code != null && DownloadRetrySupport.isExpiredLinkHttpCode(code)) {
                                    refreshUrlFlag.set(true)
                                    abortCalls(id)
                                    throw CancellationException("Refresh URL")
                                }
                                failedFlag.set(true)
                                lastError.compareAndSet(null, e.localizedMessage ?: "Connection error")
                            }
                        }
                    }
                    jobs.awaitAll()
                }
            } else {
                val cookies = SessionAndCaptchaGuard.cookiesFor(effectiveUrl, referer)
                val ifRange = DownloadRetrySupport.ifRangeValue(savedMeta?.etag, savedMeta?.lastModified)
                downloadSingleStream(
                    id = id,
                    gen = gen,
                    url = effectiveUrl,
                    ua = ua,
                    referer = referer,
                    cookies = cookies,
                    ifRange = ifRange,
                    file = partFile,
                    supportsRange = supportsRange,
                    knownTotalBytes = totalBytes,
                    limitBytesPerSec = bytesPerSecLimit,
                    liveBytes = liveBytes
                ) { discoveredTotal, etag, lastMod, finalUrl ->
                    if (discoveredTotal > 0L) totalBytes = discoveredTotal
                    saveResumeMeta(id, finalUrl, etag, lastMod, totalBytes)
                }
            }
        } catch (_: AlreadyCompleteException) {
            alreadyCompleteFlag.set(true)
        } catch (_: RangeRestartRequiredException) {
            rangeRestartFlag.set(true)
        } catch (_: CancellationException) {
            tickerJob.cancel()
            if (lastError.get() == CAPTCHA_PAUSE_MSG) {
                val elapsed = baseElapsed + ((System.currentTimeMillis() - startWallMs) / 1000L)
                repository.updateProgress(
                    id = id,
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = liveBytes.get(),
                    totalBytes = totalBytes,
                    speedBytesPerSec = 0L,
                    elapsedSeconds = elapsed,
                    isPreallocating = false,
                    supportsRange = supportsRange,
                    errorMessage = CAPTCHA_PAUSE_MSG
                )
                DownloadForegroundService.reportFinished(context, "adm_$id")
                return AttemptResult.STOPPED
            }
            if (rangeRestartFlag.get()) {
                runCatching { partFile.delete() }
                runCatching { partsMetaFile.delete() }
                return AttemptResult.RESTART_FROM_ZERO
            }
            if (refreshUrlFlag.get()) {
                return AttemptResult.REFRESH_URL_AND_RETRY
            }
            return AttemptResult.STOPPED
        } catch (_: CaptchaRequiredException) {
            val elapsed = baseElapsed + ((System.currentTimeMillis() - startWallMs) / 1000L)
            repository.updateProgress(
                id = id,
                status = DownloadStatus.PAUSED,
                downloadedBytes = liveBytes.get(),
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                elapsedSeconds = elapsed,
                isPreallocating = false,
                supportsRange = supportsRange,
                errorMessage = CAPTCHA_PAUSE_MSG
            )
            DownloadForegroundService.reportFinished(context, "adm_$id")
            return AttemptResult.STOPPED
        } catch (e: Exception) {
            val code = DownloadRetrySupport.extractHttpCodeFromMessage(e.message)
            if (allowFreshUrlFallback && code != null && DownloadRetrySupport.isExpiredLinkHttpCode(code)) {
                return AttemptResult.REFRESH_URL_AND_RETRY
            }
            failedFlag.set(true)
            lastError.set(e.localizedMessage ?: "Download error")
        } finally {
            tickerJob.cancel()
        }

        if (!isRunActive(id, gen)) return AttemptResult.STOPPED

        if (rangeRestartFlag.get()) {
            runCatching { partFile.delete() }
            runCatching { partsMetaFile.delete() }
            return AttemptResult.RESTART_FROM_ZERO
        }
        if (refreshUrlFlag.get()) {
            return AttemptResult.REFRESH_URL_AND_RETRY
        }

        if (!alreadyCompleteFlag.get() && failedFlag.get()) {
            val errMsg = lastError.get() ?: "Network error"
            val isCaptchaPause = errMsg == CAPTCHA_PAUSE_MSG
            val offline = !DownloadRetrySupport.isNetworkAvailable(context)
            val elapsed = baseElapsed + ((System.currentTimeMillis() - startWallMs) / 1000L)
            repository.updateProgress(
                id = id,
                status = if (isCaptchaPause) DownloadStatus.PAUSED else DownloadStatus.FAILED,
                downloadedBytes = liveBytes.get(),
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                elapsedSeconds = elapsed,
                isPreallocating = false,
                supportsRange = supportsRange,
                errorMessage = if (offline && !isCaptchaPause) DownloadRetrySupport.formatWaitingForNetworkMsg() else errMsg
            )
            cancelNotification(id)
            return when {
                isCaptchaPause -> AttemptResult.STOPPED
                offline -> AttemptResult.WAITING_NETWORK
                else -> AttemptResult.RETRYABLE_ERROR
            }
        }

        // Export temp file into real public Downloads/idowanloder/ADM/<Category> (or custom SAF folder)
        val finalSize = partFile.length().coerceAtLeast(totalBytes)
        val cat = runCatching { AdmCategory.valueOf(initialEntity.category) }.getOrDefault(AdmCategory.OTHERS)
        val exportResult = exportToDestination(
            srcFile = partFile,
            fileName = initialEntity.fileName,
            category = cat,
            settings = settings,
            customFolderOverride = initialEntity.customFolderUri
        )

        if (exportResult == null) {
            repository.updateStatus(id, DownloadStatus.FAILED, error = "Storage write failed")
            cancelNotification(id)
            return AttemptResult.STOPPED
        }

        val (savedUri, savedPath, pathLabel) = exportResult
        val totalElapsed = (baseElapsed + ((System.currentTimeMillis() - startWallMs) / 1000L)).coerceAtLeast(1L)
        val avgSpeed = if (totalElapsed > 0L) finalSize / totalElapsed else finalSize

        val resolvedCategory = if (cat == AdmCategory.OTHERS || cat == AdmCategory.ALL) {
            AdmCategory.detect(initialEntity.fileName, AdmFormatters.mimeForFileName(initialEntity.fileName))
        } else {
            cat
        }
        if (resolvedCategory == AdmCategory.VIDEO) {
            val thumbSource = partFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
                ?: savedPath
                ?: savedUri.toString()
            VideoThumbnailGenerator.generateFromUriOrPath(
                context = context,
                uriString = thumbSource,
                outputFile = VideoThumbnailGenerator.admThumbFile(context, id)
            )
        }

        cleanupTempFiles(id)
        repository.markCompleted(
            id = id,
            totalBytes = finalSize,
            avgSpeedBytesPerSec = avgSpeed,
            elapsedSeconds = totalElapsed,
            localUri = savedUri.toString(),
            localFilePath = savedPath,
            savePathLabel = pathLabel
        )
        cancelNotification(id)
        if (settings.enableNotifications) {
            showCompletionNotification(id.toInt(), initialEntity.fileName)
        }
        if (settings.enableSound) playCompletionSound()
        if (settings.enableVibration) triggerCompletionVibration()

        val postAction = runCatching { AdmPostAction.valueOf(initialEntity.postAction) }
            .getOrDefault(AdmPostAction.NOTIFY_ONLY)
        if (postAction == AdmPostAction.OPEN_FILE) {
            openUri(savedUri, initialEntity.fileName)
        }

        return AttemptResult.COMPLETED
    }

    private suspend fun preallocateWithProgress(
        id: Long,
        gen: Long,
        file: File,
        totalBytes: Long,
        elapsed: Long
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val chunk = ByteArray(2 * 1024 * 1024)
            var written = 0L
            var lastUiMs = 0L
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(0L)
                // Cap fast-fill visual pass at 128MB chunks; setLength allocates full size smoothly
                val visualTarget = totalBytes.coerceAtMost(256L * 1024L * 1024L)
                while (written < visualTarget && isRunActive(id, gen)) {
                    val toWrite = minOf(chunk.size.toLong(), visualTarget - written).toInt()
                    raf.write(chunk, 0, toWrite)
                    written += toWrite
                    val now = System.currentTimeMillis()
                    if (now - lastUiMs > 220L) {
                        lastUiMs = now
                        val scaled = if (visualTarget > 0L) (written.toDouble() / visualTarget.toDouble() * totalBytes).toLong() else written
                        repository.updateProgress(
                            id = id,
                            status = DownloadStatus.DOWNLOADING,
                            downloadedBytes = 0L,
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            elapsedSeconds = elapsed,
                            isPreallocating = true,
                            preallocateBytes = scaled.coerceAtMost(totalBytes),
                            supportsRange = true
                        )
                    }
                }
                if (isRunActive(id, gen)) {
                    raf.setLength(totalBytes)
                }
            }
            isRunActive(id, gen)
        }.getOrDefault(false)
    }

    private suspend fun downloadPartRange(
        id: Long,
        gen: Long,
        url: String,
        ua: String,
        referer: String,
        cookies: String?,
        ifRange: String?,
        file: File,
        part: PartRange,
        totalBytes: Long,
        limitBytesPerSec: Long,
        liveBytes: AtomicLong,
        onPartUpdated: suspend (PartRange) -> Unit
    ) {
        var currentDone = part.done
        val rangeStart = part.start + currentDone
        if (rangeStart > part.end) return

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=$rangeStart-${part.end}")
            .apply {
                if (referer.isNotBlank()) header("Referer", referer)
                if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                if (currentDone > 0L && !ifRange.isNullOrBlank()) header("If-Range", ifRange)
            }
            .build()

        val call = client.newCall(req)
        registerCall(id, call)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    if (resp.code == 416) {
                        val srvTotal = DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                        if (srvTotal != null && srvTotal == totalBytes && currentDone >= part.length) {
                            return
                        }
                        throw RangeRestartRequiredException("HTTP 416 range mismatch")
                    }
                    val respCt = resp.header("Content-Type")
                    val hdrs = mapOf(
                        "cf-mitigated" to resp.header("cf-mitigated").orEmpty(),
                        "server" to resp.header("server").orEmpty()
                    )
                    val bodyPreview = if (resp.code == 403 || resp.code == 429 || resp.code == 503) {
                        runCatching { resp.peekBody(8192L).string() }.getOrNull()
                    } else null
                    if (SessionAndCaptchaGuard.isHttpCaptchaChallenge(resp.code, respCt, bodyPreview, hdrs)) {
                        SessionAndCaptchaGuard.setHostCaptchaPaused(referer.ifBlank { url }, true)
                        throw CaptchaRequiredException()
                    }
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                // Server responded 200 OK instead of 206 (If-Range mismatch or Range dropped after days)
                if (resp.code == 200) {
                    throw RangeRestartRequiredException("Server returned 200 instead of 206")
                }
                val body = resp.body ?: throw IllegalStateException("Empty body")
                val buf = ByteArray(128 * 1024)
                var windowStartNs = System.nanoTime()
                var windowBytes = 0L
                var lastFlushBytes = currentDone

                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(rangeStart)
                    body.byteStream().use { input ->
                        while (isRunActive(id, gen)) {
                            val remaining = (part.length - currentDone).coerceAtMost(buf.size.toLong()).toInt()
                            if (remaining <= 0) break
                            val read = input.read(buf, 0, remaining)
                            if (read <= 0) break
                            raf.write(buf, 0, read)
                            currentDone += read
                            liveBytes.addAndGet(read.toLong())

                            if (limitBytesPerSec > 0L) {
                                windowBytes += read
                                val expectedMs = (windowBytes * 1000L) / limitBytesPerSec
                                val elapsedMs = (System.nanoTime() - windowStartNs) / 1_000_000L
                                if (expectedMs > elapsedMs) {
                                    delay((expectedMs - elapsedMs).coerceAtMost(250L))
                                }
                                if (elapsedMs >= 1000L) {
                                    windowStartNs = System.nanoTime()
                                    windowBytes = 0L
                                }
                            }

                            if (currentDone - lastFlushBytes >= 512 * 1024L) {
                                lastFlushBytes = currentDone
                                onPartUpdated(part.copy(done = currentDone))
                            }
                        }
                    }
                }
                onPartUpdated(part.copy(done = currentDone))
            }
        } finally {
            unregisterCall(id, call)
        }
    }

    private suspend fun downloadSingleStream(
        id: Long,
        gen: Long,
        url: String,
        ua: String,
        referer: String,
        cookies: String?,
        ifRange: String?,
        file: File,
        supportsRange: Boolean,
        knownTotalBytes: Long,
        limitBytesPerSec: Long,
        liveBytes: AtomicLong,
        onMetaDiscovered: (Long, String?, String?, String) -> Unit
    ) {
        val existing = if (supportsRange && file.exists()) file.length() else 0L
        if (!supportsRange && file.exists()) file.delete()
        liveBytes.set(existing)

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept-Encoding", "identity")
            .apply {
                if (referer.isNotBlank()) header("Referer", referer)
                if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                if (existing > 0L) {
                    header("Range", "bytes=$existing-")
                    if (!ifRange.isNullOrBlank()) header("If-Range", ifRange)
                }
            }
            .build()

        val call = client.newCall(req)
        registerCall(id, call)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    if (resp.code == 416 && existing > 0L) {
                        val srvTotal = DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                            ?: knownTotalBytes.takeIf { it > 0L }
                        if (srvTotal != null && existing >= srvTotal) {
                            throw AlreadyCompleteException(maxOf(existing, srvTotal))
                        }
                        throw RangeRestartRequiredException("HTTP 416 single stream mismatch")
                    }
                    val respCt = resp.header("Content-Type")
                    val hdrs = mapOf(
                        "cf-mitigated" to resp.header("cf-mitigated").orEmpty(),
                        "server" to resp.header("server").orEmpty()
                    )
                    val bodyPreview = if (resp.code == 403 || resp.code == 429 || resp.code == 503) {
                        runCatching { resp.peekBody(8192L).string() }.getOrNull()
                    } else null
                    if (SessionAndCaptchaGuard.isHttpCaptchaChallenge(resp.code, respCt, bodyPreview, hdrs)) {
                        SessionAndCaptchaGuard.setHostCaptchaPaused(referer.ifBlank { url }, true)
                        throw CaptchaRequiredException()
                    }
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val append = existing > 0L && resp.code == 206
                if (!append) liveBytes.set(0L)

                val body = resp.body ?: throw IllegalStateException("Empty body")
                val len = body.contentLength()
                val discoveredTotal = when {
                    append -> DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                        ?: (if (len > 0L) existing + len else 0L)
                    len > 0L -> len
                    else -> 0L
                }
                onMetaDiscovered(
                    discoveredTotal,
                    resp.header("ETag"),
                    resp.header("Last-Modified"),
                    resp.request.url.toString()
                )

                val buf = ByteArray(128 * 1024)
                var windowStartNs = System.nanoTime()
                var windowBytes = 0L

                FileOutputStream(file, append).use { out ->
                    body.byteStream().use { input ->
                        while (isRunActive(id, gen)) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            liveBytes.addAndGet(read.toLong())

                            if (limitBytesPerSec > 0L) {
                                windowBytes += read
                                val expectedMs = (windowBytes * 1000L) / limitBytesPerSec
                                val elapsedMs = (System.nanoTime() - windowStartNs) / 1_000_000L
                                if (expectedMs > elapsedMs) {
                                    delay((expectedMs - elapsedMs).coerceAtMost(250L))
                                }
                                if (elapsedMs >= 1000L) {
                                    windowStartNs = System.nanoTime()
                                    windowBytes = 0L
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            unregisterCall(id, call)
        }
    }

    private fun createPartRanges(totalBytes: Long, threadCount: Int): List<PartRange> {
        val count = threadCount.coerceIn(1, 9)
        val partSize = totalBytes / count
        return (0 until count).map { i ->
            val start = i * partSize
            val end = if (i == count - 1) totalBytes - 1L else (start + partSize - 1L)
            PartRange(index = i, start = start, end = end, done = 0L)
        }
    }

    private fun saveParts(file: File, parts: List<PartRange>) {
        val arr = JSONArray()
        parts.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("i", p.index)
                    put("s", p.start)
                    put("e", p.end)
                    put("d", p.done)
                }
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    private fun loadParts(file: File): List<PartRange> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PartRange(
                    index = obj.getInt("i"),
                    start = obj.getLong("s"),
                    end = obj.getLong("e"),
                    done = obj.getLong("d")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun exportToDestination(
        srcFile: File,
        fileName: String,
        category: AdmCategory,
        settings: AdmSettings,
        customFolderOverride: String?
    ): Triple<Uri, String?, String>? {
        val safeName = AdmFormatters.sanitizeFileName(fileName)
        val mime = AdmFormatters.mimeForFileName(safeName)
        val resolvedCategory = if (category == AdmCategory.OTHERS || category == AdmCategory.ALL) {
            AdmCategory.detect(safeName, mime)
        } else {
            category
        }
        val treeUriStr = customFolderOverride ?: settings.customFolderUri
        val subPath = AdmCategory.relativeFolder(
            baseSubfolder = settings.baseSubfolder.ifBlank { "idowanloder/ADM" },
            category = resolvedCategory,
            autoCategorize = settings.autoCategorize
        )

        if (!treeUriStr.isNullOrBlank()) {
            val copied = runCatching {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(treeUriStr)) ?: return@runCatching null
                val targetDir = if (settings.autoCategorize && resolvedCategory != AdmCategory.ALL) {
                    tree.findFile(resolvedCategory.folderName) ?: tree.createDirectory(resolvedCategory.folderName) ?: tree
                } else tree
                val doc = targetDir.createFile(mime, safeName) ?: return@runCatching null
                context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                    FileInputStream(srcFile).use { input -> input.copyTo(out, 256 * 1024) }
                } ?: return@runCatching null
                Triple(doc.uri, null, "${settings.customFolderName ?: "Custom"}/${targetDir.name ?: ""}")
            }.getOrNull()
            if (copied != null) return copied
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subPath")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(srcFile).use { input -> input.copyTo(out, 256 * 1024) }
                    } != null
                }.getOrDefault(false)
                if (!ok) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    return@runCatching null
                }
                val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                context.contentResolver.update(uri, doneValues, null, null)
                Triple(uri, null, "Downloads/$subPath")
            }.getOrNull()
        }

        return runCatching {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                subPath
            ).apply { mkdirs() }
            val dst = File(dir, safeName)
            FileInputStream(srcFile).use { input ->
                FileOutputStream(dst).use { out -> input.copyTo(out, 256 * 1024) }
            }
            Triple(Uri.fromFile(dst), dst.absolutePath, "Downloads/$subPath")
        }.getOrNull()
    }

    fun openDownload(entity: AdmDownloadEntity): Boolean {
        val raw = entity.localUri ?: return false
        return openUri(Uri.parse(raw), entity.fileName)
    }

    private fun openUri(uri: Uri, fileName: String): Boolean {
        return runCatching {
            val mime = AdmFormatters.mimeForFileName(fileName)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun ensureNotificationChannel() {
        DownloadForegroundService.ensureChannel(context)
    }

    private fun canNotify(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun showProgressNotification(
        notifId: Int,
        fileName: String,
        downloaded: Long,
        total: Long,
        speed: Long
    ) {
        if (!canNotify()) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
        val text = if (total > 0L) {
            "$pct% • ${AdmFormatters.formatCompactBytes(downloaded)} / ${AdmFormatters.formatCompactBytes(total)} • ${AdmFormatters.formatSpeed(speed)}"
        } else {
            "${AdmFormatters.formatCompactBytes(downloaded)} • ${AdmFormatters.formatSpeed(speed)}"
        }
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(fileName)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, pct, total <= 0L)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        mgr.notify(20000 + notifId, notif)
    }

    private fun showCompletionNotification(notifId: Int, fileName: String) {
        if (!canNotify()) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(fileName)
            .setContentText("دانلود تکمیل شد")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        mgr.notify(20000 + notifId, notif)
    }

    private fun cancelNotification(id: Long) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        mgr.cancel(20000 + id.toInt())
    }

    private fun playCompletionSound() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context, uri)?.play()
        }
    }

    private fun triggerCompletionVibration() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(180L)
                }
            }
        }
    }

    companion object {
        private const val CAPTCHA_PAUSE_MSG =
            "صفحه کپچا شناسایی شد — دانلود خودکار متوقف شد؛ پس از حل دستی ادامه دهید"
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    }
}

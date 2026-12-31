package com.example.data.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.example.R
import com.example.data.extractor.SessionAndCaptchaGuard
import com.example.data.extractor.VideoAnalyzer
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadRepository
import com.example.data.model.AdmCategory
import com.example.data.model.DetectedVideo
import com.example.data.model.DownloadStatus
import com.example.data.model.FormatUtils
import com.example.data.model.GlassSettings
import com.example.data.model.SaveLocationMode
import com.example.data.model.VideoQualityOption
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Always-on ultra-fast download engine with TRUE Pause & Resume and instant cancellation:
 * - Parallel HTTP Range downloads (up to 16 connections) persist per-chunk files + metadata so pausing
 *   and resuming continues each chunk from its exact saved byte offset.
 * - Single-stream direct downloads persist `.part` files and resume via `Range: bytes=<offset>-`.
 * - HLS (.m3u8) downloads use a sliding-window concurrent pool (24 workers) with atomic per-segment
 *   `.bin` files and live byte counting so speed shows immediately and pause/resume skips completed segments.
 * - Per-download generation tokens + tracked OkHttp Calls guarantee Pause/Cancel abort active sockets
 *   immediately and stale progress tickers can NEVER flip a paused download back to Downloading.
 */
class VideoDownloadEngine(
    private val context: Context,
    private val repository: DownloadRepository,
    private val analyzer: VideoAnalyzer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val activeTickerJobs = ConcurrentHashMap<Long, Job>()
    private val activeCalls = ConcurrentHashMap<Long, MutableSet<okhttp3.Call>>()
    private val runGenerations = ConcurrentHashMap<Long, AtomicLong>()
    private val pauseRequested = ConcurrentHashMap.newKeySet<Long>()
    private val cancelRequested = ConcurrentHashMap.newKeySet<Long>()
    private val liveByteTracker = ConcurrentHashMap<Long, Long>()
    private val liveTotalTracker = ConcurrentHashMap<Long, Long>()
    private val waitingForNetworkIds = ConcurrentHashMap<Long, GlassSettings>()
    private val durableTmpRoot: File by lazy {
        File(context.filesDir, "video_dl_tmp").apply { mkdirs() }
    }
    private val networkMonitor = DownloadRetrySupport.NetworkRecoveryMonitor(context)

    private val channelId = DownloadForegroundService.CHANNEL_ID

    private val downloadHttpClient: okhttp3.OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 128
            maxRequestsPerHost = 12
        }
        okhttp3.OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(okhttp3.ConnectionPool(24, 5, java.util.concurrent.TimeUnit.MINUTES))
            // Use persistent HTTP/1.1 keep-alive sockets instead of multiplexing every worker onto
            // one HTTP/2 TCP connection — eliminates head-of-line blocking on VPN/mobile links and
            // matches real multi-connection throughput against Fastly/twimg.com CDNs.
            .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private companion object {
        const val IO_BUFFER_SIZE = 256 * 1024
        const val SEGMENT_IO_BUFFER_SIZE = 32 * 1024
        const val DIRECT_MAX_CONNECTIONS = 10
        const val MIN_PARALLEL_BYTES = 1_000_000L
        const val HLS_CONCURRENCY = 6
        const val HLS_TWIMG_CONCURRENCY = 4
        const val PROGRESS_INTERVAL_MS = 500L
        const val SPEED_WINDOW_MS = 2500L
        const val META_FILE_NAME = "meta.properties"
        const val CAPTCHA_PAUSE_MSG =
            "صفحه کپچا شناسایی شد — دانلود خودکار متوقف شد؛ پس از حل دستی ادامه دهید"
    }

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
        for ((id, settings) in snapshot) {
            if (pauseRequested.contains(id) || cancelRequested.contains(id)) {
                waitingForNetworkIds.remove(id)
                continue
            }
            if (settings.wifiOnly && !isWifiConnected()) continue
            if (activeJobs[id]?.isActive == true) continue
            waitingForNetworkIds.remove(id)
            scope.launch {
                val entity = repository.getById(id) ?: return@launch
                if (entity.status == DownloadStatus.COMPLETED.name ||
                    entity.status == DownloadStatus.CANCELLED.name ||
                    entity.status == DownloadStatus.PAUSED.name
                ) {
                    return@launch
                }
                if (entity.errorMessage?.contains("کپچا") == true) return@launch
                startOrResumeJob(id, settings)
            }
        }
    }

    private fun resumeMetaFile(entityId: Long): File =
        File(durableTmpRoot, "resume_$entityId.properties")

    private fun directPartFile(entityId: Long): File {
        val durable = File(durableTmpRoot, "direct_tmp_$entityId.part")
        if (durable.exists()) return durable
        val legacy = File(context.cacheDir, "direct_tmp_$entityId.part")
        if (legacy.exists() && legacy.length() > 0L) return legacy
        return durable
    }

    private fun directChunksDir(entityId: Long): File {
        val durable = File(durableTmpRoot, "direct_chunks_$entityId")
        if (durable.exists()) return durable
        val legacy = File(context.cacheDir, "direct_chunks_$entityId")
        if (legacy.exists() && File(legacy, META_FILE_NAME).exists()) return legacy
        return durable
    }

    private fun hlsTmpDir(entityId: Long): File {
        val durable = File(durableTmpRoot, "hls_tmp_$entityId")
        if (durable.exists()) return durable
        val legacy = File(context.cacheDir, "hls_tmp_$entityId")
        if (legacy.exists() && (legacy.listFiles()?.isNotEmpty() == true)) return legacy
        return durable
    }

    private fun readSavedEffectiveUrl(entity: DownloadEntity): String {
        val meta = DownloadRetrySupport.ResumeMeta.read(resumeMetaFile(entity.id))
        return meta?.effectiveUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: entity.sourceUrl
    }

    private fun saveResumeMeta(
        entityId: Long,
        effectiveUrl: String,
        etag: String? = null,
        lastModified: String? = null,
        totalBytes: Long = 0L
    ) {
        val prev = DownloadRetrySupport.ResumeMeta.read(resumeMetaFile(entityId))
        DownloadRetrySupport.ResumeMeta.write(
            resumeMetaFile(entityId),
            DownloadRetrySupport.ResumeMeta(
                effectiveUrl = effectiveUrl.ifBlank { prev?.effectiveUrl.orEmpty() },
                etag = DownloadRetrySupport.strongEtag(etag) ?: prev?.etag.orEmpty(),
                lastModified = lastModified?.trim()?.takeIf { it.isNotBlank() } ?: prev?.lastModified.orEmpty(),
                totalBytes = totalBytes.takeIf { it > 0L } ?: prev?.totalBytes ?: 0L,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun isCaptchaPauseError(err: Throwable?): Boolean =
        err is CancellationException && err.message?.contains("CAPTCHA", ignoreCase = true) == true

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun enqueueDownload(
        video: DetectedVideo,
        quality: VideoQualityOption,
        settings: GlassSettings
    ): Long? {
        if (settings.wifiOnly && !isWifiConnected()) return null

        val targetExt = if (quality.isHlsPlaylist) "mp4" else quality.format.ifBlank { "mp4" }
        val fileName = FormatUtils.sanitizeFileName(video.title, quality.label, targetExt)
        val savePathLabel = FormatUtils.displayFolderPath(settings, fileName = fileName)

        scope.launch {
            val entityId = repository.insert(
                DownloadEntity(
                    title = video.title,
                    sourceUrl = quality.url,
                    pageUrl = video.pageUrl,
                    qualityLabel = FormatUtils.displayQualityLabel(quality),
                    format = targetExt,
                    fileName = fileName,
                    savePathLabel = savePathLabel,
                    isHls = quality.isHlsPlaylist,
                    hlsSegmentIndex = 0,
                    audioUrl = quality.audioUrl,
                    totalBytes = quality.sizeBytes ?: 0L,
                    downloadedBytes = 0L,
                    status = DownloadStatus.PENDING.name,
                    posterUrl = video.posterUrl
                )
            )
            startOrResumeJob(entityId, settings)
        }
        return 1L
    }

    private fun nextGeneration(id: Long): Long =
        runGenerations.computeIfAbsent(id) { AtomicLong(0L) }.incrementAndGet()

    private fun currentGeneration(id: Long): Long =
        runGenerations[id]?.get() ?: 0L

    private fun isRunActive(id: Long, runGen: Long): Boolean =
        currentGeneration(id) == runGen &&
            !pauseRequested.contains(id) &&
            !cancelRequested.contains(id)

    private fun registerCall(id: Long, call: okhttp3.Call) {
        val set = activeCalls.computeIfAbsent(id) { ConcurrentHashMap.newKeySet() }
        set.add(call)
    }

    private fun unregisterCall(id: Long, call: okhttp3.Call) {
        activeCalls[id]?.remove(call)
    }

    private fun abortActiveCalls(id: Long) {
        val set = activeCalls.remove(id) ?: return
        set.forEach { call ->
            runCatching { call.cancel() }
        }
    }

    private fun stopTicker(id: Long) {
        activeTickerJobs.remove(id)?.cancel()
    }

    private fun isPublicStatelessCdn(url: String): Boolean {
        val host = FormatUtils.extractHost(url).lowercase(java.util.Locale.US)
        return host == "video.twimg.com" ||
            host == "pbs.twimg.com" ||
            host.endsWith(".twimg.com")
    }

    private inline fun <T> useTrackedGet(
        entityId: Long,
        runGen: Long,
        url: String,
        referer: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        block: (okhttp3.Response) -> T
    ): T {
        if (!isRunActive(entityId, runGen)) {
            throw CancellationException("Paused or cancelled")
        }
        val headers = LinkedHashMap<String, String>(extraHeaders.size + 2).apply {
            put("Accept-Encoding", "identity")
            put("Connection", "keep-alive")
            putAll(extraHeaders)
        }
        val statelessCdn = isPublicStatelessCdn(url)
        val req1 = okhttp3.Request.Builder().url(url).apply {
            if (statelessCdn) {
                header("User-Agent", SessionAndCaptchaGuard.userAgentFor(url, referer, analyzer.defaultUserAgent))
                header("Accept", "*/*")
                header("Accept-Language", "en-US,en;q=0.9")
            } else {
                analyzer.applySmartHeaders(this, url, referer, includeRefererAndOrigin = true)
            }
            headers.forEach { (k, v) -> header(k, v) }
        }.build()

        val call1 = downloadHttpClient.newCall(req1)
        registerCall(entityId, call1)
        if (!isRunActive(entityId, runGen)) {
            runCatching { call1.cancel() }
            unregisterCall(entityId, call1)
            throw CancellationException("Paused or cancelled")
        }

        val resp1 = try {
            call1.execute()
        } catch (t: Throwable) {
            unregisterCall(entityId, call1)
            if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")
            throw t
        }

        if (resp1.isSuccessful || resp1.code == 206 || (resp1.code != 401 && resp1.code != 403)) {
            return try {
                resp1.use(block)
            } catch (t: Throwable) {
                if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")
                throw t
            } finally {
                unregisterCall(entityId, call1)
            }
        }

        try {
            resp1.close()
        } finally {
            unregisterCall(entityId, call1)
        }

        if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")

        // Fallback toggle: if stateless CDN rejected without referer, retry WITH smart referer/cookies;
        // if smart headers were rejected, retry WITHOUT referer/origin.
        val req2 = okhttp3.Request.Builder().url(url).apply {
            analyzer.applySmartHeaders(
                this,
                url,
                referer,
                includeRefererAndOrigin = statelessCdn
            )
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        val call2 = downloadHttpClient.newCall(req2)
        registerCall(entityId, call2)
        if (!isRunActive(entityId, runGen)) {
            runCatching { call2.cancel() }
            unregisterCall(entityId, call2)
            throw CancellationException("Paused or cancelled")
        }
        return try {
            call2.execute().use(block)
        } catch (t: Throwable) {
            if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")
            throw t
        } finally {
            unregisterCall(entityId, call2)
        }
    }

    fun pauseDownload(entity: DownloadEntity) {
        val id = entity.id
        pauseRequested.add(id)
        waitingForNetworkIds.remove(id)
        val pauseGen = nextGeneration(id)
        stopTicker(id)
        activeJobs.remove(id)?.cancel()
        abortActiveCalls(id)
        DownloadForegroundService.reportFinished(context, "video_$id")
        val savedBytes = maxOf(entity.downloadedBytes, liveByteTracker[id] ?: 0L)
        val savedTotal = maxOf(entity.totalBytes, liveTotalTracker[id] ?: 0L, savedBytes)
        scope.launch {
            if (currentGeneration(id) == pauseGen) {
                repository.updateProgress(
                    id = id,
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = savedBytes,
                    totalBytes = savedTotal,
                    speedBytesPerSec = 0L,
                    hlsSegmentIndex = entity.hlsSegmentIndex
                )
            }
        }
    }

    fun resumeDownload(entity: DownloadEntity, settings: GlassSettings): Boolean {
        if (settings.wifiOnly && !isWifiConnected()) return false
        pauseRequested.remove(entity.id)
        cancelRequested.remove(entity.id)
        waitingForNetworkIds.remove(entity.id)
        startOrResumeJob(entity.id, settings)
        return true
    }

    fun retryDownload(entity: DownloadEntity, settings: GlassSettings) {
        val id = entity.id
        pauseRequested.remove(id)
        cancelRequested.remove(id)
        waitingForNetworkIds.remove(id)
        val retryGen = nextGeneration(id)
        stopTicker(id)
        activeJobs.remove(id)?.cancel()
        abortActiveCalls(id)
        // Preserve any valid partial temp files (durable filesDir or legacy cacheDir) so Retry resumes!
        val hasPartial = hasResumableTempData(id)
        scope.launch {
            if (currentGeneration(id) != retryGen) return@launch
            repository.updateProgress(
                id = id,
                status = DownloadStatus.PENDING,
                downloadedBytes = if (hasPartial) maxOf(entity.downloadedBytes, liveByteTracker[id] ?: 0L) else 0L,
                totalBytes = entity.totalBytes,
                speedBytesPerSec = 0L,
                hlsSegmentIndex = if (hasPartial) entity.hlsSegmentIndex else 0,
                localUri = null,
                localFilePath = null,
                errorMessage = null
            )
            startOrResumeJob(id, settings)
        }
    }

    fun cancelDownload(entity: DownloadEntity) {
        val id = entity.id
        cancelRequested.add(id)
        pauseRequested.remove(id)
        waitingForNetworkIds.remove(id)
        val cancelGen = nextGeneration(id)
        stopTicker(id)
        activeJobs.remove(id)?.cancel()
        abortActiveCalls(id)
        DownloadForegroundService.reportFinished(context, "video_$id")
        cleanupTempFiles(id)
        deleteThumbnail(id)
        scope.launch {
            if (currentGeneration(id) == cancelGen) {
                repository.updateProgress(
                    id = id,
                    status = DownloadStatus.CANCELLED,
                    downloadedBytes = 0L,
                    totalBytes = entity.totalBytes,
                    speedBytesPerSec = 0L,
                    hlsSegmentIndex = 0,
                    errorMessage = null
                )
            }
        }
    }

    fun cleanupTempFiles(entityId: Long) {
        liveByteTracker.remove(entityId)
        liveTotalTracker.remove(entityId)
        waitingForNetworkIds.remove(entityId)
        runCatching { resumeMetaFile(entityId).delete() }
        runCatching { File(durableTmpRoot, "direct_tmp_$entityId.part").delete() }
        runCatching { File(durableTmpRoot, "direct_chunks_$entityId").deleteRecursively() }
        runCatching { File(durableTmpRoot, "hls_tmp_$entityId").deleteRecursively() }
        runCatching { File(context.cacheDir, "direct_tmp_$entityId.part").delete() }
        runCatching { File(context.cacheDir, "direct_chunks_$entityId").deleteRecursively() }
        runCatching { File(context.cacheDir, "hls_tmp_$entityId").deleteRecursively() }
    }

    fun deleteThumbnail(entityId: Long) {
        VideoThumbnailGenerator.deleteVideoThumb(context, entityId)
    }

    fun clearAllThumbnails() {
        VideoThumbnailGenerator.clearAllVideoThumbs(context)
    }

    private suspend fun saveInitialVideoCover(entityId: Long, sourceUriOrPath: String): String? {
        val outFile = VideoThumbnailGenerator.videoThumbFile(context, entityId)
        val thumbUri = VideoThumbnailGenerator.generateFromUriOrPath(context, sourceUriOrPath, outFile)
        if (!thumbUri.isNullOrBlank()) {
            runCatching { repository.updatePosterUrl(entityId, thumbUri) }
        }
        return thumbUri
    }

    private fun hasResumableTempData(entityId: Long): Boolean {
        val singlePart = directPartFile(entityId)
        if (singlePart.exists() && singlePart.length() > 0L) return true
        val chunksDir = directChunksDir(entityId)
        if (chunksDir.exists() && File(chunksDir, META_FILE_NAME).exists()) return true
        val hlsDir = hlsTmpDir(entityId)
        if (hlsDir.exists() && (hlsDir.listFiles()?.any { it.name.endsWith(".bin") && it.length() > 0L } == true)) {
            return true
        }
        return false
    }

    private suspend fun tryRefreshExpiredVideoUrl(
        entity: DownloadEntity,
        failedUrl: String
    ): Pair<String, Long?>? {
        val pageUrl = entity.pageUrl.trim()
        if (!pageUrl.startsWith("http://", true) && !pageUrl.startsWith("https://", true)) return null
        if (SessionAndCaptchaGuard.isCaptchaUrl(pageUrl) || SessionAndCaptchaGuard.isHostCaptchaPaused(pageUrl)) {
            return null
        }
        if (pageUrl == failedUrl && !entity.isHls) return null

        val analyzed = runCatching { analyzer.analyzeUrl(pageUrl) }.getOrNull()?.getOrNull() ?: return null
        val allQualities = analyzed.flatMap { it.qualities }.filter { it.url.startsWith("http", true) }
        if (allQualities.isEmpty()) return null

        val desiredHeight = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
            .find(entity.qualityLabel)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull() ?: 0

        val candidates = allQualities.filter { it.isHlsPlaylist == entity.isHls }.ifEmpty { allQualities }
        val chosen = candidates.minByOrNull { q ->
            val heightDiff = if (desiredHeight > 0 && q.height > 0) kotlin.math.abs(q.height - desiredHeight) else 500
            val fmtPenalty = if (q.format.equals(entity.format, ignoreCase = true)) 0 else 50
            val samePenalty = if (q.url == failedUrl) 5000 else 0
            heightDiff + fmtPenalty + samePenalty
        } ?: return null

        saveResumeMeta(entity.id, effectiveUrl = chosen.url, totalBytes = chosen.sizeBytes ?: 0L)
        return chosen.url to chosen.sizeBytes
    }

    private fun startOrResumeJob(entityId: Long, settings: GlassSettings) {
        stopTicker(entityId)
        activeJobs.remove(entityId)?.cancel()
        abortActiveCalls(entityId)
        val runGen = nextGeneration(entityId)
        val job = scope.launch {
            var entity = repository.getById(entityId) ?: return@launch
            if (!isRunActive(entityId, runGen)) return@launch
            liveByteTracker[entityId] = entity.downloadedBytes
            liveTotalTracker[entityId] = entity.totalBytes
            var retryAttempt = 0
            var linkRefreshAttempted = false
            var activeUrl = readSavedEffectiveUrl(entity)

            try {
                while (isRunActive(entityId, runGen)) {
                    DownloadForegroundService.reportActive(
                        context = context,
                        key = "video_$entityId",
                        title = entity.title.ifBlank { entity.fileName },
                        downloadedBytes = maxOf(entity.downloadedBytes, liveByteTracker[entityId] ?: 0L),
                        totalBytes = maxOf(entity.totalBytes, liveTotalTracker[entityId] ?: 0L),
                        speedBytesPerSec = 0L,
                        isVideo = true
                    )

                    try {
                        val effectiveEntity = if (activeUrl != entity.sourceUrl) {
                            entity.copy(sourceUrl = activeUrl)
                        } else entity

                        if (effectiveEntity.isHls) {
                            runHlsDownload(effectiveEntity, settings, runGen)
                        } else {
                            runDirectResumableDownload(effectiveEntity, settings, runGen)
                        }
                        // Download succeeded completely
                        waitingForNetworkIds.remove(entityId)
                        return@launch
                    } catch (ce: CancellationException) {
                        if (isCaptchaPauseError(ce) || !isRunActive(entityId, runGen)) {
                            throw ce
                        }
                        throw ce
                    } catch (e: Exception) {
                        stopTicker(entityId)
                        abortActiveCalls(entityId)
                        if (!isRunActive(entityId, runGen)) return@launch

                        val savedBytes = maxOf(entity.downloadedBytes, liveByteTracker[entityId] ?: 0L)
                        val savedTotal = maxOf(entity.totalBytes, liveTotalTracker[entityId] ?: 0L, savedBytes)
                        val httpCode = DownloadRetrySupport.extractHttpCodeFromMessage(e.message)

                        // Multi-day expired link recovery: try refreshing from source page once on 401/403/404/410
                        if (!linkRefreshAttempted && httpCode != null && DownloadRetrySupport.isExpiredLinkHttpCode(httpCode)) {
                            linkRefreshAttempted = true
                            repository.updateProgress(
                                id = entityId,
                                status = DownloadStatus.PENDING,
                                downloadedBytes = savedBytes,
                                totalBytes = savedTotal,
                                speedBytesPerSec = 0L,
                                hlsSegmentIndex = entity.hlsSegmentIndex,
                                errorMessage = DownloadRetrySupport.formatRefreshingLinkMsg()
                            )
                            val refreshed = tryRefreshExpiredVideoUrl(entity, activeUrl)
                            if (refreshed != null && isRunActive(entityId, runGen)) {
                                activeUrl = refreshed.first
                                val newTotal = refreshed.second
                                // If direct download changed size on server, reset partial chunks to avoid corruption
                                if (!entity.isHls && newTotal != null && newTotal > 0L &&
                                    savedTotal > 0L && newTotal != savedTotal
                                ) {
                                    runCatching { directPartFile(entityId).delete() }
                                    runCatching { directChunksDir(entityId).deleteRecursively() }
                                    liveByteTracker[entityId] = 0L
                                    liveTotalTracker[entityId] = newTotal
                                    entity = entity.copy(sourceUrl = activeUrl, totalBytes = newTotal, downloadedBytes = 0L)
                                } else {
                                    entity = entity.copy(sourceUrl = activeUrl, downloadedBytes = savedBytes)
                                }
                                continue
                            }
                            // If refresh didn't work and original sourceUrl differs from cached effectiveUrl, fall back to sourceUrl once
                            if (activeUrl != entity.sourceUrl) {
                                activeUrl = entity.sourceUrl
                                saveResumeMeta(entityId, effectiveUrl = activeUrl, totalBytes = savedTotal)
                                continue
                            }
                        }

                        // If offline, park immediately and auto-resume the instant connectivity returns
                        val offline = !DownloadRetrySupport.isNetworkAvailable(context)
                        val canRetry = DownloadRetrySupport.isRetryableError(e) || offline
                        if (!canRetry) {
                            waitingForNetworkIds.remove(entityId)
                            repository.updateProgress(
                                id = entityId,
                                status = DownloadStatus.FAILED,
                                downloadedBytes = savedBytes,
                                totalBytes = savedTotal,
                                speedBytesPerSec = 0L,
                                hlsSegmentIndex = entity.hlsSegmentIndex,
                                errorMessage = e.localizedMessage ?: "خطا در دریافت فایل"
                            )
                            return@launch
                        }

                        if (offline) {
                            waitingForNetworkIds[entityId] = settings
                            DownloadForegroundService.reportFinished(context, "video_$entityId")
                            repository.updateProgress(
                                id = entityId,
                                status = DownloadStatus.FAILED,
                                downloadedBytes = savedBytes,
                                totalBytes = savedTotal,
                                speedBytesPerSec = 0L,
                                hlsSegmentIndex = entity.hlsSegmentIndex,
                                errorMessage = DownloadRetrySupport.formatWaitingForNetworkMsg()
                            )
                            return@launch
                        }

                        if (retryAttempt < DownloadRetrySupport.MAX_AUTO_RETRIES) {
                            val waitMs = DownloadRetrySupport.delayForAttempt(retryAttempt)
                            retryAttempt++
                            val countdownMsg = DownloadRetrySupport.formatRetryCountdownMsg(
                                delayMs = waitMs,
                                attempt = retryAttempt,
                                maxRetries = DownloadRetrySupport.MAX_AUTO_RETRIES
                            )
                            repository.updateProgress(
                                id = entityId,
                                status = DownloadStatus.PENDING,
                                downloadedBytes = savedBytes,
                                totalBytes = savedTotal,
                                speedBytesPerSec = 0L,
                                hlsSegmentIndex = entity.hlsSegmentIndex,
                                errorMessage = countdownMsg
                            )
                            // Wake up early if internet recovers before timer expires
                            DownloadRetrySupport.awaitDelayOrNetwork(waitMs, networkMonitor.onNetworkRestored)
                            if (!isRunActive(entityId, runGen)) return@launch
                            if (settings.wifiOnly && !isWifiConnected()) {
                                waitingForNetworkIds[entityId] = settings
                                repository.updateProgress(
                                    id = entityId,
                                    status = DownloadStatus.FAILED,
                                    downloadedBytes = savedBytes,
                                    totalBytes = savedTotal,
                                    speedBytesPerSec = 0L,
                                    hlsSegmentIndex = entity.hlsSegmentIndex,
                                    errorMessage = "در انتظار اتصال Wi-Fi برای ادامه خودکار…"
                                )
                                return@launch
                            }
                            entity = entity.copy(downloadedBytes = savedBytes, totalBytes = savedTotal)
                            continue
                        } else {
                            // Exhausted timed retries: keep partial files & watch for next network recovery
                            waitingForNetworkIds[entityId] = settings
                            repository.updateProgress(
                                id = entityId,
                                status = DownloadStatus.FAILED,
                                downloadedBytes = savedBytes,
                                totalBytes = savedTotal,
                                speedBytesPerSec = 0L,
                                hlsSegmentIndex = entity.hlsSegmentIndex,
                                errorMessage = e.localizedMessage ?: "خطا در اتصال — در انتظار بازیابی اینترنت"
                            )
                            return@launch
                        }
                    }
                }
            } catch (ce: CancellationException) {
                stopTicker(entityId)
                abortActiveCalls(entityId)
                if (isCaptchaPauseError(ce)) {
                    // Already persisted PAUSED with CAPTCHA message
                    return@launch
                }
                if (currentGeneration(entityId) == runGen) {
                    val cancelled = cancelRequested.contains(entityId)
                    val savedBytes = if (cancelled) 0L else maxOf(entity.downloadedBytes, liveByteTracker[entityId] ?: 0L)
                    val savedTotal = maxOf(entity.totalBytes, liveTotalTracker[entityId] ?: 0L, savedBytes)
                    if (cancelled) cleanupTempFiles(entityId)
                    repository.updateProgress(
                        id = entityId,
                        status = if (cancelled) DownloadStatus.CANCELLED else DownloadStatus.PAUSED,
                        downloadedBytes = savedBytes,
                        totalBytes = savedTotal,
                        speedBytesPerSec = 0L,
                        hlsSegmentIndex = entity.hlsSegmentIndex
                    )
                }
            } finally {
                if (currentGeneration(entityId) == runGen) {
                    stopTicker(entityId)
                    activeJobs.remove(entityId)
                    DownloadForegroundService.reportFinished(context, "video_$entityId")
                }
            }
        }
        activeJobs[entityId] = job
    }

    private suspend fun runDirectResumableDownload(
        entity: DownloadEntity,
        settings: GlassSettings,
        runGen: Long
    ) {
        val chunksDir = directChunksDir(entity.id)
        val metaFile = File(chunksDir, META_FILE_NAME)
        val tempFile = directPartFile(entity.id)
        val savedResumeMeta = DownloadRetrySupport.ResumeMeta.read(resumeMetaFile(entity.id))

        // 1) Resume existing parallel multi-connection download if metadata exists
        if (chunksDir.exists() && metaFile.exists()) {
            val savedMeta = readChunkMeta(metaFile)
            if (savedMeta != null && savedMeta.first >= MIN_PARALLEL_BYTES) {
                // Validate server ETag/Last-Modified if available before trusting multi-day chunks
                val probeCheck = probeRangeSupportAndSize(entity.id, runGen, entity.sourceUrl, entity.pageUrl)
                val serverMismatch = probeCheck.totalBytes != null &&
                    probeCheck.totalBytes > 0L &&
                    probeCheck.totalBytes != savedMeta.first
                val validatorMismatch = !DownloadRetrySupport.canResumeWithValidators(
                    savedEtag = savedResumeMeta?.etag,
                    savedLastModified = savedResumeMeta?.lastModified,
                    serverEtag = probeCheck.etag,
                    serverLastModified = probeCheck.lastModified
                )
                if (probeCheck.httpCode != null && DownloadRetrySupport.isExpiredLinkHttpCode(probeCheck.httpCode)) {
                    error("HTTP ${probeCheck.httpCode}")
                }
                if (!serverMismatch && !validatorMismatch) {
                    saveResumeMeta(
                        entity.id,
                        effectiveUrl = probeCheck.finalUrl.ifBlank { entity.sourceUrl },
                        etag = probeCheck.etag,
                        lastModified = probeCheck.lastModified,
                        totalBytes = savedMeta.first
                    )
                    val resumed = runCatching {
                        runDirectParallelRangeDownload(
                            entity = entity,
                            totalBytes = savedMeta.first,
                            workers = savedMeta.second,
                            settings = settings,
                            isResuming = true,
                            runGen = runGen
                        )
                    }.getOrElse { err ->
                        if (err is CancellationException || !isRunActive(entity.id, runGen)) {
                            throw CancellationException("Paused or cancelled")
                        }
                        val code = DownloadRetrySupport.extractHttpCodeFromMessage(err.message)
                        if (code != null && DownloadRetrySupport.isExpiredLinkHttpCode(code)) {
                            throw err
                        }
                        false
                    }
                    if (resumed) return
                } else {
                    // Server file genuinely changed after days — discard stale chunks cleanly
                    runCatching { chunksDir.deleteRecursively() }
                    liveByteTracker[entity.id] = 0L
                }
            }
        }

        // 2) Always try aggressive multi-connection Range download for fresh downloads
        val existingSingleBytes = if (tempFile.exists() && tempFile.length() > 0L) tempFile.length() else 0L
        if (existingSingleBytes == 0L) {
            val probe = probeRangeSupportAndSize(entity.id, runGen, entity.sourceUrl, entity.pageUrl)
            if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")
            if (probe.httpCode != null && DownloadRetrySupport.isExpiredLinkHttpCode(probe.httpCode)) {
                error("HTTP ${probe.httpCode}")
            }
            val probeTotal = probe.totalBytes
            if (probeTotal != null && probeTotal > 0L) {
                saveResumeMeta(
                    entity.id,
                    effectiveUrl = probe.finalUrl.ifBlank { entity.sourceUrl },
                    etag = probe.etag,
                    lastModified = probe.lastModified,
                    totalBytes = probeTotal
                )
            }
            if (probe.supportsRange && probeTotal != null && probeTotal >= MIN_PARALLEL_BYTES) {
                val workers = selectWorkerCount(probeTotal)
                val parallelSucceeded = runCatching {
                    runDirectParallelRangeDownload(
                        entity = entity,
                        totalBytes = probeTotal,
                        workers = workers,
                        settings = settings,
                        isResuming = false,
                        runGen = runGen
                    )
                }.getOrElse { err ->
                    if (err is CancellationException || !isRunActive(entity.id, runGen)) {
                        throw CancellationException("Paused or cancelled")
                    }
                    false
                }
                if (parallelSucceeded) return
            }
        }

        // 3) Single-stream resumable download (strictly into durable `.part` file until 100% finished)
        val existingBytes = if (tempFile.exists() && tempFile.length() > 0L) tempFile.length() else 0L
        val extraHeaders = if (existingBytes > 0L) {
            buildMap {
                put("Range", "bytes=$existingBytes-")
                val ifRange = DownloadRetrySupport.ifRangeValue(
                    savedResumeMeta?.etag,
                    savedResumeMeta?.lastModified
                )
                if (ifRange != null) put("If-Range", ifRange)
            }
        } else emptyMap()

        var restartFromZeroAfter416 = false
        useTrackedGet(entity.id, runGen, entity.sourceUrl, entity.pageUrl, extraHeaders) { resp ->
            if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")
            if (!resp.isSuccessful && resp.code != 206) {
                if (resp.code == 416 && existingBytes > 0L) {
                    val rangeTotal = DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                        ?: entity.totalBytes.takeIf { it > 0L }
                    if (rangeTotal != null && existingBytes >= rangeTotal) {
                        commitDirectFileToTarget(entity, tempFile, maxOf(existingBytes, rangeTotal), settings)
                        return@useTrackedGet
                    }
                    // Stale/corrupted offset after days — restart cleanly from byte 0
                    runCatching { tempFile.delete() }
                    liveByteTracker[entity.id] = 0L
                    restartFromZeroAfter416 = true
                    return@useTrackedGet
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
                    SessionAndCaptchaGuard.setHostCaptchaPaused(entity.pageUrl.ifBlank { entity.sourceUrl }, true)
                    pauseRequested.add(entity.id)
                    waitingForNetworkIds.remove(entity.id)
                    repository.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.PAUSED,
                        downloadedBytes = maxOf(entity.downloadedBytes, existingBytes),
                        totalBytes = entity.totalBytes,
                        speedBytesPerSec = 0L,
                        hlsSegmentIndex = entity.hlsSegmentIndex,
                        errorMessage = CAPTCHA_PAUSE_MSG
                    )
                    throw CancellationException("CAPTCHA challenge — paused for manual solve")
                }
                error("HTTP ${resp.code}")
            }
            val body = resp.body ?: error("Empty response from server")
            val isPartialResume = resp.code == 206 && existingBytes > 0L

            val serverTotalBytes = if (isPartialResume) {
                DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                    ?: (existingBytes + body.contentLength().coerceAtLeast(0L)).takeIf { it > 0L }
            } else {
                body.contentLength().takeIf { it > 0L }
            }
            val effectiveTotal = serverTotalBytes ?: entity.totalBytes
            saveResumeMeta(
                entity.id,
                effectiveUrl = resp.request.url.toString(),
                etag = resp.header("ETag"),
                lastModified = resp.header("Last-Modified"),
                totalBytes = effectiveTotal
            )

            if (!isPartialResume && tempFile.exists()) {
                tempFile.delete()
            }
            tempFile.parentFile?.mkdirs()

            var downloaded = if (isPartialResume) existingBytes else 0L
            liveByteTracker[entity.id] = downloaded
            liveTotalTracker[entity.id] = maxOf(effectiveTotal, downloaded)

            var lastBytes = downloaded
            var lastTime = System.currentTimeMillis()
            var smoothedSpeed = 0L

            if (isRunActive(entity.id, runGen)) {
                repository.updateProgress(
                    id = entity.id,
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = downloaded,
                    totalBytes = maxOf(effectiveTotal, downloaded),
                    speedBytesPerSec = 0L,
                    localUri = null,
                    localFilePath = null,
                    errorMessage = null
                )
            }

            BufferedOutputStream(FileOutputStream(tempFile, isPartialResume), IO_BUFFER_SIZE).use { os ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                body.byteStream().use { input ->
                    while (true) {
                        if (!scope.isActive || !isRunActive(entity.id, runGen)) {
                            os.flush()
                            liveByteTracker[entity.id] = downloaded
                            liveTotalTracker[entity.id] = maxOf(effectiveTotal, downloaded)
                            throw CancellationException("Paused or cancelled")
                        }
                        val read = try {
                            input.read(buffer)
                        } catch (t: Throwable) {
                            os.flush()
                            liveByteTracker[entity.id] = downloaded
                            liveTotalTracker[entity.id] = maxOf(effectiveTotal, downloaded)
                            if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")
                            throw t
                        }
                        if (read == -1) break
                        os.write(buffer, 0, read)
                        downloaded += read
                        liveByteTracker[entity.id] = downloaded
                        val now = System.currentTimeMillis()
                        if (now - lastTime >= PROGRESS_INTERVAL_MS && isRunActive(entity.id, runGen)) {
                            val instantSpeed = ((downloaded - lastBytes).coerceAtLeast(0L) * 1000L) /
                                (now - lastTime).coerceAtLeast(1L)
                            smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed
                            else ((smoothedSpeed * 3L + instantSpeed * 7L) / 10L)
                            lastBytes = downloaded
                            lastTime = now
                            val currentTotal = if (serverTotalBytes != null && serverTotalBytes > 0L) {
                                maxOf(serverTotalBytes, downloaded)
                            } else {
                                maxOf(effectiveTotal, downloaded)
                            }
                            liveTotalTracker[entity.id] = currentTotal
                            if (isRunActive(entity.id, runGen)) {
                                repository.updateProgress(
                                    id = entity.id,
                                    status = DownloadStatus.DOWNLOADING,
                                    downloadedBytes = downloaded,
                                    totalBytes = currentTotal,
                                    speedBytesPerSec = smoothedSpeed,
                                    localUri = null,
                                    localFilePath = null
                                )
                                DownloadForegroundService.reportActive(
                                    context = context,
                                    key = "video_${entity.id}",
                                    title = entity.title.ifBlank { entity.fileName },
                                    downloadedBytes = downloaded,
                                    totalBytes = currentTotal,
                                    speedBytesPerSec = smoothedSpeed,
                                    isVideo = true
                                )
                            }
                        }
                    }
                }
                os.flush()
            }

            if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")

            val actualSize = tempFile.length()
            if (actualSize <= 0L) {
                error("فایل دریافت‌شده خالی است")
            }
            if (serverTotalBytes != null && serverTotalBytes > 0L && actualSize < serverTotalBytes) {
                liveByteTracker[entity.id] = actualSize
                liveTotalTracker[entity.id] = serverTotalBytes
                error("دانلود ناقص ماند؛ برای ادامه دکمه تلاش مجدد را بزنید")
            }

            commitDirectFileToTarget(entity, tempFile, maxOf(actualSize, serverTotalBytes ?: 0L), settings)
        }
        if (restartFromZeroAfter416 && isRunActive(entity.id, runGen)) {
            error("بازه دانلود قدیمی نامعتبر بود؛ تلاش مجدد از ابتدا")
        }
    }

    private suspend fun commitDirectFileToTarget(
        entity: DownloadEntity,
        tempFile: File,
        expectedTotal: Long,
        settings: GlassSettings
    ) {
        val target = createTargetOutput(entity.fileName, entity.format, settings)
        val writtenBytes = FileInputStream(tempFile).use { inp ->
            BufferedOutputStream(target.outputStream, IO_BUFFER_SIZE).use { out ->
                val copied = inp.copyTo(out, bufferSize = IO_BUFFER_SIZE)
                out.flush()
                copied
            }
        }
        finalizeMediaStoreIfNeeded(target.uri)
        val thumbSource = tempFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
            ?: target.filePath
            ?: target.uri.toString()
        saveInitialVideoCover(entity.id, thumbSource)
        cleanupTempFiles(entity.id)

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.COMPLETED,
            downloadedBytes = writtenBytes,
            totalBytes = maxOf(writtenBytes, expectedTotal),
            speedBytesPerSec = 0L,
            localUri = target.uri.toString(),
            localFilePath = target.filePath
        )
        if (settings.enableNotifications) {
            showCompletionNotification(entity.id.toInt(), entity.fileName)
        }
    }

    private data class RangeProbeResult(
        val supportsRange: Boolean,
        val totalBytes: Long?,
        val etag: String? = null,
        val lastModified: String? = null,
        val finalUrl: String = "",
        val httpCode: Int? = null
    )

    private fun probeRangeSupportAndSize(
        entityId: Long,
        runGen: Long,
        url: String,
        referer: String?
    ): RangeProbeResult {
        val rangeProbe = runCatching {
            useTrackedGet(entityId, runGen, url, referer, mapOf("Range" to "bytes=0-0")) { resp ->
                if (resp.code == 206) {
                    val total = DownloadRetrySupport.parseTotalFromContentRange(resp.header("Content-Range"))
                    RangeProbeResult(
                        supportsRange = total != null,
                        totalBytes = total,
                        etag = resp.header("ETag"),
                        lastModified = resp.header("Last-Modified"),
                        finalUrl = resp.request.url.toString(),
                        httpCode = resp.code
                    )
                } else {
                    val len = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                    RangeProbeResult(
                        supportsRange = false,
                        totalBytes = len,
                        etag = resp.header("ETag"),
                        lastModified = resp.header("Last-Modified"),
                        finalUrl = resp.request.url.toString(),
                        httpCode = resp.code
                    )
                }
            }
        }.getOrElse { err ->
            if (err is CancellationException || !isRunActive(entityId, runGen)) {
                throw CancellationException("Paused or cancelled")
            }
            null
        }

        if (rangeProbe?.totalBytes != null) return rangeProbe
        if (rangeProbe?.httpCode != null && DownloadRetrySupport.isExpiredLinkHttpCode(rangeProbe.httpCode)) {
            return rangeProbe
        }

        // Fallback HEAD probe for servers that only send Content-Length on HEAD
        val headTotal = runCatching {
            val req = okhttp3.Request.Builder().url(url).head().apply {
                analyzer.applySmartHeaders(this, url, referer, includeRefererAndOrigin = true)
            }.build()
            val call = analyzer.httpClient.newCall(req)
            registerCall(entityId, call)
            try {
                call.execute().use { resp ->
                    val acceptsRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    val len = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                    RangeProbeResult(
                        supportsRange = acceptsRanges && len != null,
                        totalBytes = len,
                        etag = resp.header("ETag"),
                        lastModified = resp.header("Last-Modified"),
                        finalUrl = resp.request.url.toString(),
                        httpCode = resp.code
                    )
                }
            } finally {
                unregisterCall(entityId, call)
            }
        }.getOrElse { err ->
            if (err is CancellationException || !isRunActive(entityId, runGen)) {
                throw CancellationException("Paused or cancelled")
            }
            null
        }

        return headTotal ?: rangeProbe ?: RangeProbeResult(false, null)
    }

    private fun selectWorkerCount(totalBytes: Long): Int = when {
        totalBytes >= 80L * 1024L * 1024L -> DIRECT_MAX_CONNECTIONS
        totalBytes >= 25L * 1024L * 1024L -> 12
        totalBytes >= 8L * 1024L * 1024L -> 8
        totalBytes >= 2L * 1024L * 1024L -> 6
        else -> 4
    }

    private fun writeChunkMeta(metaFile: File, totalBytes: Long, workers: Int) {
        val props = Properties().apply {
            setProperty("totalBytes", totalBytes.toString())
            setProperty("workers", workers.toString())
        }
        FileOutputStream(metaFile).use { props.store(it, "idowanloder chunk meta") }
    }

    private fun readChunkMeta(metaFile: File): Pair<Long, Int>? = runCatching {
        val props = Properties()
        FileInputStream(metaFile).use { props.load(it) }
        val total = props.getProperty("totalBytes")?.toLongOrNull() ?: return@runCatching null
        val workers = props.getProperty("workers")?.toIntOrNull()?.coerceIn(1, 32) ?: return@runCatching null
        total to workers
    }.getOrNull()

    /**
     * Always-on multi-connection resumable HTTP Range downloader (up to 16 parallel workers, 256 KB buffers).
     * Persists every chunk file + meta.properties so pausing/restarting NEVER resets progress to 0%.
     */
    private suspend fun runDirectParallelRangeDownload(
        entity: DownloadEntity,
        totalBytes: Long,
        workers: Int,
        settings: GlassSettings,
        isResuming: Boolean,
        runGen: Long
    ): Boolean {
        val chunkSize = (totalBytes + workers - 1L) / workers
        val tmpDir = directChunksDir(entity.id).apply {
            if (!isResuming) deleteRecursively()
            mkdirs()
        }
        val metaFile = File(tmpDir, META_FILE_NAME)
        writeChunkMeta(metaFile, totalBytes, workers)

        val chunkFiles = (0 until workers).map { File(tmpDir, "part_$it.bin") }

        var initialResumedBytes = 0L
        for (idx in 0 until workers) {
            val start = idx * chunkSize
            val end = minOf(totalBytes - 1L, start + chunkSize - 1L)
            val expectedLen = (end - start + 1L).coerceAtLeast(0L)
            val partFile = chunkFiles[idx]
            if (partFile.exists()) {
                val len = partFile.length()
                if (len > expectedLen || len < 0L) {
                    partFile.delete()
                } else {
                    initialResumedBytes += len
                }
            }
        }

        val totalDownloaded = AtomicLong(initialResumedBytes)
        liveByteTracker[entity.id] = initialResumedBytes
        liveTotalTracker[entity.id] = totalBytes

        if (isRunActive(entity.id, runGen)) {
            repository.updateProgress(
                id = entity.id,
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = initialResumedBytes.coerceAtMost(totalBytes),
                totalBytes = totalBytes,
                speedBytesPerSec = 0L
            )
        }

        var lastBytes = initialResumedBytes
        var lastTime = System.currentTimeMillis()
        var smoothedSpeed = 0L

        val tickerJob = scope.launch {
            while (isActive && isRunActive(entity.id, runGen)) {
                delay(PROGRESS_INTERVAL_MS)
                if (!isActive || !isRunActive(entity.id, runGen)) break
                val now = System.currentTimeMillis()
                val cur = totalDownloaded.get().coerceAtMost(totalBytes)
                liveByteTracker[entity.id] = cur
                val instantSpeed = ((cur - lastBytes).coerceAtLeast(0L) * 1000L) /
                    (now - lastTime).coerceAtLeast(1L)
                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed
                else ((smoothedSpeed * 3L + instantSpeed * 7L) / 10L)
                lastBytes = cur
                lastTime = now
                if (isRunActive(entity.id, runGen)) {
                    repository.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.DOWNLOADING,
                        downloadedBytes = cur,
                        totalBytes = totalBytes,
                        speedBytesPerSec = smoothedSpeed
                    )
                    DownloadForegroundService.reportActive(
                        context = context,
                        key = "video_${entity.id}",
                        title = entity.title.ifBlank { entity.fileName },
                        downloadedBytes = cur,
                        totalBytes = totalBytes,
                        speedBytesPerSec = smoothedSpeed,
                        isVideo = true
                    )
                }
            }
        }
        activeTickerJobs[entity.id] = tickerJob

        val allChunksComplete: Boolean
        try {
            allChunksComplete = coroutineScope {
                val jobs = (0 until workers).map { idx ->
                    val start = idx * chunkSize
                    val end = minOf(totalBytes - 1L, start + chunkSize - 1L)
                    async(Dispatchers.IO) {
                        if (start > end) return@async true
                        val expectedLen = end - start + 1L
                        val partFile = chunkFiles[idx]
                        var attempts = 0
                        var done = false
                        while (attempts < 4 && !done) {
                            if (!isActive || !isRunActive(entity.id, runGen)) {
                                throw CancellationException("Paused or cancelled")
                            }
                            val already = if (partFile.exists()) partFile.length() else 0L
                            if (already >= expectedLen) {
                                done = true
                                break
                            }
                            attempts++
                            val reqStart = start + already
                            val result = runCatching {
                                useTrackedGet(
                                    entity.id,
                                    runGen,
                                    entity.sourceUrl,
                                    entity.pageUrl,
                                    mapOf("Range" to "bytes=$reqStart-$end")
                                ) { resp ->
                                    if (resp.code == 416 && partFile.exists() && partFile.length() >= expectedLen) {
                                        return@useTrackedGet
                                    }
                                    if (resp.code != 206) {
                                        error("Range rejected: HTTP ${resp.code}")
                                    }
                                    val body = resp.body ?: error("Empty chunk body")
                                    val append = already > 0L
                                    BufferedOutputStream(FileOutputStream(partFile, append), IO_BUFFER_SIZE).use { out ->
                                        val buf = ByteArray(IO_BUFFER_SIZE)
                                        body.byteStream().use { inp ->
                                            var chunkWritten = already
                                            while (chunkWritten < expectedLen) {
                                                if (!isActive || !isRunActive(entity.id, runGen)) {
                                                    out.flush()
                                                    throw CancellationException("Paused or cancelled")
                                                }
                                                val maxToRead = minOf(buf.size.toLong(), expectedLen - chunkWritten).toInt()
                                                val read = try {
                                                    inp.read(buf, 0, maxToRead)
                                                } catch (t: Throwable) {
                                                    out.flush()
                                                    if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")
                                                    throw t
                                                }
                                                if (read == -1) break
                                                out.write(buf, 0, read)
                                                chunkWritten += read
                                                val newTotal = totalDownloaded.addAndGet(read.toLong())
                                                liveByteTracker[entity.id] = newTotal.coerceAtMost(totalBytes)
                                            }
                                        }
                                        out.flush()
                                    }
                                }
                            }
                            if (result.isSuccess) {
                                if (partFile.exists() && partFile.length() >= expectedLen) {
                                    done = true
                                } else if (attempts < 4) {
                                    delay(200L * attempts)
                                }
                            } else if (result.exceptionOrNull() is CancellationException || !isRunActive(entity.id, runGen)) {
                                throw CancellationException("Paused or cancelled")
                            } else if (attempts < 4) {
                                delay(200L * attempts)
                            }
                        }
                        done
                    }
                }
                jobs.awaitAll().all { it }
            }
        } catch (ce: CancellationException) {
            stopTicker(entity.id)
            abortActiveCalls(entity.id)
            if (currentGeneration(entity.id) == runGen) {
                val cancelled = cancelRequested.contains(entity.id)
                val savedBytes = if (cancelled) 0L else totalDownloaded.get().coerceAtMost(totalBytes)
                if (cancelled) {
                    tmpDir.deleteRecursively()
                    liveByteTracker.remove(entity.id)
                } else {
                    liveByteTracker[entity.id] = savedBytes
                }
            }
            throw ce
        } finally {
            if (activeTickerJobs[entity.id] === tickerJob) {
                stopTicker(entity.id)
            } else {
                tickerJob.cancel()
            }
        }

        if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")

        if (!allChunksComplete) {
            liveByteTracker[entity.id] = totalDownloaded.get().coerceAtMost(totalBytes)
            return false
        }

        val actualChunkSum = chunkFiles.sumOf { if (it.exists()) it.length() else 0L }
        if (actualChunkSum < totalBytes) {
            liveByteTracker[entity.id] = actualChunkSum
            return false
        }

        val target = createTargetOutput(entity.fileName, entity.format, settings)
        var writtenTotal = 0L
        BufferedOutputStream(target.outputStream, IO_BUFFER_SIZE).use { out ->
            val buf = ByteArray(IO_BUFFER_SIZE)
            for (part in chunkFiles) {
                if (!part.exists()) continue
                FileInputStream(part).use { inp ->
                    while (true) {
                        val read = inp.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        writtenTotal += read
                    }
                }
            }
            out.flush()
        }
        finalizeMediaStoreIfNeeded(target.uri)
        val thumbSource = target.filePath ?: target.uri.toString()
        saveInitialVideoCover(entity.id, thumbSource)
        cleanupTempFiles(entity.id)

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.COMPLETED,
            downloadedBytes = writtenTotal,
            totalBytes = maxOf(writtenTotal, totalBytes),
            speedBytesPerSec = 0L,
            localUri = target.uri.toString(),
            localFilePath = target.filePath
        )
        if (settings.enableNotifications) {
            showCompletionNotification(entity.id.toInt(), entity.fileName)
        }
        return true
    }

    /**
     * Sliding-window concurrent HLS downloader (24 simultaneous segment workers)
     * with live byte streaming and atomic per-segment files so pausing/resuming NEVER restarts from 0%.
     */
    private suspend fun runHlsDownload(
        entity: DownloadEntity,
        settings: GlassSettings,
        runGen: Long
    ) {
        if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")
        val videoPlaylist = analyzer.fetchHlsMediaPlaylist(
            playlistUrl = entity.sourceUrl,
            referer = entity.pageUrl,
            explicitAudioUrl = entity.audioUrl
        )
        if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")
        if (videoPlaylist.hasUnsupportedDrm) {
            error("این ویدیو دارای قفل DRM است و امکان دانلود آن وجود ندارد")
        }
        if (videoPlaylist.segments.isEmpty()) {
            error("لیست پخش HLS خالی است یا توسط سرور مسدود شده است")
        }

        val audioPlaylist = videoPlaylist.audioPlaylistUrl?.let { audioUrl ->
            runCatching {
                analyzer.fetchHlsMediaPlaylist(audioUrl, entity.pageUrl)
            }.getOrNull()?.takeIf { !it.hasUnsupportedDrm && it.segments.isNotEmpty() }
        }
        if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")

        val tmpDir = hlsTmpDir(entity.id).apply { mkdirs() }
        val videoExt = if (videoPlaylist.isFmp4) "mp4" else "ts"
        val audioExt = when {
            audioPlaylist == null -> "mp4"
            audioPlaylist.isFmp4 -> "mp4"
            audioPlaylist.segments.firstOrNull()?.url?.substringBefore('?')?.endsWith(".aac", ignoreCase = true) == true -> "aac"
            else -> "ts"
        }

        val vInitFile = File(tmpDir, "v_init.bin")
        val aInitFile = File(tmpDir, "a_init.bin")
        val vSegFiles = List(videoPlaylist.segments.size) { File(tmpDir, "v_seg_%05d.bin".format(it)) }
        val aSegFiles = audioPlaylist?.let { ap ->
            List(ap.segments.size) { File(tmpDir, "a_seg_%05d.bin".format(it)) }
        } ?: emptyList()

        // Count already completed segments AND valid partial `.part` bytes on disk for TRUE zero-loss resume
        var completedOnDiskBytes = 0L
        var partialOnDiskBytes = 0L
        var doneCount = 0
        if (videoPlaylist.initSegment != null && vInitFile.exists() && vInitFile.length() > 0L) {
            completedOnDiskBytes += vInitFile.length()
        }
        for (f in vSegFiles) {
            if (f.exists() && f.length() > 0L) {
                completedOnDiskBytes += f.length()
                doneCount++
            } else {
                val part = File(f.parentFile, "${f.name}.part")
                if (part.exists() && part.length() > 0L) {
                    partialOnDiskBytes += part.length()
                }
            }
        }
        if (audioPlaylist != null) {
            if (audioPlaylist.initSegment != null && aInitFile.exists() && aInitFile.length() > 0L) {
                completedOnDiskBytes += aInitFile.length()
            }
            for (f in aSegFiles) {
                if (f.exists() && f.length() > 0L) {
                    completedOnDiskBytes += f.length()
                    doneCount++
                } else {
                    val part = File(f.parentFile, "${f.name}.part")
                    if (part.exists() && part.length() > 0L) {
                        partialOnDiskBytes += part.length()
                    }
                }
            }
        }

        val alreadyBytes = completedOnDiskBytes + partialOnDiskBytes
        val totalSteps = (videoPlaylist.segments.size + (audioPlaylist?.segments?.size ?: 0)).coerceAtLeast(1)
        val initialEstimate = when {
            doneCount > 0 -> ((completedOnDiskBytes.toDouble() / doneCount) * totalSteps).toLong().coerceAtLeast(alreadyBytes)
            entity.totalBytes > 0L -> maxOf(entity.totalBytes, alreadyBytes)
            else -> totalSteps * 550_000L
        }

        val liveDownloaded = AtomicLong(alreadyBytes)
        val completedBytes = AtomicLong(completedOnDiskBytes)
        val completedSteps = AtomicInteger(doneCount)
        liveByteTracker[entity.id] = alreadyBytes
        liveTotalTracker[entity.id] = initialEstimate

        val keyCache = ConcurrentHashMap<String, ByteArray>()
        val isTwimgPlaylist = isPublicStatelessCdn(entity.sourceUrl) ||
            videoPlaylist.segments.firstOrNull()?.url?.let(::isPublicStatelessCdn) == true
        val effectiveConcurrency = if (isTwimgPlaylist) HLS_TWIMG_CONCURRENCY else HLS_CONCURRENCY
        val semaphore = Semaphore(effectiveConcurrency)

        if (isRunActive(entity.id, runGen)) {
            repository.updateProgress(
                id = entity.id,
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = alreadyBytes,
                totalBytes = initialEstimate,
                speedBytesPerSec = 0L,
                hlsSegmentIndex = completedSteps.get()
            )
        }

        val speedSamples = ArrayDeque<Pair<Long, Long>>()
        var smoothedTotalEstimate = initialEstimate

        val tickerJob = scope.launch {
            while (isActive && isRunActive(entity.id, runGen)) {
                delay(PROGRESS_INTERVAL_MS)
                if (!isActive || !isRunActive(entity.id, runGen)) break
                val now = System.currentTimeMillis()
                val cur = liveDownloaded.get()
                val doneB = completedBytes.get()
                val stepsDone = completedSteps.get()

                // 2.2-second sliding window for rock-steady, accurate speed display
                speedSamples.addLast(now to cur)
                while (speedSamples.size > 2 && now - speedSamples.first().first > SPEED_WINDOW_MS) {
                    speedSamples.removeFirst()
                }
                val windowSpeed = if (speedSamples.size >= 2) {
                    val oldest = speedSamples.first()
                    val dt = (now - oldest.first).coerceAtLeast(1L)
                    val db = (cur - oldest.second).coerceAtLeast(0L)
                    (db * 1000L) / dt
                } else 0L

                // Estimate total strictly from COMPLETED segments (never inflated by in-flight parallel streams!)
                val dynamicTotal = if (stepsDone >= totalSteps) {
                    cur
                } else if (stepsDone >= 2 && doneB > 0L) {
                    val rawProjected = ((doneB.toDouble() / stepsDone) * totalSteps).toLong()
                    smoothedTotalEstimate = if (smoothedTotalEstimate <= 0L || smoothedTotalEstimate == initialEstimate) {
                        rawProjected
                    } else {
                        ((smoothedTotalEstimate * 7L) + (rawProjected * 3L)) / 10L
                    }
                    maxOf(smoothedTotalEstimate, cur + 1024L)
                } else if (stepsDone == 1 && doneB > 0L) {
                    val oneSegEst = ((doneB.toDouble()) * totalSteps).toLong()
                    smoothedTotalEstimate = if (entity.totalBytes > 0L) {
                        ((entity.totalBytes * 6L) + (oneSegEst * 4L)) / 10L
                    } else {
                        oneSegEst
                    }
                    maxOf(smoothedTotalEstimate, cur + 1024L)
                } else {
                    maxOf(initialEstimate, cur + 1024L)
                }

                liveByteTracker[entity.id] = cur
                liveTotalTracker[entity.id] = dynamicTotal
                if (isRunActive(entity.id, runGen)) {
                    repository.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.DOWNLOADING,
                        downloadedBytes = cur,
                        totalBytes = dynamicTotal,
                        speedBytesPerSec = windowSpeed,
                        hlsSegmentIndex = stepsDone
                    )
                    DownloadForegroundService.reportActive(
                        context = context,
                        key = "video_${entity.id}",
                        title = entity.title.ifBlank { entity.fileName },
                        downloadedBytes = cur,
                        totalBytes = dynamicTotal,
                        speedBytesPerSec = windowSpeed,
                        isVideo = true
                    )
                }
            }
        }
        activeTickerJobs[entity.id] = tickerJob

        try {
            // Download init segments if needed (streamed directly to disk)
            if (videoPlaylist.initSegment != null && !(vInitFile.exists() && vInitFile.length() > 0L)) {
                val initSize = fetchSegmentToFileWithRetry(
                    entity.id, runGen, videoPlaylist.initSegment, vInitFile, entity.pageUrl, keyCache, liveDownloaded
                )
                completedBytes.addAndGet(initSize)
            }
            if (audioPlaylist?.initSegment != null && !(aInitFile.exists() && aInitFile.length() > 0L)) {
                val initSize = fetchSegmentToFileWithRetry(
                    entity.id, runGen, audioPlaylist.initSegment, aInitFile, entity.pageUrl, keyCache, liveDownloaded
                )
                completedBytes.addAndGet(initSize)
            }

            // Concurrent sliding-window download for all missing video + audio segments (streaming straight to disk)
            coroutineScope {
                val videoJobs = videoPlaylist.segments.mapIndexedNotNull { idx, seg ->
                    val segFile = vSegFiles[idx]
                    if (segFile.exists() && segFile.length() > 0L) return@mapIndexedNotNull null
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!isActive || !isRunActive(entity.id, runGen)) {
                                throw CancellationException("Paused or cancelled")
                            }
                            val segSize = fetchSegmentToFileWithRetry(
                                entity.id, runGen, seg, segFile, entity.pageUrl, keyCache, liveDownloaded
                            )
                            completedBytes.addAndGet(segSize)
                            completedSteps.incrementAndGet()
                        }
                    }
                }
                val audioJobs = audioPlaylist?.segments?.mapIndexedNotNull { idx, seg ->
                    val segFile = aSegFiles[idx]
                    if (segFile.exists() && segFile.length() > 0L) return@mapIndexedNotNull null
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!isActive || !isRunActive(entity.id, runGen)) {
                                throw CancellationException("Paused or cancelled")
                            }
                            val segSize = fetchSegmentToFileWithRetry(
                                entity.id, runGen, seg, segFile, entity.pageUrl, keyCache, liveDownloaded
                            )
                            completedBytes.addAndGet(segSize)
                            completedSteps.incrementAndGet()
                        }
                    }
                } ?: emptyList()

                (videoJobs + audioJobs).awaitAll()
            }
        } catch (ce: CancellationException) {
            stopTicker(entity.id)
            abortActiveCalls(entity.id)
            if (currentGeneration(entity.id) == runGen) {
                val cancelled = cancelRequested.contains(entity.id)
                val savedBytes = if (cancelled) 0L else liveDownloaded.get()
                val doneB = completedBytes.get()
                val stepsDone = completedSteps.get()
                val estTotal = if (stepsDone > 0 && doneB > 0L) {
                    maxOf(savedBytes, ((doneB.toDouble() / stepsDone) * totalSteps).toLong())
                } else maxOf(initialEstimate, savedBytes)
                if (cancelled) {
                    tmpDir.deleteRecursively()
                    liveByteTracker.remove(entity.id)
                } else {
                    liveByteTracker[entity.id] = savedBytes
                    liveTotalTracker[entity.id] = estTotal
                }
            }
            throw ce
        } finally {
            if (activeTickerJobs[entity.id] === tickerJob) {
                stopTicker(entity.id)
            } else {
                tickerJob.cancel()
            }
        }

        if (!isRunActive(entity.id, runGen)) throw CancellationException("Paused or cancelled")

        // Verify all segments are present before assembling
        if (vSegFiles.any { !it.exists() || it.length() <= 0L }) {
            error("بخشی از ویدیو ناقص دریافت شد؛ برای ادامه دوباره امتحان کنید")
        }
        if (aSegFiles.any { !it.exists() || it.length() <= 0L }) {
            error("بخشی از صدا ناقص دریافت شد؛ برای ادامه دوباره امتحان کنید")
        }

        val videoTmpFile = File(tmpDir, "video_raw.$videoExt")
        concatFiles(
            inputs = buildList {
                if (videoPlaylist.initSegment != null && vInitFile.exists()) add(vInitFile)
                addAll(vSegFiles)
            },
            output = videoTmpFile
        )

        val audioTmpFile = if (audioPlaylist != null) {
            val outAudio = File(tmpDir, "audio_raw.$audioExt")
            concatFiles(
                inputs = buildList {
                    if (audioPlaylist.initSegment != null && aInitFile.exists()) add(aInitFile)
                    addAll(aSegFiles)
                },
                output = outAudio
            )
            outAudio
        } else null

        val muxedTmpFile = File(tmpDir, "muxed_output.mp4")
        val validAudioFile = audioTmpFile?.takeIf { it.exists() && it.length() > 0L }
        val muxExt = Mp4Remuxer.muxToContainer(
            videoFile = videoTmpFile,
            audioFile = validAudioFile,
            outputFile = muxedTmpFile
        )
        val finalSourceFile: File
        val finalExt: String
        if (muxExt != null && muxedTmpFile.exists() && muxedTmpFile.length() > 1024L) {
            finalSourceFile = muxedTmpFile
            finalExt = muxExt
        } else if (validAudioFile != null && !Mp4Remuxer.hasAudioTrack(videoTmpFile)) {
            error("ترکیب صدا و تصویر با موفقیت انجام نشد")
        } else {
            finalSourceFile = videoTmpFile
            finalExt = videoExt
        }

        val finalFileName = entity.fileName.substringBeforeLast('.') + ".$finalExt"
        val target = createTargetOutput(finalFileName, finalExt, settings)
        val finalBytes = FileInputStream(finalSourceFile).use { input ->
            BufferedOutputStream(target.outputStream, IO_BUFFER_SIZE).use { out ->
                val copied = input.copyTo(out, bufferSize = IO_BUFFER_SIZE)
                out.flush()
                copied
            }
        }
        if (finalBytes <= 0L) {
            error("خطا در ذخیره فایل نهایی")
        }
        finalizeMediaStoreIfNeeded(target.uri)
        val thumbSource = finalSourceFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
            ?: target.filePath
            ?: target.uri.toString()
        saveInitialVideoCover(entity.id, thumbSource)
        repository.updateOutputMeta(entity.id, finalExt, finalFileName)
        cleanupTempFiles(entity.id)

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.COMPLETED,
            downloadedBytes = finalBytes,
            totalBytes = finalBytes,
            speedBytesPerSec = 0L,
            localUri = target.uri.toString(),
            localFilePath = target.filePath,
            hlsSegmentIndex = totalSteps
        )
        if (settings.enableNotifications) {
            showCompletionNotification(entity.id.toInt(), finalFileName)
        }
    }

    private fun concatFiles(inputs: List<File>, output: File) {
        val buf = ByteArray(IO_BUFFER_SIZE)
        BufferedOutputStream(FileOutputStream(output, false), IO_BUFFER_SIZE).use { out ->
            for (file in inputs) {
                if (!file.exists()) continue
                FileInputStream(file).use { inp ->
                    while (true) {
                        val read = inp.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                    }
                }
            }
            out.flush()
        }
    }

    /**
     * Streams an HLS segment directly to `<target>.part` on disk (zero RAM bloat), supports
     * byte-level resume via `Range: bytes=<offset>-` for unencrypted non-ranged segments,
     * and atomically renames to `<target>` once completely received.
     */
    private suspend fun fetchSegmentToFileWithRetry(
        entityId: Long,
        runGen: Long,
        seg: VideoAnalyzer.HlsSegmentSpec,
        targetFile: File,
        referer: String?,
        keyCache: MutableMap<String, ByteArray>,
        liveCounter: AtomicLong
    ): Long {
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        val isEncrypted = seg.key != null && seg.key.method == "AES-128" && !seg.key.uri.isNullOrBlank()
        val hasByteRange = seg.rangeLength != null
        val canResumePartial = !isEncrypted && !hasByteRange

        var lastError: Throwable? = null
        val delays = longArrayOf(250L, 600L, 1200L, 2000L)
        for (attempt in 0..delays.size) {
            if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")
            val existingPartial = if (canResumePartial && partFile.exists()) partFile.length() else 0L
            val extraHeaders = when {
                hasByteRange -> {
                    val start = seg.rangeOffset ?: 0L
                    val end = start + seg.rangeLength!! - 1L
                    mapOf("Range" to "bytes=$start-$end")
                }
                existingPartial > 0L -> mapOf("Range" to "bytes=$existingPartial-")
                else -> emptyMap()
            }
            var addedThisAttempt = 0L
            var resetCounterOnRetry = false
            try {
                val finalSize = useTrackedGet(entityId, runGen, seg.url, referer, extraHeaders) { resp ->
                    if (resp.code == 416 && existingPartial > 0L) {
                        return@useTrackedGet existingPartial
                    }
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("خطای دریافت بخش: HTTP ${resp.code}")
                    }
                    val body = resp.body ?: return@useTrackedGet 0L
                    if (isEncrypted) {
                        val out = ByteArrayOutputStream(maxOf(body.contentLength().toInt(), 64 * 1024))
                        val buf = ByteArray(SEGMENT_IO_BUFFER_SIZE)
                        body.byteStream().use { inp ->
                            while (true) {
                                if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")
                                val read = inp.read(buf)
                                if (read == -1) break
                                out.write(buf, 0, read)
                                addedThisAttempt += read
                                liveCounter.addAndGet(read.toLong())
                            }
                        }
                        val decrypted = decryptAes128(
                            entityId, runGen, out.toByteArray(), seg.key!!, seg.mediaSequence, referer, keyCache
                        )
                        FileOutputStream(partFile, false).use { it.write(decrypted) }
                        decrypted.size.toLong()
                    } else {
                        val append = resp.code == 206 && existingPartial > 0L
                        if (!append && existingPartial > 0L) {
                            // Server ignored Range and sent full segment from byte 0
                            liveCounter.addAndGet(-existingPartial)
                        }
                        var written = if (append) existingPartial else 0L
                        val expectedLen = when {
                            append -> {
                                val contentRange = resp.header("Content-Range")
                                contentRange?.substringAfterLast("/")?.trim()?.toLongOrNull()
                                    ?: (existingPartial + body.contentLength().coerceAtLeast(0L)).takeIf { it > existingPartial }
                            }
                            else -> body.contentLength().takeIf { it > 0L }
                        }
                        val buf = ByteArray(SEGMENT_IO_BUFFER_SIZE)
                        FileOutputStream(partFile, append).use { fos ->
                            body.byteStream().use { inp ->
                                var pendingFlush = 0L
                                try {
                                    while (true) {
                                        if (!isRunActive(entityId, runGen)) {
                                            throw CancellationException("Paused or cancelled")
                                        }
                                        val read = inp.read(buf)
                                        if (read == -1) break
                                        fos.write(buf, 0, read)
                                        written += read
                                        addedThisAttempt += read
                                        pendingFlush += read
                                        if (pendingFlush >= SEGMENT_IO_BUFFER_SIZE * 2L) {
                                            liveCounter.addAndGet(pendingFlush)
                                            pendingFlush = 0L
                                        }
                                    }
                                } finally {
                                    if (pendingFlush > 0L) {
                                        liveCounter.addAndGet(pendingFlush)
                                    }
                                }
                            }
                            fos.flush()
                        }
                        if (expectedLen != null && expectedLen > 0L && written < expectedLen) {
                            error("بخش ویدیو ناقص دریافت شد ($written / $expectedLen)")
                        }
                        written
                    }
                }
                if (!isRunActive(entityId, runGen)) throw CancellationException("Paused or cancelled")
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                return targetFile.length().takeIf { it > 0L } ?: finalSize
            } catch (e: Throwable) {
                if (isEncrypted) {
                    resetCounterOnRetry = true
                }
                if (resetCounterOnRetry && addedThisAttempt > 0L) {
                    liveCounter.addAndGet(-addedThisAttempt)
                }
                if (e is CancellationException || !isRunActive(entityId, runGen)) {
                    throw CancellationException("Paused or cancelled")
                }
                lastError = e
                if (attempt < delays.size) delay(delays[attempt])
            }
        }
        throw lastError ?: IllegalStateException("خطا در دریافت بخش ویدیو")
    }

    private fun decryptAes128(
        entityId: Long,
        runGen: Long,
        data: ByteArray,
        keySpec: VideoAnalyzer.HlsEncryptionKey,
        sequence: Long,
        referer: String?,
        keyCache: MutableMap<String, ByteArray>
    ): ByteArray {
        val keyUri = keySpec.uri ?: return data
        val keyBytes = keyCache.getOrPut(keyUri) {
            useTrackedGet(entityId, runGen, keyUri, referer) { resp ->
                if (!resp.isSuccessful) error("خطا در دریافت کلید رمزگشایی: HTTP ${resp.code}")
                resp.body?.bytes() ?: error("کلید خالی است")
            }
        }
        val ivBytes = keySpec.ivHex?.let(::parseHexIv) ?: ByteBuffer.allocate(16).putLong(8, sequence).array()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        return cipher.doFinal(data)
    }

    private fun parseHexIv(raw: String): ByteArray {
        val clean = raw.trim().removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
        val out = ByteArray(16)
        for (i in 0 until 16) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private data class OutputTarget(
        val uri: Uri,
        val filePath: String?,
        val outputStream: OutputStream
    )

    private fun createTargetOutput(
        fileName: String,
        extension: String,
        settings: GlassSettings
    ): OutputTarget {
        val extLower = extension.lowercase()
        val mime = when (extLower) {
            "ts" -> "video/mp2t"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extLower) ?: "application/octet-stream"
        }
        val category = AdmCategory.detect(fileName, mime)
        val baseSubfolder = settings.subfolderName.trim().ifBlank { "idowanloder" }
        val relSubfolder = AdmCategory.relativeFolder(
            baseSubfolder = baseSubfolder,
            category = category,
            autoCategorize = settings.autoCategorize
        )

        // 1) Custom SAF folder selected by user (creates <base>/<Category> when auto-categorize is on)
        if (settings.saveLocationMode == SaveLocationMode.CUSTOM_SAF &&
            !settings.customFolderUri.isNullOrBlank()
        ) {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(settings.customFolderUri))
                ?: error("دسترسی به پوشه انتخابی معتبر نیست")
            val baseDirDoc = rootDoc.findFile(baseSubfolder) ?: rootDoc.createDirectory(baseSubfolder) ?: rootDoc
            val finalDirDoc = if (settings.autoCategorize && category != AdmCategory.ALL && category.folderName.isNotBlank()) {
                baseDirDoc.findFile(category.folderName) ?: baseDirDoc.createDirectory(category.folderName) ?: baseDirDoc
            } else {
                baseDirDoc
            }
            val fileDoc = finalDirDoc.createFile(mime, fileName)
                ?: error("امکان ایجاد فایل در پوشه انتخابی وجود ندارد")
            val os = context.contentResolver.openOutputStream(fileDoc.uri, "w")
                ?: error("خطا در باز کردن فایل خروجی")
            return OutputTarget(fileDoc.uri, null, os)
        }

        // 2) Public Downloads/Movies via MediaStore on Android 10+ (Scoped Storage & Play compliant)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val useMovies = settings.saveLocationMode == SaveLocationMode.MOVIES &&
                (category == AdmCategory.VIDEO || mime.startsWith("video/"))
            val collection = if (useMovies) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relBase = if (useMovies) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$relBase/$relSubfolder")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val inserted = context.contentResolver.insert(collection, values)
            if (inserted != null) {
                val os = context.contentResolver.openOutputStream(inserted, "w")
                if (os != null) return OutputTarget(inserted, null, os)
            }
        }

        // 3) Fallback app-specific external dir
        val useMoviesFallback = settings.saveLocationMode == SaveLocationMode.MOVIES && category == AdmCategory.VIDEO
        val baseDir = context.getExternalFilesDir(
            if (useMoviesFallback) {
                Environment.DIRECTORY_MOVIES
            } else {
                Environment.DIRECTORY_DOWNLOADS
            }
        ) ?: context.filesDir
        val targetDir = File(baseDir, relSubfolder).apply { mkdirs() }
        val file = File(targetDir, fileName)
        return OutputTarget(Uri.fromFile(file), file.absolutePath, FileOutputStream(file, false))
    }

    private fun finalizeMediaStoreIfNeeded(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, values, null, null)
            }
        }
    }

    fun openDownloadedFile(entity: DownloadEntity): Boolean {
        val raw = entity.localUri ?: return false
        return runCatching {
            val uri = Uri.parse(raw)
            val mime = when (entity.format.lowercase()) {
                "ts" -> "video/mp2t"
                "webm" -> "video/webm"
                "mp4", "m4v" -> "video/mp4"
                else -> "video/*"
            }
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

    private fun showCompletionNotification(id: Int, fileName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("دانلود تکمیل شد")
            .setContentText(fileName)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notif) }
    }
}

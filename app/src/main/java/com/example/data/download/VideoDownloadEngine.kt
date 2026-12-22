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
import com.example.data.extractor.VideoAnalyzer
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadRepository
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
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Controllable real download engine with TRUE Pause & Resume support:
 * - Direct MP4/WebM/MKV downloads use HTTP Range resume (`bytes=<downloaded>-`)
 * - HLS (.m3u8) downloads persist `hlsSegmentIndex` so resuming continues from the exact segment
 * - Saves to Downloads/<subfolder>, Movies/<subfolder> (via MediaStore on API 29+), or custom SAF folders
 */
class VideoDownloadEngine(
    private val context: Context,
    private val repository: DownloadRepository,
    private val analyzer: VideoAnalyzer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val pauseRequested = ConcurrentHashMap.newKeySet<Long>()
    private val cancelRequested = ConcurrentHashMap.newKeySet<Long>()

    private val channelId = "glass_video_downloads"

    private companion object {
        const val IO_BUFFER_SIZE = 64 * 1024
        const val DIRECT_PARALLEL_CONNECTIONS = 8
        const val MIN_PARALLEL_BYTES = 2L * 1024L * 1024L // 2 MB threshold for 8-chunk download
        const val HLS_PARALLEL_BATCH_TURBO = 10
        const val HLS_PARALLEL_BATCH_STANDARD = 2
        const val PROGRESS_INTERVAL_MS = 450L
    }

    init {
        ensureNotificationChannel()
    }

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
        val savePathLabel = FormatUtils.displayFolderPath(settings)

        scope.launch {
            val entityId = repository.insert(
                DownloadEntity(
                    title = video.title,
                    sourceUrl = quality.url,
                    pageUrl = video.pageUrl,
                    qualityLabel = quality.label,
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

    fun pauseDownload(entity: DownloadEntity) {
        pauseRequested.add(entity.id)
        activeJobs.remove(entity.id)?.cancel()
        scope.launch {
            repository.updateStatus(entity.id, DownloadStatus.PAUSED)
        }
    }

    fun resumeDownload(entity: DownloadEntity, settings: GlassSettings): Boolean {
        if (settings.wifiOnly && !isWifiConnected()) return false
        pauseRequested.remove(entity.id)
        cancelRequested.remove(entity.id)
        startOrResumeJob(entity.id, settings)
        return true
    }

    fun retryDownload(entity: DownloadEntity, settings: GlassSettings) {
        pauseRequested.remove(entity.id)
        cancelRequested.remove(entity.id)
        cleanupTempFiles(entity.id)
        scope.launch {
            repository.updateProgress(
                id = entity.id,
                status = DownloadStatus.PENDING,
                downloadedBytes = 0L,
                totalBytes = entity.totalBytes,
                speedBytesPerSec = 0L,
                hlsSegmentIndex = 0,
                localUri = null,
                localFilePath = null,
                errorMessage = null
            )
            startOrResumeJob(entity.id, settings)
        }
    }

    fun cancelDownload(entity: DownloadEntity) {
        cancelRequested.add(entity.id)
        pauseRequested.remove(entity.id)
        activeJobs.remove(entity.id)?.cancel()
        cleanupTempFiles(entity.id)
        scope.launch {
            repository.updateStatus(entity.id, DownloadStatus.CANCELLED)
        }
    }

    fun cleanupTempFiles(entityId: Long) {
        runCatching { File(context.cacheDir, "direct_tmp_$entityId.part").delete() }
        runCatching { File(context.cacheDir, "direct_chunks_$entityId").deleteRecursively() }
        runCatching { File(context.cacheDir, "hls_tmp_$entityId").deleteRecursively() }
    }

    private fun startOrResumeJob(entityId: Long, settings: GlassSettings) {
        activeJobs[entityId]?.cancel()
        val job = scope.launch {
            val entity = repository.getById(entityId) ?: return@launch
            try {
                if (entity.isHls) {
                    runHlsDownload(entity, settings)
                } else {
                    runDirectResumableDownload(entity, settings)
                }
            } catch (_: CancellationException) {
                val finalStatus = when {
                    cancelRequested.remove(entityId) -> DownloadStatus.CANCELLED
                    pauseRequested.remove(entityId) -> DownloadStatus.PAUSED
                    else -> DownloadStatus.PAUSED
                }
                repository.updateStatus(entityId, finalStatus)
            } catch (e: Exception) {
                repository.updateProgress(
                    id = entityId,
                    status = DownloadStatus.FAILED,
                    downloadedBytes = entity.downloadedBytes,
                    totalBytes = entity.totalBytes,
                    speedBytesPerSec = 0L,
                    hlsSegmentIndex = entity.hlsSegmentIndex,
                    errorMessage = e.localizedMessage ?: "خطا در دریافت فایل"
                )
            } finally {
                activeJobs.remove(entityId)
            }
        }
        activeJobs[entityId] = job
    }

    private suspend fun runDirectResumableDownload(
        entity: DownloadEntity,
        settings: GlassSettings
    ) {
        val tempFile = File(context.cacheDir, "direct_tmp_${entity.id}.part")
        val existingBytes = if (tempFile.exists() && tempFile.length() > 0L) tempFile.length() else 0L

        // Fast path: 8-connection parallel HTTP Range download on fresh downloads when turbo is enabled
        if (settings.turboDownloadEnabled && existingBytes == 0L) {
            val probeTotal = probeRangeSupportAndSize(entity.sourceUrl, entity.pageUrl)
            if (probeTotal != null && probeTotal >= MIN_PARALLEL_BYTES) {
                val parallelSucceeded = runCatching {
                    runDirectParallelRangeDownload(entity, probeTotal, settings)
                }.getOrElse { err ->
                    if (err is CancellationException) throw err
                    false
                }
                if (parallelSucceeded) return
            }
        }

        // Standard / Resume single-stream fast download strictly into internal temp .part file.
        // The final file in Downloads/Movies/SAF is NEVER created until download reaches 100%.
        val extraHeaders = if (existingBytes > 0L) {
            mapOf("Range" to "bytes=$existingBytes-")
        } else emptyMap()

        analyzer.executeGetWithFallback(entity.sourceUrl, entity.pageUrl, extraHeaders).use { resp ->
            if (!resp.isSuccessful && resp.code != 206) error("HTTP ${resp.code}")
            val body = resp.body ?: error("Empty response from server")
            val isPartialResume = resp.code == 206 && existingBytes > 0L

            val totalBytes = if (isPartialResume) {
                val contentRange = resp.header("Content-Range")
                contentRange?.substringAfterLast("/")?.trim()?.toLongOrNull()
                    ?: (existingBytes + body.contentLength().coerceAtLeast(0L))
            } else {
                body.contentLength().takeIf { it > 0L } ?: entity.totalBytes
            }

            if (!isPartialResume && tempFile.exists()) {
                tempFile.delete()
            }
            tempFile.parentFile?.mkdirs()

            var downloaded = if (isPartialResume) existingBytes else 0L
            var lastBytes = downloaded
            var lastTime = System.currentTimeMillis()
            var smoothedSpeed = 0L

            repository.updateProgress(
                id = entity.id,
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = downloaded,
                totalBytes = maxOf(totalBytes, downloaded),
                speedBytesPerSec = 0L,
                localUri = null,
                localFilePath = null
            )

            BufferedOutputStream(FileOutputStream(tempFile, isPartialResume), IO_BUFFER_SIZE).use { os ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                body.byteStream().use { input ->
                    while (true) {
                        if (!scope.isActive || pauseRequested.contains(entity.id) || cancelRequested.contains(entity.id)) {
                            os.flush()
                            val cancelled = cancelRequested.remove(entity.id)
                            pauseRequested.remove(entity.id)
                            if (cancelled) {
                                tempFile.delete()
                            }
                            repository.updateProgress(
                                id = entity.id,
                                status = if (cancelled) DownloadStatus.CANCELLED else DownloadStatus.PAUSED,
                                downloadedBytes = if (cancelled) 0L else downloaded,
                                totalBytes = maxOf(totalBytes, downloaded),
                                speedBytesPerSec = 0L,
                                localUri = null,
                                localFilePath = null
                            )
                            return
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        os.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastTime >= PROGRESS_INTERVAL_MS) {
                            val instantSpeed = ((downloaded - lastBytes).coerceAtLeast(0L) * 1000L) /
                                (now - lastTime).coerceAtLeast(1L)
                            smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed
                            else ((smoothedSpeed * 6L + instantSpeed * 4L) / 10L)
                            lastBytes = downloaded
                            lastTime = now
                            repository.updateProgress(
                                id = entity.id,
                                status = DownloadStatus.DOWNLOADING,
                                downloadedBytes = downloaded,
                                totalBytes = maxOf(totalBytes, downloaded),
                                speedBytesPerSec = smoothedSpeed,
                                localUri = null,
                                localFilePath = null
                            )
                        }
                    }
                }
                os.flush()
            }

            // Download is 100% finished -> now create and populate the real destination file
            val target = createTargetOutput(entity.fileName, entity.format, settings)
            val writtenBytes = FileInputStream(tempFile).use { inp ->
                BufferedOutputStream(target.outputStream, IO_BUFFER_SIZE).use { out ->
                    val copied = inp.copyTo(out, bufferSize = IO_BUFFER_SIZE)
                    out.flush()
                    copied
                }
            }
            finalizeMediaStoreIfNeeded(target.uri)
            tempFile.delete()

            repository.updateProgress(
                id = entity.id,
                status = DownloadStatus.COMPLETED,
                downloadedBytes = writtenBytes,
                totalBytes = maxOf(writtenBytes, totalBytes),
                speedBytesPerSec = 0L,
                localUri = target.uri.toString(),
                localFilePath = target.filePath
            )
            if (settings.enableNotifications) {
                showCompletionNotification(entity.id.toInt(), entity.fileName)
            }
        }
    }

    private fun probeRangeSupportAndSize(url: String, referer: String?): Long? {
        return runCatching {
            analyzer.executeGetWithFallback(url, referer, mapOf("Range" to "bytes=0-0")).use { resp ->
                if (resp.code != 206) return@use null
                val contentRange = resp.header("Content-Range") ?: return@use null
                contentRange.substringAfterLast("/").trim().toLongOrNull()?.takeIf { it > 0L }
            }
        }.getOrNull()
    }

    /**
     * Multi-connection HTTP Range downloader (8 parallel workers with 64 KB buffers)
     * that maximizes throughput over high-latency or per-connection-throttled CDNs.
     */
    private suspend fun runDirectParallelRangeDownload(
        entity: DownloadEntity,
        totalBytes: Long,
        settings: GlassSettings
    ): Boolean {
        val workers = when {
            totalBytes >= 40L * 1024L * 1024L -> DIRECT_PARALLEL_CONNECTIONS
            totalBytes >= 12L * 1024L * 1024L -> 6
            else -> 4
        }
        val chunkSize = (totalBytes + workers - 1L) / workers
        val tmpDir = File(context.cacheDir, "direct_chunks_${entity.id}").apply {
            deleteRecursively()
            mkdirs()
        }
        val chunkFiles = (0 until workers).map { File(tmpDir, "part_$it.bin") }
        val totalDownloaded = AtomicLong(0L)

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = 0L,
            totalBytes = totalBytes,
            speedBytesPerSec = 0L
        )

        var lastBytes = 0L
        var lastTime = System.currentTimeMillis()
        var smoothedSpeed = 0L

        val tickerJob = scope.launch {
            while (isActive) {
                delay(PROGRESS_INTERVAL_MS)
                val now = System.currentTimeMillis()
                val cur = totalDownloaded.get()
                val instantSpeed = ((cur - lastBytes).coerceAtLeast(0L) * 1000L) /
                    (now - lastTime).coerceAtLeast(1L)
                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed
                else ((smoothedSpeed * 6L + instantSpeed * 4L) / 10L)
                lastBytes = cur
                lastTime = now
                repository.updateProgress(
                    id = entity.id,
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = cur.coerceAtMost(totalBytes),
                    totalBytes = totalBytes,
                    speedBytesPerSec = smoothedSpeed
                )
            }
        }

        try {
            coroutineScope {
                val jobs = (0 until workers).map { idx ->
                    val start = idx * chunkSize
                    val end = minOf(totalBytes - 1L, start + chunkSize - 1L)
                    async(Dispatchers.IO) {
                        if (start > end) return@async true
                        val partFile = chunkFiles[idx]
                        var attempts = 0
                        var done = false
                        while (attempts < 3 && !done) {
                            if (!isActive || pauseRequested.contains(entity.id) || cancelRequested.contains(entity.id)) {
                                throw CancellationException("Paused or cancelled")
                            }
                            attempts++
                            val already = if (partFile.exists()) partFile.length() else 0L
                            val reqStart = start + already
                            if (reqStart > end) {
                                done = true
                                break
                            }
                            val result = runCatching {
                                analyzer.executeGetWithFallback(
                                    entity.sourceUrl,
                                    entity.pageUrl,
                                    mapOf("Range" to "bytes=$reqStart-$end")
                                ).use { resp ->
                                    if (resp.code != 206 && !(idx == 0 && resp.isSuccessful)) {
                                        error("Range rejected: HTTP ${resp.code}")
                                    }
                                    val body = resp.body ?: error("Empty chunk body")
                                    BufferedOutputStream(FileOutputStream(partFile, already > 0L), IO_BUFFER_SIZE).use { out ->
                                        val buf = ByteArray(IO_BUFFER_SIZE)
                                        body.byteStream().use { inp ->
                                            while (true) {
                                                if (!isActive || pauseRequested.contains(entity.id) || cancelRequested.contains(entity.id)) {
                                                    throw CancellationException("Paused or cancelled")
                                                }
                                                val read = inp.read(buf)
                                                if (read == -1) break
                                                out.write(buf, 0, read)
                                                totalDownloaded.addAndGet(read.toLong())
                                            }
                                        }
                                        out.flush()
                                    }
                                }
                            }
                            if (result.isSuccess) {
                                done = true
                            } else if (result.exceptionOrNull() is CancellationException) {
                                throw result.exceptionOrNull()!!
                            } else if (attempts < 3) {
                                delay(300L * attempts)
                            }
                        }
                        done
                    }
                }
                val results = jobs.awaitAll()
                if (!results.all { it }) {
                    tmpDir.deleteRecursively()
                    return@coroutineScope false
                }
                true
            }
        } catch (ce: CancellationException) {
            val cancelled = cancelRequested.remove(entity.id)
            pauseRequested.remove(entity.id)
            tmpDir.deleteRecursively()
            repository.updateProgress(
                id = entity.id,
                status = if (cancelled) DownloadStatus.CANCELLED else DownloadStatus.PAUSED,
                downloadedBytes = 0L,
                totalBytes = totalBytes,
                speedBytesPerSec = 0L
            )
            throw ce
        } finally {
            tickerJob.cancel()
        }

        // Merge chunks sequentially into final destination with 64 KB buffer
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
        tmpDir.deleteRecursively()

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

    private suspend fun runHlsDownload(
        entity: DownloadEntity,
        settings: GlassSettings
    ) {
        val videoPlaylist = analyzer.fetchHlsMediaPlaylist(
            playlistUrl = entity.sourceUrl,
            referer = entity.pageUrl,
            explicitAudioUrl = entity.audioUrl
        )
        if (videoPlaylist.hasUnsupportedDrm) {
            error("این ویدیو دارای قفل DRM است و امکان دانلود آن وجود ندارد")
        }
        if (videoPlaylist.segments.isEmpty()) {
            error("لیست پخش HLS خالی است یا توسط سرور مسدود شده است")
        }

        // Fetch separate audio playlist when master playlist declares #EXT-X-MEDIA:TYPE=AUDIO
        val audioPlaylist = videoPlaylist.audioPlaylistUrl?.let { audioUrl ->
            runCatching {
                analyzer.fetchHlsMediaPlaylist(audioUrl, entity.pageUrl)
            }.getOrNull()?.takeIf { !it.hasUnsupportedDrm && it.segments.isNotEmpty() }
        }

        val tmpDir = File(context.cacheDir, "hls_tmp_${entity.id}").apply { mkdirs() }
        val videoExt = if (videoPlaylist.isFmp4) "mp4" else "ts"
        val videoTmpFile = File(tmpDir, "video_raw.$videoExt")
        val audioExt = when {
            audioPlaylist == null -> "mp4"
            audioPlaylist.isFmp4 -> "mp4"
            audioPlaylist.segments.firstOrNull()?.url?.substringBefore('?')?.endsWith(".aac", ignoreCase = true) == true -> "aac"
            else -> "ts"
        }
        val audioTmpFile = if (audioPlaylist != null) File(tmpDir, "audio_raw.$audioExt") else null
        val muxedTmpFile = File(tmpDir, "muxed_output.mp4")

        val totalSteps = videoPlaylist.segments.size + (audioPlaylist?.segments?.size ?: 0)
        val resumeIndex = entity.hlsSegmentIndex.coerceIn(0, videoPlaylist.segments.size)
        val canResume = resumeIndex > 0 && videoTmpFile.exists() && videoTmpFile.length() > 0L
        val startVideoIndex = if (canResume) resumeIndex else 0

        val estimatedTotal = entity.totalBytes.takeIf { it > 0L } ?: (totalSteps * 380_000L)
        val liveDownloaded = AtomicLong(if (canResume) videoTmpFile.length() else 0L)
        var lastBytes = liveDownloaded.get()
        var lastTime = System.currentTimeMillis()
        var smoothedSpeed = 0L
        val keyCache = ConcurrentHashMap<String, ByteArray>()
        val batchSize = if (settings.turboDownloadEnabled) HLS_PARALLEL_BATCH_TURBO else HLS_PARALLEL_BATCH_STANDARD

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = liveDownloaded.get(),
            totalBytes = estimatedTotal,
            speedBytesPerSec = 0L,
            hlsSegmentIndex = startVideoIndex
        )

        // 1) Download video segments in parallel batches (10 concurrent segments in Turbo mode)
        BufferedOutputStream(FileOutputStream(videoTmpFile, canResume), IO_BUFFER_SIZE).use { os ->
            if (!canResume && videoPlaylist.initSegment != null) {
                val initBytes = fetchSegmentBytesWithRetry(
                    seg = videoPlaylist.initSegment,
                    referer = entity.pageUrl,
                    keyCache = keyCache
                )
                os.write(initBytes)
                liveDownloaded.addAndGet(initBytes.size.toLong())
            }

            var batchStart = startVideoIndex
            while (batchStart < videoPlaylist.segments.size) {
                if (!scope.isActive || pauseRequested.contains(entity.id) || cancelRequested.contains(entity.id)) {
                    os.flush()
                    val cancelled = cancelRequested.remove(entity.id)
                    pauseRequested.remove(entity.id)
                    if (cancelled) tmpDir.deleteRecursively()
                    repository.updateProgress(
                        id = entity.id,
                        status = if (cancelled) DownloadStatus.CANCELLED else DownloadStatus.PAUSED,
                        downloadedBytes = liveDownloaded.get(),
                        totalBytes = maxOf(estimatedTotal, liveDownloaded.get()),
                        speedBytesPerSec = 0L,
                        hlsSegmentIndex = batchStart
                    )
                    return
                }

                val batchEnd = minOf(batchStart + batchSize, videoPlaylist.segments.size)
                val segBatch = coroutineScope {
                    (batchStart until batchEnd).map { segIdx ->
                        async(Dispatchers.IO) {
                            val bytes = fetchSegmentBytesWithRetry(
                                seg = videoPlaylist.segments[segIdx],
                                referer = entity.pageUrl,
                                keyCache = keyCache
                            )
                            liveDownloaded.addAndGet(bytes.size.toLong())
                            bytes
                        }
                    }.awaitAll()
                }
                for (segBytes in segBatch) {
                    os.write(segBytes)
                }

                val now = System.currentTimeMillis()
                val cur = liveDownloaded.get()
                val instantSpeed = ((cur - lastBytes).coerceAtLeast(0L) * 1000L) /
                    (now - lastTime).coerceAtLeast(1L)
                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed
                else ((smoothedSpeed * 6L + instantSpeed * 4L) / 10L)
                lastBytes = cur
                lastTime = now
                batchStart = batchEnd

                val dynamicTotal = maxOf(
                    cur,
                    ((cur.toDouble() / batchStart.coerceAtLeast(1)) * totalSteps).toLong()
                )
                repository.updateProgress(
                    id = entity.id,
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = cur,
                    totalBytes = dynamicTotal,
                    speedBytesPerSec = smoothedSpeed,
                    hlsSegmentIndex = batchStart
                )
            }
            os.flush()
        }

        // 2) Download separate audio track segments in parallel batches when present.
        // Never silently swallow audio failures into a mute video.
        if (audioPlaylist != null && audioTmpFile != null) {
            BufferedOutputStream(FileOutputStream(audioTmpFile, false), IO_BUFFER_SIZE).use { aos ->
                if (audioPlaylist.initSegment != null) {
                    val initBytes = fetchSegmentBytesWithRetry(
                        seg = audioPlaylist.initSegment,
                        referer = entity.pageUrl,
                        keyCache = keyCache
                    )
                    aos.write(initBytes)
                    liveDownloaded.addAndGet(initBytes.size.toLong())
                }
                var aStart = 0
                while (aStart < audioPlaylist.segments.size) {
                    if (!scope.isActive || pauseRequested.contains(entity.id) || cancelRequested.contains(entity.id)) {
                        aos.flush()
                        val cancelled = cancelRequested.remove(entity.id)
                        pauseRequested.remove(entity.id)
                        if (cancelled) tmpDir.deleteRecursively()
                        repository.updateProgress(
                            id = entity.id,
                            status = if (cancelled) DownloadStatus.CANCELLED else DownloadStatus.PAUSED,
                            downloadedBytes = liveDownloaded.get(),
                            totalBytes = maxOf(estimatedTotal, liveDownloaded.get()),
                            speedBytesPerSec = 0L,
                            hlsSegmentIndex = videoPlaylist.segments.size
                        )
                        return
                    }
                    val aEnd = minOf(aStart + batchSize, audioPlaylist.segments.size)
                    val aBatch = coroutineScope {
                        (aStart until aEnd).map { aIdx ->
                            async(Dispatchers.IO) {
                                val bytes = fetchSegmentBytesWithRetry(
                                    seg = audioPlaylist.segments[aIdx],
                                    referer = entity.pageUrl,
                                    keyCache = keyCache
                                )
                                liveDownloaded.addAndGet(bytes.size.toLong())
                                bytes
                            }
                        }.awaitAll()
                    }
                    for (aBytes in aBatch) {
                        aos.write(aBytes)
                    }
                    aStart = aEnd

                    val now = System.currentTimeMillis()
                    val cur = liveDownloaded.get()
                    if (now - lastTime >= PROGRESS_INTERVAL_MS || aStart >= audioPlaylist.segments.size) {
                        val instantSpeed = ((cur - lastBytes).coerceAtLeast(0L) * 1000L) /
                            (now - lastTime).coerceAtLeast(1L)
                        smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed
                        else ((smoothedSpeed * 6L + instantSpeed * 4L) / 10L)
                        lastBytes = cur
                        lastTime = now
                        val doneSteps = videoPlaylist.segments.size + aStart
                        val dynamicTotal = maxOf(
                            cur,
                            ((cur.toDouble() / doneSteps.coerceAtLeast(1)) * totalSteps).toLong()
                        )
                        repository.updateProgress(
                            id = entity.id,
                            status = DownloadStatus.DOWNLOADING,
                            downloadedBytes = cur,
                            totalBytes = dynamicTotal,
                            speedBytesPerSec = smoothedSpeed,
                            hlsSegmentIndex = videoPlaylist.segments.size
                        )
                    }
                }
                aos.flush()
            }
        }

        // 3) Remux into a universally playable MP4 (or WebM for VP8/VP9) via Android MediaMuxer.
        // Mp4Remuxer guarantees audio is never silently stripped: if muxing fails or drops audio,
        // keep the original `.ts`/audio-bearing container when audio is embedded, or fail cleanly
        // when separate audio could not be merged.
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
        finalizeMediaStoreIfNeeded(target.uri)
        repository.updateOutputMeta(entity.id, finalExt, finalFileName)
        tmpDir.deleteRecursively()

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.COMPLETED,
            downloadedBytes = finalBytes,
            totalBytes = finalBytes,
            speedBytesPerSec = 0L,
            localUri = target.uri.toString(),
            localFilePath = target.filePath,
            hlsSegmentIndex = videoPlaylist.segments.size
        )
        if (settings.enableNotifications) {
            showCompletionNotification(entity.id.toInt(), finalFileName)
        }
    }

    private suspend fun fetchSegmentBytesWithRetry(
        seg: VideoAnalyzer.HlsSegmentSpec,
        referer: String?,
        keyCache: MutableMap<String, ByteArray>
    ): ByteArray {
        val extraHeaders = if (seg.rangeLength != null) {
            val start = seg.rangeOffset ?: 0L
            val end = start + seg.rangeLength - 1L
            mapOf("Range" to "bytes=$start-$end")
        } else emptyMap()

        var lastError: Throwable? = null
        val delays = longArrayOf(400L, 900L, 1600L)
        for (attempt in 0..delays.size) {
            try {
                val rawBytes = analyzer.executeGetWithFallback(seg.url, referer, extraHeaders).use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("خطای دریافت بخش: HTTP ${resp.code}")
                    }
                    resp.body?.bytes() ?: ByteArray(0)
                }
                val keySpec = seg.key
                return if (keySpec != null && keySpec.method == "AES-128" && !keySpec.uri.isNullOrBlank()) {
                    decryptAes128(rawBytes, keySpec, seg.mediaSequence, referer, keyCache)
                } else {
                    rawBytes
                }
            } catch (e: Throwable) {
                lastError = e
                if (attempt < delays.size) delay(delays[attempt])
            }
        }
        throw lastError ?: IllegalStateException("خطا در دریافت بخش ویدیو")
    }

    private fun decryptAes128(
        data: ByteArray,
        keySpec: VideoAnalyzer.HlsEncryptionKey,
        sequence: Long,
        referer: String?,
        keyCache: MutableMap<String, ByteArray>
    ): ByteArray {
        val keyUri = keySpec.uri ?: return data
        val keyBytes = keyCache.getOrPut(keyUri) {
            analyzer.executeGetWithFallback(keyUri, referer).use { resp ->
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

    private fun openExistingForAppend(uri: Uri?, filePath: String?): OutputTarget? {
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            if (file.exists()) {
                return runCatching {
                    OutputTarget(Uri.fromFile(file), file.absolutePath, FileOutputStream(file, true))
                }.getOrNull()
            }
        }
        if (uri != null) {
            return runCatching {
                val os = context.contentResolver.openOutputStream(uri, "wa") ?: return@runCatching null
                OutputTarget(uri, null, os)
            }.getOrNull()
        }
        return null
    }

    private fun createTargetOutput(
        fileName: String,
        extension: String,
        settings: GlassSettings
    ): OutputTarget {
        val mime = when (extension.lowercase()) {
            "ts" -> "video/mp2t"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "video/mp4"
        }
        val subfolder = settings.subfolderName.trim().ifBlank { "idowanloder" }

        // 1) Custom SAF folder selected by user
        if (settings.saveLocationMode == SaveLocationMode.CUSTOM_SAF &&
            !settings.customFolderUri.isNullOrBlank()
        ) {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(settings.customFolderUri))
                ?: error("دسترسی به پوشه انتخابی معتبر نیست")
            val dir = rootDoc.findFile(subfolder) ?: rootDoc.createDirectory(subfolder) ?: rootDoc
            val fileDoc = dir.createFile(mime, fileName)
                ?: error("امکان ایجاد فایل در پوشه انتخابی وجود ندارد")
            val os = context.contentResolver.openOutputStream(fileDoc.uri, "w")
                ?: error("خطا در باز کردن فایل خروجی")
            return OutputTarget(fileDoc.uri, null, os)
        }

        // 2) Public Downloads/Movies via MediaStore on Android 10+ (Scoped Storage & Play compliant!)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val isMovies = settings.saveLocationMode == SaveLocationMode.MOVIES
            val collection = if (isMovies) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relBase = if (isMovies) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$relBase/$subfolder")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val inserted = context.contentResolver.insert(collection, values)
            if (inserted != null) {
                val os = context.contentResolver.openOutputStream(inserted, "w")
                if (os != null) return OutputTarget(inserted, null, os)
            }
        }

        // 3) Fallback app-specific external dir
        val baseDir = context.getExternalFilesDir(
            if (settings.saveLocationMode == SaveLocationMode.MOVIES) {
                Environment.DIRECTORY_MOVIES
            } else {
                Environment.DIRECTORY_DOWNLOADS
            }
        ) ?: context.filesDir
        val targetDir = File(baseDir, subfolder).apply { mkdirs() }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                channelId,
                "دانلودهای idowanloder",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "اعلان وضعیت دانلود ویدیوها"
            }
            mgr.createNotificationChannel(channel)
        }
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

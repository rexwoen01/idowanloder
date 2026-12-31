package com.example.data.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Extracts a representative initial video frame from a completed local video
 * file or SAF/MediaStore URI and persists it as a compact JPEG cover image
 * under `filesDir/video_thumbs/`.
 */
object VideoThumbnailGenerator {
    private const val TAG = "VideoThumbGen"
    private const val THUMBS_DIR = "video_thumbs"
    private const val MAX_DIM_PX = 480
    private const val JPEG_QUALITY = 84

    fun thumbsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, THUMBS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun videoThumbFile(context: Context, downloadId: Long): File =
        File(thumbsDir(context), "vid_$downloadId.jpg")

    fun admThumbFile(context: Context, admId: Long): File =
        File(thumbsDir(context), "adm_$admId.jpg")

    fun deleteVideoThumb(context: Context, downloadId: Long) {
        runCatching {
            val f = videoThumbFile(context, downloadId)
            if (f.exists()) f.delete()
        }
    }

    fun deleteAdmThumb(context: Context, admId: Long) {
        runCatching {
            val f = admThumbFile(context, admId)
            if (f.exists()) f.delete()
        }
    }

    fun clearAllVideoThumbs(context: Context) {
        runCatching {
            thumbsDir(context).listFiles()
                ?.filter { it.name.startsWith("vid_") }
                ?.forEach { it.delete() }
        }
    }

    fun clearAllAdmThumbs(context: Context) {
        runCatching {
            thumbsDir(context).listFiles()
                ?.filter { it.name.startsWith("adm_") }
                ?.forEach { it.delete() }
        }
    }

    /**
     * Extracts a cover frame from [uriString] (supports `content://`, `file://`, or plain path)
     * and writes it atomically to [outputFile]. Returns `file://` URI string on success, or null.
     */
    fun generateFromUriOrPath(
        context: Context,
        uriString: String,
        outputFile: File
    ): String? {
        if (uriString.isBlank()) return null
        val appContext = context.applicationContext
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        return try {
            val bound = bindDataSource(appContext, retriever, uriString)
            if (!bound) return null

            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L

            val candidateTimesUs = buildCandidateTimesUs(durationMs)
            var fallbackFrame: Bitmap? = null

            for (timeUs in candidateTimesUs) {
                val candidate = runCatching {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                }.getOrNull() ?: continue

                if (fallbackFrame == null) {
                    fallbackFrame = candidate
                }
                if (!isMostlyBlack(candidate)) {
                    frame = candidate
                    if (fallbackFrame !== candidate) {
                        fallbackFrame.recycle()
                        fallbackFrame = null
                    }
                    break
                } else if (fallbackFrame !== candidate) {
                    candidate.recycle()
                }
            }

            if (frame == null) {
                frame = fallbackFrame ?: runCatching {
                    retriever.frameAtTime
                }.getOrNull()
                fallbackFrame = null
            }

            val chosen = frame ?: return null
            val scaled = scaleDownIfNeeded(chosen, MAX_DIM_PX)
            if (scaled !== chosen) {
                chosen.recycle()
                frame = scaled
            }

            val parent = outputFile.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val tmpFile = File(parent ?: appContext.filesDir, "${outputFile.name}.tmp")
            FileOutputStream(tmpFile).use { fos ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)) {
                    return null
                }
                fos.flush()
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tmpFile.renameTo(outputFile)) {
                tmpFile.copyTo(outputFile, overwrite = true)
                tmpFile.delete()
            }
            Uri.fromFile(outputFile).toString()
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to extract video cover for $uriString: ${e.message}")
            null
        } finally {
            runCatching { frame?.recycle() }
            runCatching { retriever.release() }
        }
    }

    private fun bindDataSource(
        context: Context,
        retriever: MediaMetadataRetriever,
        uriString: String
    ): Boolean {
        return try {
            val parsed = Uri.parse(uriString)
            when (parsed.scheme?.lowercase()) {
                "content" -> {
                    retriever.setDataSource(context, parsed)
                    true
                }
                "file" -> {
                    val path = parsed.path ?: return false
                    if (!File(path).exists()) return false
                    retriever.setDataSource(path)
                    true
                }
                null, "" -> {
                    val file = File(uriString)
                    if (!file.exists()) return false
                    retriever.setDataSource(file.absolutePath)
                    true
                }
                else -> {
                    retriever.setDataSource(context, parsed)
                    true
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "bindDataSource failed for $uriString: ${e.message}")
            false
        }
    }

    private fun buildCandidateTimesUs(durationMs: Long): List<Long> {
        val list = ArrayList<Long>(5)
        if (durationMs > 2500L) {
            list.add(1_000_000L)
            list.add(500_000L)
            list.add((durationMs * 100L).coerceAtMost(3_000_000L))
            list.add(250_000L)
            list.add(0L)
        } else if (durationMs > 800L) {
            list.add(400_000L)
            list.add((durationMs * 250L))
            list.add(0L)
        } else if (durationMs > 150L) {
            list.add((durationMs * 500L))
            list.add(0L)
        } else {
            list.add(0L)
        }
        return list.distinct()
    }

    private fun isMostlyBlack(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        val stepX = max(1, w / 8)
        val stepY = max(1, h / 8)
        var samples = 0
        var bright = 0
        var y = stepY / 2
        while (y < h) {
            var x = stepX / 2
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                val lum = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                if (lum > 18) bright++
                samples++
                x += stepX
            }
            y += stepY
        }
        return samples > 0 && bright.toFloat() / samples < 0.08f
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val largest = max(w, h)
        if (largest <= maxDim || w <= 0 || h <= 0) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = max(1, (w * ratio).roundToInt())
        val targetH = max(1, (h * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}

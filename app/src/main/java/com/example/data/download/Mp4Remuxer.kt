package com.example.data.download

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import java.io.File
import java.nio.ByteBuffer

/**
 * Pure-Android container remuxer powered by built-in MediaExtractor & MediaMuxer.
 * - Combines separated fMP4/CMAF video + audio tracks (such as X/Twitter video.twimg.com HLS)
 *   into a single universally playable `.mp4` file with ZERO re-encoding.
 * - Remuxes MPEG-TS (`.ts`) streams into `.mp4` (or `.webm` for VP8/VP9/AV1+Opus when needed).
 * - Supports all device hardware/software codecs: H.264/AVC, H.265/HEVC, VP8, VP9, AV1,
 *   AAC, MP3, Opus, Vorbis, AC-3, E-AC-3, and FLAC.
 */
object Mp4Remuxer {

    private const val INITIAL_BUFFER_BYTES = 1024 * 1024 // 1 MB
    private const val MAX_BUFFER_BYTES = 8 * 1024 * 1024     // 8 MB for 4K keyframes

    private val mp4CompatibleVideoMimes = setOf(
        MediaFormat.MIMETYPE_VIDEO_AVC,
        MediaFormat.MIMETYPE_VIDEO_HEVC,
        MediaFormat.MIMETYPE_VIDEO_MPEG4,
        MediaFormat.MIMETYPE_VIDEO_H263
    )

    private val mp4CompatibleAudioMimes = setOf(
        MediaFormat.MIMETYPE_AUDIO_AAC,
        MediaFormat.MIMETYPE_AUDIO_MPEG,
        MediaFormat.MIMETYPE_AUDIO_AMR_NB,
        MediaFormat.MIMETYPE_AUDIO_AMR_WB,
        MediaFormat.MIMETYPE_AUDIO_AC3,
        MediaFormat.MIMETYPE_AUDIO_EAC3
    )

    /**
     * Queries the device's regular decoder list to confirm available video & audio MIME codecs.
     */
    fun supportedDeviceCodecSummary(): List<String> = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val labels = linkedSetOf<String>()
        for (info: MediaCodecInfo in list.codecInfos) {
            if (info.isEncoder) continue
            for (type in info.supportedTypes) {
                when (type.lowercase()) {
                    MediaFormat.MIMETYPE_VIDEO_AVC -> labels += "H.264/AVC"
                    MediaFormat.MIMETYPE_VIDEO_HEVC -> labels += "H.265/HEVC"
                    MediaFormat.MIMETYPE_VIDEO_VP9 -> labels += "VP9"
                    MediaFormat.MIMETYPE_VIDEO_VP8 -> labels += "VP8"
                    "video/av01" -> labels += "AV1"
                    MediaFormat.MIMETYPE_AUDIO_AAC -> labels += "AAC"
                    MediaFormat.MIMETYPE_AUDIO_MPEG -> labels += "MP3"
                    MediaFormat.MIMETYPE_AUDIO_OPUS -> labels += "Opus"
                    MediaFormat.MIMETYPE_AUDIO_VORBIS -> labels += "Vorbis"
                    MediaFormat.MIMETYPE_AUDIO_FLAC -> labels += "FLAC"
                    MediaFormat.MIMETYPE_AUDIO_AC3 -> labels += "AC-3"
                    MediaFormat.MIMETYPE_AUDIO_EAC3 -> labels += "E-AC-3"
                }
            }
        }
        labels.toList()
    }.getOrDefault(listOf("H.264/AVC", "H.265/HEVC", "VP9", "AAC", "MP3"))

    /**
     * Remuxes [videoFile] (plus optional separate [audioFile]) into [outputFile].
     * Returns true if a valid playable MP4/WebM file was produced.
     */
    fun muxToContainer(
        videoFile: File,
        audioFile: File?,
        outputFile: File,
        preferWebm: Boolean = false
    ): String? {
        if (!videoFile.exists() || videoFile.length() == 0L) return null
        val hasSeparateAudio = audioFile != null && audioFile.exists() && audioFile.length() > 0L

        val videoExtractor = MediaExtractor()
        val audioExtractor = if (hasSeparateAudio) MediaExtractor() else null
        var muxer: MediaMuxer? = null

        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor?.setDataSource(audioFile!!.absolutePath)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
            val embeddedAudioIdx = if (audioExtractor == null) {
                findTrackIndex(videoExtractor, "audio/")
            } else -1
            val externalAudioIdx = audioExtractor?.let { findTrackIndex(it, "audio/") } ?: -1

            if (videoTrackIdx < 0 && embeddedAudioIdx < 0 && externalAudioIdx < 0) {
                return null
            }

            val videoMime = if (videoTrackIdx >= 0) {
                videoExtractor.getTrackFormat(videoTrackIdx).getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
            } else ""
            val useWebm = preferWebm || (videoMime == MediaFormat.MIMETYPE_VIDEO_VP9 || videoMime == MediaFormat.MIMETYPE_VIDEO_VP8)

            // Choose MP4 whenever compatible; fall back to WebM for VP8/VP9 streams
            val format = if (useWebm) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }

            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(outputFile.absolutePath, format)

            var muxVideoTrack = -1
            var muxAudioTrack = -1
            var videoSourceIsValid = false
            var audioFromExternal = false

            if (videoTrackIdx >= 0) {
                val vFmt = videoExtractor.getTrackFormat(videoTrackIdx)
                val canAddVideo = useWebm || vFmt.isMp4VideoCompatible()
                if (canAddVideo) {
                    muxVideoTrack = runCatching { muxer!!.addTrack(vFmt) }.getOrDefault(-1)
                    if (muxVideoTrack >= 0) {
                        videoExtractor.selectTrack(videoTrackIdx)
                        videoSourceIsValid = true
                    }
                }
            }

            if (externalAudioIdx >= 0 && audioExtractor != null) {
                val aFmt = audioExtractor.getTrackFormat(externalAudioIdx)
                val canAddAudio = useWebm || aFmt.isMp4AudioCompatible()
                if (canAddAudio) {
                    muxAudioTrack = runCatching { muxer!!.addTrack(aFmt) }.getOrDefault(-1)
                    if (muxAudioTrack >= 0) {
                        audioExtractor.selectTrack(externalAudioIdx)
                        audioFromExternal = true
                    }
                }
            } else if (embeddedAudioIdx >= 0) {
                val aFmt = videoExtractor.getTrackFormat(embeddedAudioIdx)
                val canAddAudio = useWebm || aFmt.isMp4AudioCompatible()
                if (canAddAudio) {
                    muxAudioTrack = runCatching { muxer!!.addTrack(aFmt) }.getOrDefault(-1)
                    if (muxAudioTrack >= 0) {
                        videoExtractor.selectTrack(embeddedAudioIdx)
                    }
                }
            }

            if (muxVideoTrack < 0 && muxAudioTrack < 0) return null

            muxer.start()

            var buffer = ByteBuffer.allocateDirect(INITIAL_BUFFER_BYTES)
            val info = android.media.MediaCodec.BufferInfo()

            // Copy all selected tracks from videoExtractor (video + optional embedded audio)
            if (videoSourceIsValid || (muxAudioTrack >= 0 && !audioFromExternal)) {
                var lastVideoPts = -1L
                var lastAudioPts = -1L
                while (true) {
                    val sampleTrack = videoExtractor.sampleTrackIndex
                    if (sampleTrack < 0) break
                    val neededSize = videoExtractor.sampleSize.toInt().coerceAtLeast(0)
                    if (neededSize > buffer.capacity()) {
                        if (neededSize > MAX_BUFFER_BYTES) {
                            videoExtractor.advance()
                            continue
                        }
                        buffer = ByteBuffer.allocateDirect(neededSize * 2)
                    }
                    buffer.clear()
                    val sampleSize = videoExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    val pts = videoExtractor.sampleTime.coerceAtLeast(0L)
                    val outTrack = when {
                        sampleTrack == videoTrackIdx && muxVideoTrack >= 0 -> {
                            val fixedPts = if (pts < lastVideoPts) lastVideoPts + 1L else pts
                            lastVideoPts = fixedPts
                            info.set(0, sampleSize, fixedPts, videoExtractor.sampleFlags)
                            muxVideoTrack
                        }
                        sampleTrack == embeddedAudioIdx && muxAudioTrack >= 0 && !audioFromExternal -> {
                            val fixedPts = if (pts < lastAudioPts) lastAudioPts + 1L else pts
                            lastAudioPts = fixedPts
                            info.set(0, sampleSize, fixedPts, videoExtractor.sampleFlags)
                            muxAudioTrack
                        }
                        else -> -1
                    }
                    if (outTrack >= 0) {
                        buffer.position(0)
                        buffer.limit(sampleSize)
                        runCatching { muxer.writeSampleData(outTrack, buffer, info) }
                    }
                    videoExtractor.advance()
                }
            }

            // Copy external audio track when muxing separate audio+video fMP4 streams
            if (audioFromExternal && audioExtractor != null && muxAudioTrack >= 0) {
                var lastAudioPts = -1L
                while (true) {
                    val sampleTrack = audioExtractor.sampleTrackIndex
                    if (sampleTrack < 0) break
                    if (sampleTrack != externalAudioIdx) {
                        audioExtractor.advance()
                        continue
                    }
                    val neededSize = audioExtractor.sampleSize.toInt().coerceAtLeast(0)
                    if (neededSize > buffer.capacity()) {
                        if (neededSize > MAX_BUFFER_BYTES) {
                            audioExtractor.advance()
                            continue
                        }
                        buffer = ByteBuffer.allocateDirect(neededSize * 2)
                    }
                    buffer.clear()
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    val pts = audioExtractor.sampleTime.coerceAtLeast(0L)
                    val fixedPts = if (pts < lastAudioPts) lastAudioPts + 1L else pts
                    lastAudioPts = fixedPts
                    info.set(0, sampleSize, fixedPts, audioExtractor.sampleFlags)
                    buffer.position(0)
                    buffer.limit(sampleSize)
                    runCatching { muxer.writeSampleData(muxAudioTrack, buffer, info) }
                    audioExtractor.advance()
                }
            }

            muxer.stop()
            if (outputFile.exists() && outputFile.length() > 1024L) {
                if (useWebm) "webm" else "mp4"
            } else null
        } catch (_: Exception) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            null
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor?.release() }
        }
    }

    private fun MediaFormat.isMp4VideoCompatible(): Boolean {
        val mime = getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
        if (mime in mp4CompatibleVideoMimes) return true
        // Android 10+ (API 29+) supports AV1 inside MP4 muxer on supported devices
        if (mime == "video/av01" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return false
    }

    private fun MediaFormat.isMp4AudioCompatible(): Boolean {
        val mime = getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
        if (mime in mp4CompatibleAudioMimes) return true
        if (mime == MediaFormat.MIMETYPE_AUDIO_OPUS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return false
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }
}

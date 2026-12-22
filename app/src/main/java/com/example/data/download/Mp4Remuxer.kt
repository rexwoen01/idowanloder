package com.example.data.download

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import java.io.File
import java.nio.ByteBuffer

/**
 * Pure-Android container remuxer powered by built-in MediaExtractor & MediaMuxer.
 * - Combines separated fMP4/CMAF video + audio tracks (such as X/Twitter video.twimg.com HLS)
 *   into a single universally playable `.mp4` file with ZERO re-encoding.
 * - Remuxes MPEG-TS (`.ts`) streams into `.mp4` (or `.webm` for VP8/VP9/AV1+Opus when needed).
 * - Guarantees audio tracks are never silently stripped: if the source contained audio and
 *   zero audio samples could be muxed into the output container, returns `null` so the caller
 *   preserves the original audio-bearing file.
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
     * Returns true if [file] contains a playable audio track.
     */
    fun hasAudioTrack(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val extractor = MediaExtractor()
        val foundViaExtractor = runCatching {
            extractor.setDataSource(file.absolutePath)
            findTrackIndex(extractor, "audio/") >= 0
        }.getOrDefault(false)
        runCatching { extractor.release() }
        if (foundViaExtractor) return true

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                .equals("yes", ignoreCase = true)
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Remuxes [videoFile] (plus optional separate [audioFile]) into [outputFile].
     * Returns the chosen container extension (`"mp4"` or `"webm"`) if valid, or `null` on failure
     * or when a source audio track could not be preserved.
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
            if (audioExtractor != null) {
                runCatching { audioExtractor.setDataSource(audioFile!!.absolutePath) }
            }

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
            val embeddedAudioIdx = findTrackIndex(videoExtractor, "audio/")
            val externalAudioIdx = audioExtractor?.let {
                runCatching { findTrackIndex(it, "audio/") }.getOrDefault(-1)
            } ?: -1

            if (videoTrackIdx < 0 && embeddedAudioIdx < 0 && externalAudioIdx < 0) {
                return null
            }

            val videoMime = if (videoTrackIdx >= 0) {
                videoExtractor.getTrackFormat(videoTrackIdx).getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
            } else ""
            val audioMimeForChoice = when {
                externalAudioIdx >= 0 && audioExtractor != null ->
                    audioExtractor.getTrackFormat(externalAudioIdx).getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
                embeddedAudioIdx >= 0 ->
                    videoExtractor.getTrackFormat(embeddedAudioIdx).getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
                else -> ""
            }

            val needsWebmForVideo = videoMime == MediaFormat.MIMETYPE_VIDEO_VP9 ||
                videoMime == MediaFormat.MIMETYPE_VIDEO_VP8
            val needsWebmForAudio = (audioMimeForChoice == MediaFormat.MIMETYPE_AUDIO_VORBIS) ||
                (audioMimeForChoice == MediaFormat.MIMETYPE_AUDIO_OPUS && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
            val useWebm = preferWebm || needsWebmForVideo || (needsWebmForAudio && (videoTrackIdx < 0 || needsWebmForVideo))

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
            var useEmbeddedAudio = false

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

            // Prefer external separate audio track if valid; otherwise fall back to embedded audio track!
            if (externalAudioIdx >= 0 && audioExtractor != null) {
                val aFmt = audioExtractor.getTrackFormat(externalAudioIdx)
                muxAudioTrack = tryAddAudioTrack(muxer, aFmt, useWebm)
                if (muxAudioTrack >= 0) {
                    audioExtractor.selectTrack(externalAudioIdx)
                    audioFromExternal = true
                }
            }
            if (muxAudioTrack < 0 && embeddedAudioIdx >= 0) {
                val aFmt = videoExtractor.getTrackFormat(embeddedAudioIdx)
                muxAudioTrack = tryAddAudioTrack(muxer, aFmt, useWebm)
                if (muxAudioTrack >= 0) {
                    videoExtractor.selectTrack(embeddedAudioIdx)
                    useEmbeddedAudio = true
                }
            }

            val sourceHadAudio = (externalAudioIdx >= 0 || embeddedAudioIdx >= 0 || hasSeparateAudio)
            if (muxVideoTrack < 0 && muxAudioTrack < 0) return null
            // Never silently strip audio from a file that actually had an audio track
            if (sourceHadAudio && muxVideoTrack >= 0 && muxAudioTrack < 0) {
                return null
            }

            muxer.start()

            var buffer = ByteBuffer.allocateDirect(INITIAL_BUFFER_BYTES)
            val info = MediaCodec.BufferInfo()
            var writtenVideoSamples = 0
            var writtenAudioSamples = 0

            // Copy selected tracks from videoExtractor (video + optional embedded audio)
            if (videoSourceIsValid || useEmbeddedAudio) {
                var firstVideoPts = -1L
                var lastVideoPts = -1L
                var firstAudioPts = -1L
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

                    val rawFlags = videoExtractor.sampleFlags
                    if ((rawFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        videoExtractor.advance()
                        continue
                    }
                    val safeFlags = rawFlags and (MediaCodec.BUFFER_FLAG_KEY_FRAME or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME)
                    val rawPts = videoExtractor.sampleTime.coerceAtLeast(0L)

                    val outTrack = when {
                        sampleTrack == videoTrackIdx && muxVideoTrack >= 0 -> {
                            if (firstVideoPts < 0L) firstVideoPts = rawPts
                            val normPts = (rawPts - firstVideoPts).coerceAtLeast(0L)
                            val fixedPts = if (normPts <= lastVideoPts) lastVideoPts + 1L else normPts
                            lastVideoPts = fixedPts
                            info.set(0, sampleSize, fixedPts, safeFlags)
                            muxVideoTrack
                        }
                        sampleTrack == embeddedAudioIdx && useEmbeddedAudio && muxAudioTrack >= 0 -> {
                            if (firstAudioPts < 0L) firstAudioPts = rawPts
                            val normPts = (rawPts - firstAudioPts).coerceAtLeast(0L)
                            val fixedPts = if (normPts <= lastAudioPts) lastAudioPts + 1L else normPts
                            lastAudioPts = fixedPts
                            info.set(0, sampleSize, fixedPts, safeFlags)
                            muxAudioTrack
                        }
                        else -> -1
                    }
                    if (outTrack >= 0) {
                        buffer.position(0)
                        buffer.limit(sampleSize)
                        val wrote = runCatching { muxer.writeSampleData(outTrack, buffer, info) }.isSuccess
                        if (wrote) {
                            if (outTrack == muxVideoTrack) writtenVideoSamples++
                            else if (outTrack == muxAudioTrack) writtenAudioSamples++
                        }
                    }
                    videoExtractor.advance()
                }
            }

            // Copy external audio track when muxing separate audio+video fMP4/HLS streams
            if (audioFromExternal && audioExtractor != null && muxAudioTrack >= 0) {
                var firstAudioPts = -1L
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

                    val rawFlags = audioExtractor.sampleFlags
                    if ((rawFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        audioExtractor.advance()
                        continue
                    }
                    val safeFlags = rawFlags and (MediaCodec.BUFFER_FLAG_KEY_FRAME or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME)
                    val rawPts = audioExtractor.sampleTime.coerceAtLeast(0L)
                    if (firstAudioPts < 0L) firstAudioPts = rawPts
                    val normPts = (rawPts - firstAudioPts).coerceAtLeast(0L)
                    val fixedPts = if (normPts <= lastAudioPts) lastAudioPts + 1L else normPts
                    lastAudioPts = fixedPts
                    info.set(0, sampleSize, fixedPts, safeFlags)
                    buffer.position(0)
                    buffer.limit(sampleSize)
                    val wrote = runCatching { muxer.writeSampleData(muxAudioTrack, buffer, info) }.isSuccess
                    if (wrote) writtenAudioSamples++
                    audioExtractor.advance()
                }
            }

            muxer.stop()

            // Guard against producing a silent file when audio was expected
            if (sourceHadAudio && writtenAudioSamples == 0) {
                runCatching { if (outputFile.exists()) outputFile.delete() }
                return null
            }
            if (muxVideoTrack >= 0 && writtenVideoSamples == 0) {
                runCatching { if (outputFile.exists()) outputFile.delete() }
                return null
            }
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

    private fun tryAddAudioTrack(muxer: MediaMuxer, format: MediaFormat, useWebm: Boolean): Int {
        val canAdd = useWebm || format.isMp4AudioCompatible()
        if (!canAdd) return -1
        runCatching { muxer.addTrack(format) }.getOrNull()?.let { return it }

        // Retry without KEY_IS_ADTS flag if MediaExtractor set it on AAC from MPEG-TS
        return runCatching {
            val copy = MediaFormat(format)
            copy.setInteger(MediaFormat.KEY_IS_ADTS, 0)
            muxer.addTrack(copy)
        }.getOrDefault(-1)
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

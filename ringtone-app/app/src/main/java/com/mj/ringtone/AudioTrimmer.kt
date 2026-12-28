package com.mj.ringtone

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/**
 * Trims a time range out of any MediaExtractor-readable source (including the
 * audio track of an mp4 video) and writes it to an .m4a (MPEG-4 audio) file.
 *
 * Blocking: call from a background thread. Output is AAC in an MPEG-4 container
 * when the source audio track is AAC (the common case for mp3/m4a/mp4 sources
 * on Android where the muxer re-packages the encoded track without re-encoding).
 */
object AudioTrimmer {

    private const val DEFAULT_BUFFER_SIZE = 256 * 1024

    /** Result wrapper that avoids exception driven flow for UI callers. */
    data class Result(val file: File?, val error: String?) {
        val success: Boolean get() = file != null
    }

    /**
     * Trims [sourceUri] between [startMs] and [endMs] into [outputFile].
     *
     * @throws IllegalArgumentException when the range or source is invalid
     * @throws IllegalStateException when no audio track or no samples exist
     */
    fun trim(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        outputFile: File
    ): File {
        require(startMs >= 0L) { "startMs must be >= 0" }
        require(endMs > startMs) { "endMs must be greater than startMs" }

        outputFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
        if (outputFile.exists()) outputFile.delete()

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, sourceUri, null)
        } catch (t: Throwable) {
            extractor.release()
            throw IllegalArgumentException("Cannot open source: $sourceUri", t)
        }

        val startUs = startMs * 1000L
        val endUs = endMs * 1000L

        var muxer: MediaMuxer? = null
        var started = false
        try {
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            val trackCount = extractor.trackCount
            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            val format: MediaFormat = audioFormat
                ?: throw IllegalStateException("Source has no audio track")
            if (audioTrackIndex < 0) {
                throw IllegalStateException("Source has no audio track")
            }
            extractor.selectTrack(audioTrackIndex)

            val sourceDurationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                try {
                    format.getLong(MediaFormat.KEY_DURATION)
                } catch (_: Throwable) {
                    0L
                }
            } else {
                0L
            }

            var effectiveEndUs = endUs
            if (sourceDurationUs > 0L && effectiveEndUs > sourceDurationUs) {
                effectiveEndUs = sourceDurationUs
            }
            if (effectiveEndUs <= startUs) {
                throw IllegalStateException("Trim range is outside the source duration")
            }

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val mux = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            val outTrackIndex = mux.addTrack(format)
            mux.start()
            started = true

            val maxInputSize = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                try {
                    format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                } catch (_: Throwable) {
                    0
                }
            } else {
                0
            }
            val bufferSize = if (maxInputSize > DEFAULT_BUFFER_SIZE) maxInputSize else DEFAULT_BUFFER_SIZE
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            var writtenSamples = 0
            var lastPtsUs = -1L

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) break
                if (sampleTimeUs > effectiveEndUs) break

                val sampleFlags = extractor.sampleFlags

                if (sampleTimeUs >= startUs && sampleSize > 0) {
                    var ptsUs = sampleTimeUs - startUs
                    if (ptsUs <= lastPtsUs) ptsUs = lastPtsUs + 1L
                    buffer.position(0)
                    buffer.limit(sampleSize)
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = ptsUs
                    bufferInfo.flags = sampleFlags
                    mux.writeSampleData(outTrackIndex, buffer, bufferInfo)
                    lastPtsUs = ptsUs
                    writtenSamples++
                }

                if (!extractor.advance()) break
            }

            if (writtenSamples == 0) {
                throw IllegalStateException("No audio samples found in the selected range")
            }

            mux.stop()
            started = false
            mux.release()
            muxer = null
            return outputFile
        } catch (t: Throwable) {
            try {
                if (muxer != null) {
                    if (started) {
                        try {
                            muxer.stop()
                        } catch (_: Throwable) {
                        }
                    }
                    muxer.release()
                }
            } catch (_: Throwable) {
            }
            muxer = null
            outputFile.delete()
            throw t
        } finally {
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
    }

    /** File based overload. */
    fun trim(
        context: Context,
        sourceFile: File,
        startMs: Long,
        endMs: Long,
        outputFile: File
    ): File = trim(context, Uri.fromFile(sourceFile), startMs, endMs, outputFile)

    /**
     * Safe variant returning [Result]; never throws for trim failures.
     */
    fun trimSafe(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        outputFile: File
    ): Result = try {
        Result(trim(context, sourceUri, startMs, endMs, outputFile), null)
    } catch (t: Throwable) {
        Result(null, t.message ?: t.javaClass.simpleName)
    }

    /**
     * Trims into a new unique .m4a file inside [outputDir].
     */
    fun trimToNewFile(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        outputDir: File,
        baseName: String
    ): File {
        if (!outputDir.exists()) outputDir.mkdirs()
        val safe = baseName.trim()
            .ifEmpty { "ringtone" }
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .take(60)
        var target = File(outputDir, "$safe.m4a")
        var counter = 1
        while (target.exists()) {
            target = File(outputDir, "${safe}_$counter.m4a")
            counter++
        }
        return trim(context, sourceUri, startMs, endMs, target)
    }
}

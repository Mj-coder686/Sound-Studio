package com.mj.ringtone

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Decode-based engine (written by Muse to complement AudioTrimmer):
 * - [transcodeTrim]: decode any audio/video track to PCM, apply optional
 *   fade in/out, re-encode AAC into an .m4a. This is what makes mp3/flac/mp4
 *   sources and fades work; AudioTrimmer's sample-copy path only suits AAC.
 * - [waveformPeaks]: decode and down-sample to amplitude peaks for the UI.
 */
object AudioEngine {

    private fun audioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    /**
     * Trim [startMs]..[endMs] of [sourceUri] into [outputFile] (.m4a, AAC-LC).
     * [fadeInMs]/[fadeOutMs] = 0 disables that fade. Blocking; call off-main.
     */
    fun transcodeTrim(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        fadeInMs: Long = 0,
        fadeOutMs: Long = 0,
        outputFile: File
    ): File {
        require(endMs > startMs) { "endMs must be greater than startMs" }
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val extractor = MediaExtractor()
        extractor.setDataSource(context, sourceUri, null)
        val track = audioTrack(extractor)
        require(track >= 0) { "No audio track in source" }
        extractor.selectTrack(track)
        val inFormat = extractor.getTrackFormat(track)
        val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
        extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inFormat, null, null, 0)
        decoder.start()

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerTrack = -1
        var muxerStarted = false
        var sampleRate = 44100
        var channels = 2
        var framesWritten = 0L
        val totalFramesEst = max(1L, (endMs - startMs) * 44100 / 1000)

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var decoderDone = false
        var encoderDone = false

        try {
            while (!encoderDone) {
                // Feed decoder
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        val pts = extractor.sampleTime
                        if (size < 0 || pts > endMs * 1000) {
                            decoder.queueInputBuffer(
                                inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, pts, 0)
                            extractor.advance()
                        }
                    }
                }
                // Drain decoder -> encoder
                if (!decoderDone) {
                    val outIdx = decoder.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = decoder.outputFormat
                            sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            val encFmt = MediaFormat.createAudioFormat(
                                MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels
                            ).apply {
                                setInteger(
                                    MediaFormat.KEY_AAC_PROFILE,
                                    MediaCodecInfo.CodecProfileLevel.AACObjectLC
                                )
                                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                            }
                            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                            encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            encoder.start()
                            muxer = MediaMuxer(
                                outputFile.absolutePath,
                                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                            )
                        }
                        outIdx >= 0 -> {
                            val pcm = decoder.getOutputBuffer(outIdx)!!
                            pcm.position(info.offset)
                            pcm.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            pcm.get(bytes)
                            val isEos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            decoder.releaseOutputBuffer(outIdx, false)
                            val enc = encoder
                            if (enc != null && bytes.isNotEmpty()) {
                                applyFade(bytes, channels, framesWritten, totalFramesEst,
                                    fadeInMs * sampleRate / 1000, fadeOutMs * sampleRate / 1000)
                                framesWritten += bytes.size / (2 * channels)
                                feedEncoder(enc, bytes,
                                    framesWritten * 1_000_000 / sampleRate, false)
                            }
                            if (isEos) {
                                decoderDone = true
                                encoder?.let { feedEncoder(it, ByteArray(0), 0, true) }
                                if (encoder == null) encoderDone = true
                            }
                        }
                    }
                }
                // Drain encoder -> muxer
                val enc = encoder
                if (enc != null) {
                    val eIdx = enc.dequeueOutputBuffer(info, 10_000)
                    when {
                        eIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            muxerTrack = muxer!!.addTrack(enc.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        eIdx >= 0 -> {
                            val buf = enc.getOutputBuffer(eIdx)!!
                            if (info.size > 0 && muxerStarted &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                muxer!!.writeSampleData(muxerTrack, buf, info)
                            }
                            val isEos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            enc.releaseOutputBuffer(eIdx, false)
                            if (isEos) encoderDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { decoder.stop() }; decoder.release()
            encoder?.let { runCatching { it.stop() }; it.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            muxer?.release()
            extractor.release()
        }
        check(outputFile.exists() && outputFile.length() > 0) { "Export produced empty file" }
        return outputFile
    }

    private fun feedEncoder(enc: MediaCodec, bytes: ByteArray, ptsUs: Long, eos: Boolean) {
        var offset = 0
        while (offset < bytes.size || eos) {
            val idx = enc.dequeueInputBuffer(50_000)
            if (idx < 0) continue
            val buf = enc.getInputBuffer(idx)!!
            buf.clear()
            val chunk = min(buf.remaining(), bytes.size - offset)
            if (chunk > 0) buf.put(bytes, offset, chunk)
            offset += chunk
            val last = offset >= bytes.size
            enc.queueInputBuffer(
                idx, 0, chunk, ptsUs,
                if (eos && last) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
            )
            if (last) break
        }
    }

    private fun applyFade(
        pcm: ByteArray, channels: Int, startFrame: Long, totalFrames: Long,
        fadeInFrames: Long, fadeOutFrames: Long
    ) {
        if (fadeInFrames <= 0 && fadeOutFrames <= 0) return
        val bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val frames = pcm.size / (2 * channels)
        for (f in 0 until frames) {
            val pos = startFrame + f
            var gain = 1f
            if (fadeInFrames > 0 && pos < fadeInFrames) {
                gain = min(gain, pos.toFloat() / fadeInFrames)
            }
            val remain = totalFrames - pos
            if (fadeOutFrames > 0 && remain < fadeOutFrames) {
                gain = min(gain, max(0f, remain.toFloat() / fadeOutFrames))
            }
            if (gain < 1f) {
                for (c in 0 until channels) {
                    val i = (f * channels + c) * 2
                    val v = bb.getShort(i).toInt()
                    bb.putShort(i, (v * gain).toInt().toShort())
                }
            }
        }
    }

    /** Amplitude peaks in 0..1, [buckets] long. Blocking; call off-main. */
    fun waveformPeaks(
        context: Context, sourceUri: Uri, durationMs: Long, buckets: Int = 240
    ): FloatArray {
        val peaks = FloatArray(buckets)
        if (durationMs <= 0) return peaks
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, sourceUri, null)
            val track = audioTrack(extractor)
            if (track < 0) return peaks
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return peaks
            val decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var done = false
            try {
                while (!done) {
                    if (!inputDone) {
                        val idx = decoder.dequeueInputBuffer(10_000)
                        if (idx >= 0) {
                            val buf = decoder.getInputBuffer(idx)!!
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(idx, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(idx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = decoder.dequeueOutputBuffer(info, 10_000)
                    if (outIdx >= 0) {
                        val buf = decoder.getOutputBuffer(outIdx)!!
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val bb = buf.order(ByteOrder.LITTLE_ENDIAN)
                        val bucket = min(
                            buckets - 1,
                            max(0, (info.presentationTimeUs / 1000 * buckets / durationMs).toInt())
                        )
                        var i = info.offset
                        var peak = peaks[bucket]
                        while (i + 1 < info.offset + info.size) {
                            val v = abs(bb.getShort(i).toInt()) / 32768f
                            if (v > peak) peak = v
                            i += 8 // sample every 4th frame; plenty for a waveform
                        }
                        peaks[bucket] = peak
                        val isEos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (isEos) done = true
                    }
                }
            } finally {
                runCatching { decoder.stop() }
                decoder.release()
            }
        } catch (_: Throwable) {
            // Waveform is decorative; UI falls back to a flat line.
        } finally {
            extractor.release()
        }
        return peaks
    }
}

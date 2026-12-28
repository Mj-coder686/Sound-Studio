// OWNER: backend
package com.mj.ringtone.core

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
import kotlin.math.max
import kotlin.math.min

/**
 * v3 fast export. Real-device slowness root causes fixed here:
 * 1. v2 fast path only applied when the *format string* was M4A/AAC, so the
 *    common mp3 source always went through full decode->AAC transcode.
 *    Now: whole-file selection = stream copy (any format); AAC = sample
 *    copy; MP3 without fade = raw frame copy to .mp3 (no re-encode at all).
 * 2. Transcode (fade / other formats) no longer copies every PCM buffer
 *    into a ByteArray and blocks 50ms per encoder feed; decoder output is
 *    fed straight into encoder input and the encoder is drained fully
 *    each round, with real progress callbacks (v2 sat at 0.1f).
 * Blocking; call off-main. [onProgress] 0f..1f.
 */
object FastExporter {

    /** Returns the written file (extension may differ from [outBase]). */
    fun export(
        context: Context,
        sourceUri: Uri,
        sourceFormat: String,
        sourceDurationMs: Long,
        startMs: Long,
        endMs: Long,
        fadeInMs: Long,
        fadeOutMs: Long,
        outBase: File,
        onProgress: (Float) -> Unit
    ): File {
        val noFade = fadeInMs <= 0L && fadeOutMs <= 0L
        val wholeFile = startMs <= 500L && sourceDurationMs > 0L &&
            endMs >= sourceDurationMs - 500L
        outBase.parentFile?.mkdirs()

        // 1) Whole file, no fade: plain stream copy, instant for any format.
        if (wholeFile && noFade) {
            val ext = sourceFormat.lowercase().ifEmpty { "m4a" }
            val out = File(outBase.parentFile, outBase.nameWithoutExtension + "." + ext)
            val input = context.contentResolver.openInputStream(sourceUri)
            if (input != null) {
                input.use { ins ->
                    out.outputStream().use { outs -> ins.copyTo(outs, 256 * 1024) }
                }
                if (out.length() > 0L) { onProgress(1f); return out }
            }
            out.delete()
        }

        if (noFade) {
            // 2) Probe the real mime (format string from MediaStore can lie).
            val mime = probeMime(context, sourceUri)
            // 2a) AAC: sample copy into m4a (no re-encode).
            if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                val out = File(outBase.parentFile, outBase.nameWithoutExtension + ".m4a")
                runCatching {
                    sampleCopy(context, sourceUri, startMs, endMs, out, onProgress)
                    check(out.length() > 0L)
                    return out
                }
                out.delete()
            }
            // 2b) MP3: raw frame copy into .mp3 (valid mp3 stream, instant).
            if (mime == MediaFormat.MIMETYPE_AUDIO_MPEG) {
                val out = File(outBase.parentFile, outBase.nameWithoutExtension + ".mp3")
                runCatching {
                    rawFrameCopy(context, sourceUri, startMs, endMs, out, onProgress)
                    check(out.length() > 0L)
                    return out
                }
                out.delete()
            }
        }

        // 3) Fade or other codec: optimized transcode to AAC/m4a.
        val out = File(outBase.parentFile, outBase.nameWithoutExtension + ".m4a")
        transcode(context, sourceUri, startMs, endMs, fadeInMs, fadeOutMs, out, onProgress)
        check(out.exists() && out.length() > 0L) { "导出文件为空" }
        onProgress(1f)
        return out
    }

    private fun probeMime(context: Context, uri: Uri): String? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(context, uri, null)
            var found: String? = null
            var i = 0
            while (i < ex.trackCount && found == null) {
                val m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                if (m != null && m.startsWith("audio/")) found = m
                i++
            }
            found
        } catch (_: Throwable) {
            null
        } finally {
            ex.release()
        }
    }

    private fun audioTrack(ex: MediaExtractor): Int {
        var i = 0
        while (i < ex.trackCount) {
            val m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (m != null && m.startsWith("audio/")) return i
            i++
        }
        return -1
    }

    /** Encoded-sample copy (AAC -> m4a), no decode/encode. */
    private fun sampleCopy(
        context: Context, uri: Uri, startMs: Long, endMs: Long,
        out: File, onProgress: (Float) -> Unit
    ) {
        if (out.exists()) out.delete()
        val ex = MediaExtractor()
        var muxer: MediaMuxer? = null
        var started = false
        try {
            ex.setDataSource(context, uri, null)
            val track = audioTrack(ex)
            check(track >= 0) { "无音频轨" }
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            ex.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            val outTrack = mux.addTrack(format)
            mux.start(); started = true
            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            var lastPts = -1L
            var written = 0
            val spanUs = max(1L, (endMs - startMs) * 1000L)
            var done = false
            while (!done) {
                val size = ex.readSampleData(buffer, 0)
                val pts = ex.sampleTime
                if (size < 0 || pts < 0L || pts > endMs * 1000L) {
                    done = true
                } else {
                    if (pts >= startMs * 1000L && size > 0) {
                        var outPts = pts - startMs * 1000L
                        if (outPts <= lastPts) outPts = lastPts + 1L
                        buffer.position(0); buffer.limit(size)
                        info.offset = 0; info.size = size
                        info.presentationTimeUs = outPts
                        info.flags = ex.sampleFlags
                        mux.writeSampleData(outTrack, buffer, info)
                        lastPts = outPts; written++
                        if (written % 64 == 0) {
                            onProgress(min(0.99f, outPts.toFloat() / spanUs))
                        }
                    }
                    if (!ex.advance()) done = true
                }
            }
            check(written > 0) { "选区内无样本" }
            mux.stop(); started = false
        } finally {
            if (started) runCatching { muxer?.stop() }
            muxer?.release()
            ex.release()
        }
    }

    /** Raw encoded-frame copy (MP3 -> .mp3 file), no decode/encode. */
    private fun rawFrameCopy(
        context: Context, uri: Uri, startMs: Long, endMs: Long,
        out: File, onProgress: (Float) -> Unit
    ) {
        if (out.exists()) out.delete()
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            val track = audioTrack(ex)
            check(track >= 0) { "无音频轨" }
            ex.selectTrack(track)
            ex.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buffer = ByteBuffer.allocate(512 * 1024)
            val chunk = ByteArray(512 * 1024)
            var written = 0
            val spanUs = max(1L, (endMs - startMs) * 1000L)
            out.outputStream().buffered(256 * 1024).use { outs ->
                var done = false
                while (!done) {
                    val size = ex.readSampleData(buffer, 0)
                    val pts = ex.sampleTime
                    if (size < 0 || pts < 0L || pts > endMs * 1000L) {
                        done = true
                    } else {
                        if (size > 0) {
                            buffer.position(0); buffer.limit(size)
                            buffer.get(chunk, 0, size)
                            outs.write(chunk, 0, size)
                            written++
                            if (written % 64 == 0) {
                                val p = (pts - startMs * 1000L).toFloat() / spanUs
                                onProgress(min(0.99f, max(0f, p)))
                            }
                        }
                        if (!ex.advance()) done = true
                    }
                }
            }
            check(written > 0) { "选区内无样本" }
        } finally {
            ex.release()
        }
    }

    /** Decode -> optional fade -> AAC encode, zero-copy PCM hand-off. */
    private fun transcode(
        context: Context, uri: Uri, startMs: Long, endMs: Long,
        fadeInMs: Long, fadeOutMs: Long, out: File,
        onProgress: (Float) -> Unit
    ) {
        if (out.exists()) out.delete()
        val ex = MediaExtractor()
        ex.setDataSource(context, uri, null)
        val track = audioTrack(ex)
        check(track >= 0) { "无音频轨" }
        ex.selectTrack(track)
        val inFormat = ex.getTrackFormat(track)
        val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
        ex.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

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
        val spanMs = max(1L, endMs - startMs)
        var totalFramesEst = spanMs * 44100L / 1000L
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var decoderDone = false
        var encoderDone = false
        var lastProgressAt = 0L

        try {
            while (!encoderDone) {
                // Feed decoder (drain every available input slot).
                var feeding = !inputDone
                while (feeding) {
                    val idx = decoder.dequeueInputBuffer(2_000)
                    if (idx < 0) {
                        feeding = false
                    } else {
                        val buf = decoder.getInputBuffer(idx)!!
                        val size = ex.readSampleData(buf, 0)
                        val pts = ex.sampleTime
                        if (size < 0 || pts > endMs * 1000L) {
                            decoder.queueInputBuffer(
                                idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true; feeding = false
                        } else {
                            decoder.queueInputBuffer(idx, 0, size, pts, 0)
                            if (!ex.advance()) { /* EOS next round */ }
                        }
                    }
                }
                // Drain decoder -> encoder input directly (no ByteArray copy
                // unless fade needs in-place gain).
                var draining = !decoderDone
                while (draining) {
                    val outIdx = decoder.dequeueOutputBuffer(info, 2_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = decoder.outputFormat
                            sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            totalFramesEst = spanMs * sampleRate / 1000L
                            val encFmt = MediaFormat.createAudioFormat(
                                MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels
                            ).apply {
                                setInteger(
                                    MediaFormat.KEY_AAC_PROFILE,
                                    MediaCodecInfo.CodecProfileLevel.AACObjectLC
                                )
                                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024)
                            }
                            encoder = MediaCodec.createEncoderByType(
                                MediaFormat.MIMETYPE_AUDIO_AAC
                            )
                            encoder.configure(
                                encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE
                            )
                            encoder.start()
                            muxer = MediaMuxer(
                                out.absolutePath,
                                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                            )
                        }
                        outIdx >= 0 -> {
                            val pcm = decoder.getOutputBuffer(outIdx)!!
                            val isEos = info.flags and
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            val enc = encoder
                            if (enc != null && info.size > 0) {
                                pcm.position(info.offset)
                                pcm.limit(info.offset + info.size)
                                if (fadeInMs > 0L || fadeOutMs > 0L) {
                                    applyFade(
                                        pcm, channels, framesWritten, totalFramesEst,
                                        fadeInMs * sampleRate / 1000L,
                                        fadeOutMs * sampleRate / 1000L
                                    )
                                }
                                val ptsUs = framesWritten * 1_000_000L / sampleRate
                                framesWritten += info.size / (2 * channels)
                                feedEncoder(enc, pcm, ptsUs)
                                val now = System.currentTimeMillis()
                                if (now - lastProgressAt > 100L) {
                                    lastProgressAt = now
                                    onProgress(
                                        min(0.99f, framesWritten.toFloat() /
                                            max(1L, totalFramesEst))
                                    )
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if (isEos) {
                                decoderDone = true; draining = false
                                val e = encoder
                                if (e != null) {
                                    val idx = e.dequeueInputBuffer(50_000)
                                    if (idx >= 0) {
                                        e.queueInputBuffer(
                                            idx, 0, 0, 0,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                    }
                                } else {
                                    encoderDone = true
                                }
                            }
                        }
                        else -> draining = false
                    }
                }
                // Drain encoder -> muxer fully.
                val enc = encoder
                if (enc != null) {
                    var encDraining = true
                    while (encDraining) {
                        val eIdx = enc.dequeueOutputBuffer(info, 2_000)
                        when {
                            eIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                muxerTrack = muxer!!.addTrack(enc.outputFormat)
                                muxer.start(); muxerStarted = true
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
                                val isEos = info.flags and
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                                enc.releaseOutputBuffer(eIdx, false)
                                if (isEos) { encoderDone = true; encDraining = false }
                            }
                            else -> encDraining = false
                        }
                    }
                }
            }
        } finally {
            runCatching { decoder.stop() }; decoder.release()
            encoder?.let { runCatching { it.stop() }; it.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            muxer?.release()
            ex.release()
        }
    }

    /** Copy [pcm] (position..limit) into encoder input(s), splitting if needed. */
    private fun feedEncoder(enc: MediaCodec, pcm: ByteBuffer, ptsUs: Long) {
        while (pcm.hasRemaining()) {
            val idx = enc.dequeueInputBuffer(50_000)
            if (idx < 0) continue
            val buf = enc.getInputBuffer(idx)!!
            buf.clear()
            val chunk = min(buf.remaining(), pcm.remaining())
            val savedLimit = pcm.limit()
            pcm.limit(pcm.position() + chunk)
            buf.put(pcm)
            pcm.limit(savedLimit)
            enc.queueInputBuffer(idx, 0, chunk, ptsUs, 0)
        }
    }

    private fun applyFade(
        pcm: ByteBuffer, channels: Int, startFrame: Long, totalFrames: Long,
        fadeInFrames: Long, fadeOutFrames: Long
    ) {
        val bb = pcm.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frames = pcm.remaining() / (2 * channels)
        var f = 0
        while (f < frames) {
            val pos = startFrame + f
            var gain = 1f
            if (fadeInFrames > 0L && pos < fadeInFrames) {
                gain = min(gain, pos.toFloat() / fadeInFrames)
            }
            val remain = totalFrames - pos
            if (fadeOutFrames > 0L && remain < fadeOutFrames) {
                gain = min(gain, max(0f, remain.toFloat() / fadeOutFrames))
            }
            if (gain < 1f) {
                var c = 0
                while (c < channels) {
                    val i = pcm.position() + (f * channels + c) * 2
                    val v = bb.getShort(i).toInt()
                    bb.putShort(i, (v * gain).toInt().toShort())
                    c++
                }
            }
            f++
        }
    }
}

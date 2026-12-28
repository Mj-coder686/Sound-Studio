// OWNER: backend
package com.mj.ringtone.core

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.mj.ringtone.AudioEngine
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * v2 waveform peaks: always real data, never all-zero for a playable file.
 * Short files decode PCM peaks; long files use compressed frame sizes
 * (fast, still the track's real loudness shape). Results are cached in
 * memory + disk so reopening the editor is instant. Blocking; off-main.
 */
class WaveformPeaks(private val context: Context) {

    private val memory = HashMap<String, List<Float>>()
    private val cacheDir = File(context.filesDir, "waveform_cache").apply { mkdirs() }

    @Synchronized
    fun peaks(uri: Uri, durationMs: Long, buckets: Int): List<Float> {
        val safeBuckets = buckets.coerceIn(16, 1000)
        val key = "${uri}|$durationMs|$safeBuckets"
        memory[key]?.let { return it }
        readDisk(key, safeBuckets)?.let { memory[key] = it; return it }

        var result: List<Float> = if (durationMs in 1..LONG_AUDIO_MS) {
            runCatching {
                AudioEngine.waveformPeaks(context, uri, durationMs, safeBuckets)
                    .map { it.coerceIn(0f, 1f) }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        if (result.size != safeBuckets || (result.maxOrNull() ?: 0f) < 0.01f) {
            result = frameSizePeaks(uri, durationMs, safeBuckets)
        }
        result = normalizeAndFill(result, safeBuckets)
        memory[key] = result
        writeDisk(key, result)
        return result
    }

    /** Peak per bucket from compressed sample sizes via MediaExtractor. */
    private fun frameSizePeaks(uri: Uri, durationMs: Long, buckets: Int): List<Float> {
        val peaks = FloatArray(buckets)
        if (durationMs <= 0) return peaks.toList()
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) { track = i; break }
            }
            if (track < 0) return peaks.toList()
            extractor.selectTrack(track)
            var guard = 0
            while (guard++ < MAX_SAMPLES) {
                val size = extractor.sampleSize
                val ptsUs = extractor.sampleTime
                if (size < 0L || ptsUs < 0L) break
                val bucket = min(buckets - 1, max(0, (ptsUs / 1000 * buckets / durationMs).toInt()))
                // sqrt compresses the range so quiet parts stay visible.
                val v = kotlin.math.sqrt(size.toFloat())
                if (v > peaks[bucket]) peaks[bucket] = v
                if (!extractor.advance()) break
            }
        } catch (_: Throwable) {
            // fall through with whatever was collected
        } finally {
            runCatching { extractor.release() }
        }
        return peaks.toList()
    }

    /** Scale max to 1.0 and interpolate zero gaps so the line never flatlines. */
    private fun normalizeAndFill(input: List<Float>, buckets: Int): List<Float> {
        val arr = FloatArray(buckets)
        for (i in 0 until min(buckets, input.size)) arr[i] = input[i].coerceAtLeast(0f)
        // Fill gaps from nearest non-zero neighbour.
        var last = -1
        for (i in arr.indices) {
            if (arr[i] > 0f) {
                if (last >= 0 && i - last > 1) {
                    for (j in last + 1 until i) {
                        val t = (j - last).toFloat() / (i - last)
                        arr[j] = arr[last] * (1 - t) + arr[i] * t
                    }
                } else if (last < 0) {
                    for (j in 0 until i) arr[j] = arr[i]
                }
                last = i
            }
        }
        if (last in 0 until buckets - 1) {
            for (j in last + 1 until buckets) arr[j] = arr[last]
        }
        val maxV = arr.maxOrNull() ?: 0f
        if (maxV <= 0f) return List(buckets) { 0.05f } // playable but silent track
        return arr.map { (it / maxV).coerceIn(0.02f, 1f) }
    }

    private fun cacheFile(key: String): File =
        File(cacheDir, key.hashCode().toUInt().toString(16) + ".txt")

    private fun readDisk(key: String, buckets: Int): List<Float>? = try {
        val f = cacheFile(key)
        if (!f.exists()) null else {
            val values = f.readText().split(',').mapNotNull { it.toFloatOrNull() }
            if (values.size == buckets && (values.maxOrNull() ?: 0f) > 0f) values else null
        }
    } catch (_: Throwable) { null }

    private fun writeDisk(key: String, values: List<Float>) {
        try {
            cacheFile(key).writeText(values.joinToString(",") { "%.4f".format(it) })
        } catch (_: Throwable) { /* best-effort */ }
    }

    companion object {
        private const val LONG_AUDIO_MS = 180_000L
        private const val MAX_SAMPLES = 2_000_000
    }
}

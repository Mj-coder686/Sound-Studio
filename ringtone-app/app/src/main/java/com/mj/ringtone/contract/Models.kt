// OWNER: backend (contract frozen v1, only Muse edits)
package com.mj.ringtone.contract

import android.net.Uri

data class AudioItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val folder: String,
    val format: String,
    val isVideo: Boolean
) {
    val formattedDuration: String
        get() {
            val totalSec = (durationMs.coerceAtLeast(0L)) / 1000L
            return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
        }

    val formattedSize: String
        get() {
            val kb = sizeBytes.coerceAtLeast(0L) / 1024.0
            return if (kb < 1024.0) "%.0f KB".format(kb) else "%.1f MB".format(kb / 1024.0)
        }
}

enum class SoundType { RINGTONE, NOTIFICATION, ALARM }

enum class LibraryTab { ALL, AUDIO, VIDEO, FAVORITES }

data class TrimSelection(
    val startMs: Long,
    val endMs: Long,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
    val loopPreview: Boolean = false
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class ExportRequest(
    val item: AudioItem,
    val selection: TrimSelection,
    val fileName: String,
    val saveToGroup: String? = null
)

sealed interface PlaybackState {
    data object Idle : PlaybackState
    data class Playing(val positionMs: Long) : PlaybackState
    data class Paused(val positionMs: Long) : PlaybackState
}

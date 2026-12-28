// OWNER: backend (contract frozen v1, only Muse edits)
package com.mj.ringtone.contract

import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.StateFlow

interface RingtoneRepository {
    suspend fun scanLibrary(tab: LibraryTab): List<AudioItem>
    fun groupByFolder(items: List<AudioItem>): Map<String, List<AudioItem>>

    fun isFavorite(id: Long): Boolean
    fun toggleFavorite(id: Long): Boolean
    fun groupNames(): List<String>
    fun createGroup(name: String): Boolean
    fun addToGroup(groupName: String, id: Long): Boolean

    suspend fun waveformPeaks(item: AudioItem, buckets: Int = 200): List<Float>

    fun play(item: AudioItem, selection: TrimSelection?)
    fun pause()
    fun stop()
    val playbackState: StateFlow<PlaybackState>

    /** Export format is always m4a (AAC). */
    suspend fun export(request: ExportRequest): Result<Uri>
    suspend fun setAsDefault(uri: Uri, type: SoundType): Result<Unit>
    fun canWriteSettings(): Boolean
    fun writeSettingsIntent(): Intent
}

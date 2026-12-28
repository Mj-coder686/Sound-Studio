// OWNER: frontend
package com.mj.ringtone.ui.mock

import android.content.Intent
import android.net.Uri
import com.mj.ringtone.contract.AudioItem
import com.mj.ringtone.contract.ExportRequest
import com.mj.ringtone.contract.LibraryTab
import com.mj.ringtone.contract.PlaybackState
import com.mj.ringtone.contract.RingtoneRepository
import com.mj.ringtone.contract.SoundType
import com.mj.ringtone.contract.TrimSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

/**
 * 音坊 Mock 仓储（仅用于前端独立跑通三屏交互与预览）
 *
 * 注意：真机拼装时缪斯可直接替换为 core/ 下的真实实现，无需改动任何界面文件。
 */
class MockRingtoneRepository : RingtoneRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null

    private val _playbackState = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val favorites = mutableSetOf<Long>(1L)
    private val groups = linkedMapOf(
        "录音" to mutableSetOf(5L),
        "音乐" to mutableSetOf(1L, 2L, 3L),
        "铃声组" to mutableSetOf(1L),
        "闹钟组" to mutableSetOf(3L)
    )

    private val sampleItems = listOf(
        AudioItem(
            id = 1L,
            uri = Uri.parse("content://yinfang/mock/audio/1"),
            title = "海阔天空",
            artist = "Beyond",
            durationMs = 222_000L,
            sizeBytes = 5_420_000L,
            folder = "Music",
            format = "m4a",
            isVideo = false
        ),
        AudioItem(
            id = 2L,
            uri = Uri.parse("content://yinfang/mock/audio/2"),
            title = "夜曲",
            artist = "周杰伦",
            durationMs = 226_000L,
            sizeBytes = 4_980_000L,
            folder = "Download",
            format = "mp3",
            isVideo = false
        ),
        AudioItem(
            id = 3L,
            uri = Uri.parse("content://yinfang/mock/audio/3"),
            title = "清晨的风",
            artist = "纯音乐",
            durationMs = 152_000L,
            sizeBytes = 3_120_000L,
            folder = "Music",
            format = "m4a",
            isVideo = false
        ),
        AudioItem(
            id = 4L,
            uri = Uri.parse("content://yinfang/mock/video/4"),
            title = "Summer Vibes",
            artist = "抖音原声",
            durationMs = 26_000L,
            sizeBytes = 8_640_000L,
            folder = "Movies",
            format = "mp4",
            isVideo = true
        ),
        AudioItem(
            id = 5L,
            uri = Uri.parse("content://yinfang/mock/audio/5"),
            title = "雨声白噪音",
            artist = "自然采集",
            durationMs = 184_000L,
            sizeBytes = 6_210_000L,
            folder = "Recordings",
            format = "wav",
            isVideo = false
        )
    )

    override suspend fun scanLibrary(tab: LibraryTab): List<AudioItem> {
        delay(220L)
        return when (tab) {
            LibraryTab.ALL -> sampleItems
            LibraryTab.AUDIO -> sampleItems.filterNot { it.isVideo }
            LibraryTab.VIDEO -> sampleItems.filter { it.isVideo }
            LibraryTab.FAVORITES -> sampleItems.filter { favorites.contains(it.id) }
        }
    }

    override fun groupByFolder(items: List<AudioItem>): Map<String, List<AudioItem>> =
        items.groupBy { it.folder }

    override fun isFavorite(id: Long): Boolean = favorites.contains(id)

    override fun toggleFavorite(id: Long): Boolean {
        return if (favorites.contains(id)) {
            favorites.remove(id)
            false
        } else {
            favorites.add(id)
            true
        }
    }

    override fun groupNames(): List<String> = groups.keys.toList()

    override fun createGroup(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || groups.containsKey(clean)) return false
        groups[clean] = mutableSetOf()
        return true
    }

    override fun addToGroup(groupName: String, id: Long): Boolean {
        val bucket = groups[groupName] ?: return false
        return bucket.add(id)
    }

    override suspend fun waveformPeaks(item: AudioItem, buckets: Int): List<Float> {
        delay(180L)
        val count = buckets.coerceAtLeast(32)
        val seed = item.id.toDouble() * 1.37
        return List(count) { i ->
            val x = i.toDouble() / count.toDouble()
            val envelope = 0.35 + 0.65 * abs(sin(x * Math.PI * 3.2 + seed))
            val detail = 0.6 + 0.4 * abs(sin(x * Math.PI * 23.0 + seed * 2.1))
            (envelope * detail).toFloat().coerceIn(0.1f, 0.98f)
        }
    }

    override fun play(item: AudioItem, selection: TrimSelection?) {
        playJob?.cancel()
        val start = selection?.startMs ?: 0L
        val end = selection?.endMs ?: item.durationMs
        val loop = selection?.loopPreview ?: false

        playJob = scope.launch {
            var pos = start
            _playbackState.value = PlaybackState.Playing(pos)
            while (true) {
                delay(100L)
                pos += 100L
                if (pos >= end) {
                    if (loop) {
                        pos = start
                    } else {
                        _playbackState.value = PlaybackState.Idle
                        break
                    }
                }
                _playbackState.value = PlaybackState.Playing(pos)
            }
        }
    }

    override fun pause() {
        playJob?.cancel()
        val current = _playbackState.value
        if (current is PlaybackState.Playing) {
            _playbackState.value = PlaybackState.Paused(current.positionMs)
        }
    }

    override fun stop() {
        playJob?.cancel()
        _playbackState.value = PlaybackState.Idle
    }

    override suspend fun export(request: ExportRequest): Result<Uri> {
        delay(650L)
        val safeName = request.fileName.trim().ifEmpty { "${request.item.title}_铃声" }
        request.saveToGroup?.let { group ->
            groups.getOrPut(group) { mutableSetOf() }.add(request.item.id)
        }
        return Result.success(Uri.parse("content://yinfang/mock/export/$safeName.m4a"))
    }

    override suspend fun setAsDefault(uri: Uri, type: SoundType): Result<Unit> {
        delay(320L)
        return Result.success(Unit)
    }

    override fun canWriteSettings(): Boolean = true

    override fun writeSettingsIntent(): Intent = Intent("android.settings.action.MANAGE_WRITE_SETTINGS")
}

// OWNER: backend
package com.mj.ringtone.core

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import com.mj.ringtone.GroupStore
import com.mj.ringtone.RingtoneSetter
import com.mj.ringtone.contract.AudioItem
import com.mj.ringtone.contract.ExportRequest
import com.mj.ringtone.contract.LibraryTab
import com.mj.ringtone.contract.PlaybackState
import com.mj.ringtone.contract.RingtoneRepository
import com.mj.ringtone.contract.SoundType
import com.mj.ringtone.contract.TrimSelection
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Backend implementation of the frozen v1 contract.
 * Reuses existing AudioScanner / AudioEngine / RingtoneSetter / GroupStore.
 * No Compose/UI code here.
 */
class RingtoneRepositoryImpl(context: Context) : RingtoneRepository {

    private val appContext: Context = context.applicationContext
    private val groupStore = GroupStore(appContext)
    private val scanner = LibraryScanner(appContext)
    private val waveform = WaveformPeaks(appContext)
    @Volatile private var refreshing = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // ---------------- library ----------------

    /**
     * v2: cache-first. Tab switches / re-entry return the cached library
     * instantly (no rescan); a background refresh keeps it fresh for the
     * next entry. Only [refreshLibrary] (pull/button) forces a rescan.
     * Video is no longer scanned at all.
     */
    override suspend fun scanLibrary(tab: LibraryTab): List<AudioItem> {
        if (tab == LibraryTab.VIDEO) return emptyList()
        val cached = withContext(Dispatchers.IO) { scanner.cached() }
        if (cached != null) {
            refreshInBackground()
            return filterTab(cached, tab)
        }
        val fresh = withContext(Dispatchers.IO) {
            try { scanner.scanFresh() } catch (_: Throwable) { emptyList() }
        }
        return filterTab(fresh, tab)
    }

    /** Manual refresh (pull-to-refresh / button / after adding a scan path). */
    suspend fun refreshLibrary(): List<AudioItem> = withContext(Dispatchers.IO) {
        try { scanner.scanFresh() } catch (_: Throwable) { scanner.cached() ?: emptyList() }
    }

    fun lastScanAtMs(): Long = scanner.lastScanAtMs

    // Custom scan folders for the settings page (e.g. NetEase/Kugou path).
    fun customScanPaths(): List<String> = scanner.customScanPaths()
    fun addCustomScanPath(path: String): Boolean {
        val ok = scanner.addCustomScanPath(path)
        if (ok) forceRescan()
        return ok
    }
    fun removeCustomScanPath(path: String) {
        scanner.removeCustomScanPath(path)
        forceRescan()
    }

    /** v3: queued behind any in-flight scan (scanner is synchronized),
     *  never swallowed by the refreshing flag; cache was invalidated, so
     *  the next scanLibrary() also rescans and sees the new path. */
    private fun forceRescan() {
        scope.launch(Dispatchers.IO) {
            try { scanner.scanFresh() } catch (_: Throwable) { }
        }
    }

    private fun refreshInBackground(force: Boolean = false) {
        if (refreshing) return
        if (!force && System.currentTimeMillis() - scanner.lastScanAtMs < CACHE_TTL_MS) return
        refreshing = true
        scope.launch(Dispatchers.IO) {
            try { scanner.scanFresh() } catch (_: Throwable) { }
            refreshing = false
        }
    }

    private fun filterTab(items: List<AudioItem>, tab: LibraryTab): List<AudioItem> =
        when (tab) {
            LibraryTab.ALL, LibraryTab.AUDIO -> items.filter { !it.isVideo }
            LibraryTab.VIDEO -> emptyList()
            LibraryTab.FAVORITES -> {
                val favs = groupStore.getFavorites()
                items.filter { !it.isVideo && it.id in favs }
            }
        }

    override fun groupByFolder(items: List<AudioItem>): Map<String, List<AudioItem>> =
        items.groupBy { it.folder.ifBlank { "其他" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)

    // ---------------- favorites & groups ----------------

    override fun isFavorite(id: Long): Boolean = groupStore.isFavorite(id)
    override fun toggleFavorite(id: Long): Boolean = groupStore.toggleFavorite(id)
    override fun groupNames(): List<String> = groupStore.getGroupNames()
    override fun createGroup(name: String): Boolean = groupStore.createGroup(name)
    override fun addToGroup(groupName: String, id: Long): Boolean =
        groupStore.addToGroup(groupName, id)

    // ---------------- waveform ----------------

    override suspend fun waveformPeaks(item: AudioItem, buckets: Int): List<Float> =
        withContext(Dispatchers.IO) {
            // Real peaks (decode or frame-size), cached; never all-zero.
            waveform.peaks(item.uri, item.durationMs, buckets)
        }

    // ---------------- playback ----------------

    private val _playbackState = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var selection: TrimSelection? = null
    private var currentItemId: Long? = null

    @Synchronized
    override fun play(item: AudioItem, selection: TrimSelection?) {
        // Resume when the same item is paused.
        val existing = player
        if (existing != null && currentItemId == item.id &&
            _playbackState.value is PlaybackState.Paused
        ) {
            this.selection = selection ?: this.selection
            try {
                existing.start()
                _playbackState.value =
                    PlaybackState.Playing(existing.currentPosition.toLong())
                startTicker()
                return
            } catch (_: Throwable) {
                // fall through to fresh playback
            }
        }
        stopInternal()
        currentItemId = item.id
        this.selection = selection
        try {
            val mp = MediaPlayer()
            mp.setDataSource(appContext, item.uri)
            mp.setOnPreparedListener { prepared ->
                val start = selection?.startMs?.coerceAtLeast(0L) ?: 0L
                if (start > 0) prepared.seekTo(start.toInt())
                prepared.start()
                _playbackState.value = PlaybackState.Playing(start)
                startTicker()
            }
            mp.setOnCompletionListener { onPlaybackEnded() }
            mp.setOnErrorListener { _, _, _ ->
                stopInternal()
                _playbackState.value = PlaybackState.Idle
                true
            }
            player = mp
            mp.prepareAsync()
        } catch (_: Throwable) {
            stopInternal()
            _playbackState.value = PlaybackState.Idle
        }
    }

    @Synchronized
    override fun pause() {
        val mp = player ?: return
        try {
            if (mp.isPlaying) mp.pause()
            ticker?.cancel()
            _playbackState.value = PlaybackState.Paused(mp.currentPosition.toLong())
        } catch (_: Throwable) {
            _playbackState.value = PlaybackState.Idle
        }
    }

    @Synchronized
    override fun stop() {
        stopInternal()
        _playbackState.value = PlaybackState.Idle
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(100L)
                val mp = synchronized(this@RingtoneRepositoryImpl) { player } ?: break
                val pos = try {
                    if (!mp.isPlaying) break
                    mp.currentPosition.toLong()
                } catch (_: Throwable) {
                    break
                }
                val sel = selection
                if (sel != null && pos >= sel.endMs) {
                    if (sel.loopPreview) {
                        try { mp.seekTo(sel.startMs.toInt()) } catch (_: Throwable) { break }
                        _playbackState.value = PlaybackState.Playing(sel.startMs)
                    } else {
                        onPlaybackEnded()
                        break
                    }
                } else {
                    _playbackState.value = PlaybackState.Playing(pos)
                }
            }
        }
    }

    @Synchronized
    private fun onPlaybackEnded() {
        stopInternal()
        _playbackState.value = PlaybackState.Idle
    }

    /** Caller must hold lock (or be the only owner). */
    private fun stopInternal() {
        ticker?.cancel()
        ticker = null
        try { player?.stop() } catch (_: Throwable) { }
        try { player?.release() } catch (_: Throwable) { }
        player = null
        selection = null
        currentItemId = null
    }

    // ---------------- export & set default ----------------

    /** 0f..1f export progress for the UI; -1f when idle/failed. */
    private val _exportProgress = MutableStateFlow(-1f)
    val exportProgress: StateFlow<Float> = _exportProgress.asStateFlow()

    override suspend fun export(request: ExportRequest): Result<Uri> =
        withContext(Dispatchers.IO) {
            _exportProgress.value = 0f
            val result = runCatching {
                val sel = request.selection
                require(sel.endMs > sel.startMs) { "选区无效：结束时间必须大于开始时间" }
                // v3: internal filesDir (external dir is slower / may be
                // unavailable); setAsDefault copies out to public folders.
                // "Save only" also works: returned file Uri is the export.
                val dir = File(appContext.filesDir, "Ringtones")
                dir.mkdirs()
                val base = uniqueBase(dir, sanitizeBaseName(request.fileName, request.item.title))
                val fadeInMs = (sel.fadeInSec.coerceAtLeast(0f) * 1000f).toLong()
                val fadeOutMs = (sel.fadeOutSec.coerceAtLeast(0f) * 1000f).toLong()
                // FastExporter: whole-file stream copy / AAC sample copy /
                // MP3 raw-frame copy (no re-encode), else optimized
                // transcode; progress is real, not stuck at 0.1f.
                val outFile = FastExporter.export(
                    context = appContext,
                    sourceUri = request.item.uri,
                    sourceFormat = request.item.format,
                    sourceDurationMs = request.item.durationMs,
                    startMs = sel.startMs,
                    endMs = sel.endMs,
                    fadeInMs = fadeInMs,
                    fadeOutMs = fadeOutMs,
                    outBase = base,
                    onProgress = { _exportProgress.value = it }
                )
                _exportProgress.value = 1f
                request.saveToGroup?.takeIf { it.isNotBlank() }?.let { group ->
                    groupStore.createGroup(group)
                    groupStore.addToGroup(group, request.item.id)
                }
                Uri.fromFile(outFile)
            }
            if (result.isFailure) _exportProgress.value = -1f
            result
        }

    override suspend fun setAsDefault(uri: Uri, type: SoundType): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(canWriteSettings()) { "需要先授予修改系统设置权限" }
                val legacyType = type.toLegacy()
                if (uri.scheme == "file") {
                    val file = File(requireNotNull(uri.path) { "导出文件路径为空" })
                    check(file.exists()) { "导出文件不存在" }
                    // Copies into public Ringtones/Notifications/Alarms, flags MediaStore, sets default.
                    RingtoneSetter.setAsDefault(appContext, file, file.nameWithoutExtension, legacyType)
                } else {
                    RingtoneSetter.flagItem(appContext, uri, legacyType)
                    RingtoneSetter.setDefault(appContext, uri, legacyType)
                }
                Unit
            }
        }

    override fun canWriteSettings(): Boolean = RingtoneSetter.canWriteSettings(appContext)

    override fun writeSettingsIntent(): Intent = RingtoneSetter.writeSettingsIntent(appContext)

    // ---------------- mapping & helpers ----------------

    private fun SoundType.toLegacy(): RingtoneSetter.SoundType = when (this) {
        SoundType.RINGTONE -> RingtoneSetter.SoundType.RINGTONE
        SoundType.NOTIFICATION -> RingtoneSetter.SoundType.NOTIFICATION
        SoundType.ALARM -> RingtoneSetter.SoundType.ALARM
    }

    private fun sanitizeBaseName(raw: String, fallbackTitle: String): String {
        return raw.trim().ifEmpty { "${fallbackTitle.trim()}_铃声" }
            .removeSuffix(".m4a").removeSuffix(".M4A")
            .removeSuffix(".mp3").removeSuffix(".MP3")
            .replace(Regex("[\\/:*?\"<>|\\p{Cntrl}]+"), "_")
            .replace(Regex("\\s+"), " ")
            .take(80)
            .ifBlank { "铃声_${System.currentTimeMillis()}" }
    }

    companion object {
        /** Background refresh at most this often; tab switches never rescan. */
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
    }

    /** Unique base (no extension); FastExporter appends the real one. */
    private fun uniqueBase(dir: File, baseName: String): File {
        var candidate = baseName
        var counter = 1
        while (listOf("m4a", "mp3", "flac", "wav", "aac", "ogg")
                .any { File(dir, "$candidate.$it").exists() }
        ) {
            candidate = "${baseName}_$counter"
            counter++
        }
        return File(dir, candidate)
    }
}

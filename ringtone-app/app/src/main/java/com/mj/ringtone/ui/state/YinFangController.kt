// OWNER: frontend
package com.mj.ringtone.ui.state

import android.content.Intent
import com.mj.ringtone.contract.AudioItem
import com.mj.ringtone.contract.ExportRequest
import com.mj.ringtone.contract.LibraryTab
import com.mj.ringtone.contract.PlaybackState
import com.mj.ringtone.contract.RingtoneRepository
import com.mj.ringtone.contract.SoundType
import com.mj.ringtone.contract.TrimSelection
import com.mj.ringtone.ui.theme.YinFangAccentPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 音坊 UI 状态控制器
 *
 * 严格遵守前后端合同：
 * - 不直接调用 MediaStore / MediaPlayer / RingtoneManager
 * - 一律通过注入的 RingtoneRepository 拿数据、发动作
 */
class YinFangController(
    private val repository: RingtoneRepository,
    initialHasPermission: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val _uiState = MutableStateFlow(
        YinFangUiState(
            hasMediaPermission = initialHasPermission,
            groups = mergedGroups()
        )
    )
    val uiState: StateFlow<YinFangUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var waveformJob: Job? = null
    private var exportJob: Job? = null

    init {
        // 确保预设手动分组在仓储中存在
        DEFAULT_MANUAL_GROUPS.forEach { group ->
            runCatching { repository.createGroup(group) }
        }
        _uiState.update { it.copy(groups = mergedGroups()) }

        scope.launch {
            repository.playbackState.collect { state ->
                _uiState.update { it.copy(playbackState = state) }
            }
        }
        if (initialHasPermission) {
            loadLibrary(LibraryTab.ALL)
        }
    }

    private fun mergedGroups(): List<String> {
        val repoGroups = runCatching { repository.groupNames() }.getOrDefault(emptyList())
        return (DEFAULT_MANUAL_GROUPS + repoGroups).distinct()
    }

    private fun computeFiltered(state: YinFangUiState): List<AudioItem> {
        val base = if (state.selectedGroupFilter != null) {
            val memberIds = state.groupMembers[state.selectedGroupFilter].orEmpty()
            state.allItems.filter { memberIds.contains(it.id) }
        } else {
            state.allItems
        }
        val q = state.searchQuery.trim().lowercase()
        val matched = if (q.isEmpty()) {
            base
        } else {
            base.filter { item ->
                item.title.lowercase().contains(q) ||
                    item.artist.lowercase().contains(q) ||
                    item.folder.lowercase().contains(q)
            }
        }
        // 按时间倒序（id 越大越新，最新在前），不按字母序
        return matched.sortedByDescending { it.id }
    }

    // ==================== 权限与音频库 ====================

    fun updateMediaPermission(granted: Boolean) {
        _uiState.update { it.copy(hasMediaPermission = granted) }
        if (granted) {
            loadLibrary(_uiState.value.currentTab)
        } else {
            _uiState.update {
                it.copy(
                    allItems = emptyList(),
                    filteredItems = emptyList(),
                    isLibraryLoading = false,
                    libraryError = null
                )
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        _uiState.update { it.copy(currentTab = tab, selectedGroupFilter = null) }
        if (_uiState.value.hasMediaPermission) {
            loadLibrary(tab)
        }
    }

    fun selectGroupFilter(groupName: String?) {
        _uiState.update { state ->
            val next = state.copy(selectedGroupFilter = groupName)
            next.copy(filteredItems = computeFiltered(next))
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { state ->
            val next = state.copy(searchQuery = query)
            next.copy(filteredItems = computeFiltered(next))
        }
    }

    fun loadLibrary(tab: LibraryTab = _uiState.value.currentTab) {
        scanJob?.cancel()
        scanJob = scope.launch {
            _uiState.update {
                it.copy(
                    isLibraryLoading = true,
                    libraryError = null,
                    groups = mergedGroups()
                )
            }
            val result = runCatching { repository.scanLibrary(tab) }
            result.onSuccess { items ->
                val favs = items.filter { runCatching { repository.isFavorite(it.id) }.getOrDefault(false) }
                    .map { it.id }
                    .toSet()
                _uiState.update { state ->
                    val next = state.copy(
                        allItems = items,
                        favoriteIds = if (tab == LibraryTab.FAVORITES) favs else state.favoriteIds + favs,
                        isLibraryLoading = false,
                        libraryError = null
                    )
                    next.copy(filteredItems = computeFiltered(next))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        allItems = emptyList(),
                        filteredItems = emptyList(),
                        isLibraryLoading = false,
                        libraryError = err.message ?: "扫描音频库失败，请重试"
                    )
                }
            }
        }
    }

    fun toggleFavorite(item: AudioItem) {
        val nowFav = runCatching { repository.toggleFavorite(item.id) }.getOrDefault(false)
        _uiState.update { state ->
            val updatedFavs = if (nowFav) state.favoriteIds + item.id else state.favoriteIds - item.id
            val updatedList = if (state.currentTab == LibraryTab.FAVORITES && !nowFav) {
                state.allItems.filterNot { it.id == item.id }
            } else {
                state.allItems
            }
            val next = state.copy(
                favoriteIds = updatedFavs,
                allItems = updatedList,
                toastMessage = if (nowFav) "已收藏「${item.title}」" else "已取消收藏"
            )
            next.copy(filteredItems = computeFiltered(next))
        }
    }

    fun createGroup(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            showToast("分组名称不能为空")
            return false
        }
        val state = _uiState.value
        val existingDisplayNames = state.groups.map { state.displayGroupName(it) }
        if (existingDisplayNames.contains(trimmed)) {
            showToast("分组「$trimmed」已存在")
            return false
        }
        runCatching { repository.createGroup(trimmed) }
        _uiState.update { s ->
            val updatedGroups = (s.groups + trimmed).distinct()
            s.copy(
                groups = updatedGroups,
                toastMessage = "已创建分组「$trimmed」"
            )
        }
        return true
    }

    fun renameGroup(rawName: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            showToast("分组名称不能为空")
            return false
        }
        runCatching { repository.createGroup(trimmed) }
        _uiState.update { state ->
            val updatedAliases = state.groupAliases + (rawName to trimmed)
            state.copy(
                groupAliases = updatedAliases,
                toastMessage = "分组已重命名为「$trimmed」"
            )
        }
        return true
    }

    fun addItemToGroup(rawGroupName: String, item: AudioItem) {
        val targetName = _uiState.value.displayGroupName(rawGroupName)
        runCatching { repository.createGroup(targetName) }
        runCatching { repository.addToGroup(targetName, item.id) }
        _uiState.update { state ->
            val currentSet = state.groupMembers[rawGroupName].orEmpty()
            val updatedMap = state.groupMembers + (rawGroupName to (currentSet + item.id))
            val next = state.copy(
                groupMembers = updatedMap,
                toastMessage = "已将「${item.title}」加入「$targetName」"
            )
            next.copy(filteredItems = computeFiltered(next))
        }
    }

    // ==================== 剪辑与波形 ====================

    fun selectItemForEditing(item: AudioItem) {
        repository.stop()
        if (item.durationMs <= 0L) {
            _uiState.update {
                it.copy(
                    selectedItem = item,
                    waveformPeaks = emptyList(),
                    isWaveformLoading = false,
                    waveformError = "该文件时长为 0 或可能已损坏，无法剪辑",
                    exportFileName = "${item.title}_铃声",
                    exportStatus = ExportStatus.Idle
                )
            }
            return
        }

        val defaultEnd = minOf(30_000L, item.durationMs)
        val defaultSelection = TrimSelection(
            startMs = 0L,
            endMs = defaultEnd,
            fadeInSec = 0f,
            fadeOutSec = 0f,
            loopPreview = true
        )
        _uiState.update {
            it.copy(
                selectedItem = item,
                waveformPeaks = emptyList(),
                isWaveformLoading = true,
                waveformError = null,
                selection = defaultSelection,
                fadeInEnabled = false,
                fadeOutEnabled = false,
                fadeDurationSec = 1.0f,
                zoomFactor = 1.0f,
                exportFileName = "${item.title}_铃声",
                exportStatus = ExportStatus.Idle
            )
        }

        waveformJob?.cancel()
        waveformJob = scope.launch {
            val result = runCatching { repository.waveformPeaks(item, buckets = 200) }
            result.onSuccess { peaks ->
                _uiState.update {
                    it.copy(
                        waveformPeaks = peaks,
                        isWaveformLoading = false,
                        waveformError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        waveformPeaks = emptyList(),
                        isWaveformLoading = false,
                        waveformError = err.message ?: "波形提取失败"
                    )
                }
            }
        }
    }

    fun updateSelection(startMs: Long, endMs: Long) {
        val item = _uiState.value.selectedItem ?: return
        val maxMs = item.durationMs.coerceAtLeast(1L)
        val minSpan = minOf(500L, maxMs)
        val safeStart = startMs.coerceIn(0L, maxMs - minSpan)
        val safeEnd = endMs.coerceIn(safeStart + minSpan, maxMs)
        _uiState.update {
            it.copy(selection = it.selection.copy(startMs = safeStart, endMs = safeEnd))
        }
    }

    fun nudgeStart(deltaMs: Long) {
        val sel = _uiState.value.selection
        updateSelection(sel.startMs + deltaMs, sel.endMs)
    }

    fun nudgeEnd(deltaMs: Long) {
        val sel = _uiState.value.selection
        updateSelection(sel.startMs, sel.endMs + deltaMs)
    }

    fun toggleLoopPreview(enabled: Boolean) {
        _uiState.update {
            it.copy(selection = it.selection.copy(loopPreview = enabled))
        }
    }

    fun setFadeInEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                fadeInEnabled = enabled,
                selection = state.selection.copy(
                    fadeInSec = if (enabled) state.fadeDurationSec else 0f
                )
            )
        }
    }

    fun setFadeOutEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                fadeOutEnabled = enabled,
                selection = state.selection.copy(
                    fadeOutSec = if (enabled) state.fadeDurationSec else 0f
                )
            )
        }
    }

    fun setFadeDuration(sec: Float) {
        _uiState.update { state ->
            state.copy(
                fadeDurationSec = sec,
                selection = state.selection.copy(
                    fadeInSec = if (state.fadeInEnabled) sec else 0f,
                    fadeOutSec = if (state.fadeOutEnabled) sec else 0f
                )
            )
        }
    }

    fun setZoomFactor(factor: Float) {
        _uiState.update { it.copy(zoomFactor = factor.coerceIn(1f, 4f)) }
    }

    // ==================== 试听控制 ====================

    fun togglePlaySelection() {
        val state = _uiState.value
        val item = state.selectedItem ?: return
        when (state.playbackState) {
            is PlaybackState.Playing -> repository.pause()
            is PlaybackState.Paused, PlaybackState.Idle -> {
                repository.play(item, state.selection)
            }
        }
    }

    fun stopPlayback() {
        repository.stop()
    }

    // ==================== 导出与设铃声 ====================

    fun updateExportFileName(name: String) {
        _uiState.update { it.copy(exportFileName = name, exportStatus = ExportStatus.Idle) }
    }

    fun selectExportMode(mode: ExportMode) {
        _uiState.update { it.copy(exportMode = mode, exportStatus = ExportStatus.Idle) }
    }

    fun selectExportGroup(groupName: String?) {
        _uiState.update { it.copy(exportGroupName = groupName) }
    }

    fun writeSettingsIntent(): Intent = repository.writeSettingsIntent()

    fun exportAndSetAsDefault() {
        val state = _uiState.value
        val item = state.selectedItem ?: run {
            _uiState.update { it.copy(exportStatus = ExportStatus.Error("请先选择要剪辑的音频")) }
            return
        }
        val fileName = state.exportFileName.trim().ifEmpty { "${item.title}_铃声" }
        if (item.durationMs <= 0L || state.selection.durationMs <= 0L) {
            _uiState.update { it.copy(exportStatus = ExportStatus.Error("剪辑选区时长无效，请返回调整")) }
            return
        }

        val targetSoundType = when (state.exportMode) {
            ExportMode.SAVE_ONLY -> null
            ExportMode.SET_RINGTONE -> SoundType.RINGTONE
            ExportMode.SET_NOTIFICATION -> SoundType.NOTIFICATION
            ExportMode.SET_ALARM -> SoundType.ALARM
        }

        if (targetSoundType != null && !repository.canWriteSettings()) {
            _uiState.update {
                it.copy(
                    exportStatus = ExportStatus.NeedWriteSettings(
                        "需要开启「修改系统设置」权限才能直接设为铃声，请点击下方按钮前往开启，或选择「只保存文件」"
                    )
                )
            }
            return
        }

        exportJob?.cancel()
        exportJob = scope.launch {
            repository.stop()
            _uiState.update { it.copy(exportStatus = ExportStatus.Exporting) }

            val groupDisplay = state.exportGroupName?.let { state.displayGroupName(it) }
            val request = ExportRequest(
                item = item,
                selection = state.selection,
                fileName = fileName,
                saveToGroup = groupDisplay
            )
            val exportResult = runCatching { repository.export(request) }
                .getOrElse { Result.failure(it) }

            val exportedUri = exportResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        exportStatus = ExportStatus.Error(
                            "导出失败：${err.message ?: "未知错误"}"
                        )
                    )
                }
                return@launch
            }

            if (targetSoundType == null) {
                _uiState.update {
                    it.copy(
                        exportStatus = ExportStatus.Success(
                            uri = exportedUri,
                            mode = ExportMode.SAVE_ONLY,
                            fileName = "$fileName.m4a"
                        ),
                        toastMessage = "已保存文件：$fileName.m4a"
                    )
                }
                return@launch
            }

            val setResult = runCatching { repository.setAsDefault(exportedUri, targetSoundType) }
                .getOrElse { Result.failure(it) }

            setResult.onSuccess {
                _uiState.update {
                    it.copy(
                        exportStatus = ExportStatus.Success(
                            uri = exportedUri,
                            mode = state.exportMode,
                            fileName = "$fileName.m4a"
                        ),
                        toastMessage = "已设为${soundTypeLabel(targetSoundType)}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        exportStatus = ExportStatus.Error(
                            "已导出文件，但设为默认失败：${err.message ?: "请检查系统权限"}"
                        )
                    )
                }
            }
        }
    }

    // ==================== 设置项（主题色 / 扫描路径） ====================

    fun selectAccentPreset(preset: YinFangAccentPreset) {
        _uiState.update {
            it.copy(
                accentPreset = preset,
                toastMessage = "已切换主题色：${preset.displayName}"
            )
        }
    }

    fun addScanPath(path: String): Boolean {
        val clean = path.trim()
        if (clean.isEmpty()) {
            showToast("扫描路径不能为空")
            return false
        }
        val current = _uiState.value.scanPaths
        if (current.contains(clean)) {
            showToast("该路径已在扫描列表中")
            return false
        }
        _uiState.update {
            it.copy(
                scanPaths = current + clean,
                toastMessage = "已添加扫描路径"
            )
        }
        return true
    }

    fun removeScanPath(path: String) {
        _uiState.update { state ->
            state.copy(
                scanPaths = state.scanPaths.filterNot { it == path },
                toastMessage = "已移除路径"
            )
        }
    }

    fun resetScanPaths() {
        _uiState.update {
            it.copy(
                scanPaths = DEFAULT_SCAN_PATHS,
                toastMessage = "已恢复默认扫描路径"
            )
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}

fun soundTypeLabel(type: SoundType): String = when (type) {
    SoundType.RINGTONE -> "铃声"
    SoundType.NOTIFICATION -> "通知音"
    SoundType.ALARM -> "闹钟"
}

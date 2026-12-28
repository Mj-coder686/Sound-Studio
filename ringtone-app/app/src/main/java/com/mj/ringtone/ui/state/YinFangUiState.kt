// OWNER: frontend
package com.mj.ringtone.ui.state

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.mj.ringtone.contract.AudioItem
import com.mj.ringtone.contract.LibraryTab
import com.mj.ringtone.contract.PlaybackState
import com.mj.ringtone.contract.SoundType
import com.mj.ringtone.contract.TrimSelection
import com.mj.ringtone.ui.theme.YinFangAccentPreset

/** 默认手动分组 */
val DEFAULT_MANUAL_GROUPS = listOf("录音", "音乐", "铃声组", "闹钟组")

/** 默认扫描路径 */
val DEFAULT_SCAN_PATHS = listOf(
    "/storage/emulated/0/Music",
    "/storage/emulated/0/Download",
    "/storage/emulated/0/Recordings"
)

/** 导出模式：支持只保存文件，不强制设为系统铃声 */
enum class ExportMode {
    SAVE_ONLY,
    SET_RINGTONE,
    SET_NOTIFICATION,
    SET_ALARM
}

/**
 * 导出操作反馈状态（成功/失败均明确提示原因，严禁静默）
 */
sealed interface ExportStatus {
    data object Idle : ExportStatus
    data object Exporting : ExportStatus
    data class Success(val uri: Uri, val mode: ExportMode, val fileName: String) : ExportStatus
    data class NeedWriteSettings(val message: String) : ExportStatus
    data class Error(val reason: String) : ExportStatus
}

/**
 * 音坊全局 UI 状态（@Immutable 辅助 Compose 跳过无效重组）
 */
@Immutable
data class YinFangUiState(
    // 音频库
    val currentTab: LibraryTab = LibraryTab.ALL,
    val searchQuery: String = "",
    val allItems: List<AudioItem> = emptyList(),
    val filteredItems: List<AudioItem> = emptyList(),
    val favoriteIds: Set<Long> = emptySet(),
    val groups: List<String> = DEFAULT_MANUAL_GROUPS,
    val groupAliases: Map<String, String> = emptyMap(),
    val groupMembers: Map<String, Set<Long>> = emptyMap(),
    val selectedGroupFilter: String? = null,
    val isLibraryLoading: Boolean = false,
    val libraryError: String? = null,
    val hasMediaPermission: Boolean = true,

    // 当前选中的音频与剪辑状态
    val selectedItem: AudioItem? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val isWaveformLoading: Boolean = false,
    val waveformError: String? = null,
    val selection: TrimSelection = TrimSelection(
        startMs = 0L,
        endMs = 30_000L,
        fadeInSec = 0f,
        fadeOutSec = 0f,
        loopPreview = true
    ),
    val fadeInEnabled: Boolean = false,
    val fadeOutEnabled: Boolean = false,
    val fadeDurationSec: Float = 1.0f,
    val zoomFactor: Float = 1.0f,

    // 播放状态
    val playbackState: PlaybackState = PlaybackState.Idle,

    // 导出状态
    val exportFileName: String = "",
    val exportMode: ExportMode = ExportMode.SET_RINGTONE,
    val exportGroupName: String? = null,
    val exportStatus: ExportStatus = ExportStatus.Idle,

    // 设置状态
    val appVersion: String = "1.0.0",
    val accentPreset: YinFangAccentPreset = YinFangAccentPreset.DEEP_BLUE,
    val scanPaths: List<String> = DEFAULT_SCAN_PATHS,

    // 全局轻提示
    val toastMessage: String? = null
) {
    /** 获取分组展示名称（支持前端手动改名） */
    fun displayGroupName(rawGroup: String): String = groupAliases[rawGroup] ?: rawGroup
}

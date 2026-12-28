// OWNER: frontend
package com.mj.ringtone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mj.ringtone.contract.PlaybackState
import com.mj.ringtone.ui.components.CoverThumbnail
import com.mj.ringtone.ui.components.GlassCard
import com.mj.ringtone.ui.components.InfoBadge
import com.mj.ringtone.ui.components.MiniWaveformPreview
import com.mj.ringtone.ui.components.PrimaryActionButton
import com.mj.ringtone.ui.components.StateNoticeCard
import com.mj.ringtone.ui.components.formatDurationSeconds
import com.mj.ringtone.ui.components.formatTimeWithTenth
import com.mj.ringtone.ui.state.ExportMode
import com.mj.ringtone.ui.state.ExportStatus
import com.mj.ringtone.ui.state.YinFangUiState
import com.mj.ringtone.ui.theme.YinFangColors

/**
 * 屏 ③：导出与设为铃声
 * - 摘要卡含封面、选区起止、已选时长、迷你深色波形预览
 * - 文件名可编辑、格式固定 m4a
 * - 铃声 / 通知音 / 闹钟三选一对勾
 * - 保存到分组选择、试听按钮
 * - 实色深蓝大按钮「设为铃声」，明确展示成功/失败/缺权限反馈
 */
@Composable
fun ExportScreen(
    state: YinFangUiState,
    onBack: () -> Unit,
    onFileNameChange: (String) -> Unit,
    onExportModeSelect: (ExportMode) -> Unit,
    onGroupSelect: (String?) -> Unit,
    onTogglePlay: () -> Unit,
    onExportAndSet: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onPickAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = state.selectedItem
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showGroupPickerDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    val isPlaying = state.playbackState is PlaybackState.Playing

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // 顶部栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleGlassIconButton(
                icon = Icons.Rounded.ChevronLeft,
                contentDescription = "返回剪辑",
                onClick = onBack
            )
            Text(
                text = "导出",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
            Box {
                CircleGlassIconButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "更多选项",
                    onClick = { showMoreMenu = true }
                )
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isPlaying) "停止试听" else "试听剪辑片段") },
                        onClick = {
                            showMoreMenu = false
                            if (item != null) onTogglePlay()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("恢复默认文件名") },
                        onClick = {
                            showMoreMenu = false
                            if (item != null) onFileNameChange("${item.title}_铃声")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("清除分组选择") },
                        onClick = {
                            showMoreMenu = false
                            onGroupSelect(null)
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (item == null) {
            StateNoticeCard(
                icon = Icons.Rounded.GraphicEq,
                title = "还没有可导出的内容",
                description = "请先前往音频库选择素材并完成剪辑。",
                actionText = "前往音频库",
                onAction = onPickAudio
            )
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 摘要卡（含迷你深色波形预览）
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CoverThumbnail(
                        id = item.id,
                        isVideo = item.isVideo,
                        size = 48.dp,
                        cornerRadius = 15.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = YinFangColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${item.folder}${if (item.artist.isNotBlank()) " · ${item.artist}" else ""}",
                            fontSize = 12.sp,
                            color = YinFangColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(YinFangColors.PrimarySoftTint)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = null,
                                tint = YinFangColors.PrimaryDeepBlue,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${formatTimeWithTenth(state.selection.startMs)} - ${formatTimeWithTenth(state.selection.endMs)}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = YinFangColors.PrimaryDeepBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatDurationSeconds(state.selection.durationMs),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = YinFangColors.PrimaryDeepBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 迷你深色波形预览 + 右上角试听按钮叠加
                Box(modifier = Modifier.fillMaxWidth()) {
                    MiniWaveformPreview(
                        peaks = if (state.waveformPeaks.isNotEmpty()) {
                            state.waveformPeaks
                        } else {
                            List(48) { 0.35f }
                        },
                        durationMs = item.durationMs,
                        startMs = state.selection.startMs,
                        endMs = state.selection.endMs
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(YinFangColors.PureWhite.copy(alpha = 0.92f))
                            .clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "暂停试听" else "试听选区",
                            tint = YinFangColors.PrimaryDeepBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 文件名与固定格式 m4a 卡片
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEditNameDialog = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "文件名",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = YinFangColors.TextSecondary,
                        modifier = Modifier.width(64.dp)
                    )
                    Text(
                        text = state.exportFileName.ifBlank { "${item.title}_铃声" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = YinFangColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑文件名",
                        tint = YinFangColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = YinFangColors.GlassBorderSubtle,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "格式",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = YinFangColors.TextSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoBadge(
                            text = "m4a",
                            backgroundColor = YinFangColors.AudioBadgeBg,
                            textColor = YinFangColors.AudioBadgeFg
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "原生支持",
                            fontSize = 11.sp,
                            color = YinFangColors.TextTertiary
                        )
                    }
                }
            }

            // 导出方式：只保存文件 / 铃声 / 通知音 / 闹钟 四选一对勾
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "导出方式",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = YinFangColors.TextSecondary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                SoundTypeOptionRow(
                    icon = Icons.Rounded.SaveAlt,
                    title = "只保存文件",
                    subtitle = "仅导出 m4a 音频，不修改系统铃声",
                    selected = state.exportMode == ExportMode.SAVE_ONLY,
                    onClick = { onExportModeSelect(ExportMode.SAVE_ONLY) }
                )
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = YinFangColors.GlassBorderSubtle
                )
                SoundTypeOptionRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "设为铃声",
                    subtitle = "导出并设为来电铃声",
                    selected = state.exportMode == ExportMode.SET_RINGTONE,
                    onClick = { onExportModeSelect(ExportMode.SET_RINGTONE) }
                )
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = YinFangColors.GlassBorderSubtle
                )
                SoundTypeOptionRow(
                    icon = Icons.Rounded.Notifications,
                    title = "设为通知音",
                    subtitle = "导出并设为消息提醒音",
                    selected = state.exportMode == ExportMode.SET_NOTIFICATION,
                    onClick = { onExportModeSelect(ExportMode.SET_NOTIFICATION) }
                )
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = YinFangColors.GlassBorderSubtle
                )
                SoundTypeOptionRow(
                    icon = Icons.Rounded.Alarm,
                    title = "设为闹钟",
                    subtitle = "导出并设为闹钟响铃音",
                    selected = state.exportMode == ExportMode.SET_ALARM,
                    onClick = { onExportModeSelect(ExportMode.SET_ALARM) }
                )
            }

            // 保存到分组
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showGroupPickerDialog = true },
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(YinFangColors.PrimarySoftTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = "保存到分组",
                            tint = YinFangColors.PrimaryDeepBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "保存到分组",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = YinFangColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = state.exportGroupName?.let { state.displayGroupName(it) } ?: "默认",
                        fontSize = 13.sp,
                        color = YinFangColors.TextTertiary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = YinFangColors.TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 导出状态反馈卡（成功 / 缺权限 / 失败均不静默）
            when (val status = state.exportStatus) {
                is ExportStatus.Success -> {
                    val successTitle = when (status.mode) {
                        ExportMode.SAVE_ONLY -> "已保存音频文件"
                        ExportMode.SET_RINGTONE -> "已设为来电铃声"
                        ExportMode.SET_NOTIFICATION -> "已设为通知音"
                        ExportMode.SET_ALARM -> "已设为闹钟"
                    }
                    FeedbackBanner(
                        icon = Icons.Rounded.CheckCircle,
                        title = successTitle,
                        message = "已导出文件：${status.fileName}",
                        background = YinFangColors.SuccessBg,
                        foreground = YinFangColors.SuccessFg
                    )
                }

                is ExportStatus.NeedWriteSettings -> {
                    FeedbackBanner(
                        icon = Icons.Rounded.Settings,
                        title = "需要开启系统设置权限",
                        message = status.message,
                        background = YinFangColors.WarningBg,
                        foreground = YinFangColors.WarningFg,
                        actionLabel = "前往开启",
                        onAction = onOpenWriteSettings
                    )
                }

                is ExportStatus.Error -> {
                    FeedbackBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        title = "操作未完成",
                        message = status.reason,
                        background = YinFangColors.ErrorBg,
                        foreground = YinFangColors.ErrorFg
                    )
                }

                ExportStatus.Idle, ExportStatus.Exporting -> Unit
            }

            Spacer(modifier = Modifier.height(2.dp))

            val actionLabel = when (state.exportMode) {
                ExportMode.SAVE_ONLY -> "保存音频文件"
                ExportMode.SET_RINGTONE -> "设为铃声"
                ExportMode.SET_NOTIFICATION -> "设为通知音"
                ExportMode.SET_ALARM -> "设为闹钟"
            }

            // 实色深蓝主操作按钮
            PrimaryActionButton(
                text = if (state.exportStatus is ExportStatus.Exporting) {
                    "正在处理…"
                } else {
                    actionLabel
                },
                loading = state.exportStatus is ExportStatus.Exporting,
                onClick = onExportAndSet
            )
        }
    }

    if (showEditNameDialog) {
        EditFileNameDialog(
            initialName = state.exportFileName,
            onConfirm = {
                onFileNameChange(it)
                showEditNameDialog = false
            },
            onDismiss = { showEditNameDialog = false }
        )
    }

    if (showGroupPickerDialog) {
        GroupPickerDialog(
            groups = state.groups,
            displayNameProvider = { state.displayGroupName(it) },
            selectedGroup = state.exportGroupName,
            onSelect = {
                onGroupSelect(it)
                showGroupPickerDialog = false
            },
            onDismiss = { showGroupPickerDialog = false }
        )
    }
}

@Composable
private fun SoundTypeOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (selected) YinFangColors.PrimarySoftTint else YinFangColors.GlassTrack
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) YinFangColors.PrimaryDeepBlue else YinFangColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = YinFangColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = YinFangColors.TextTertiary
            )
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) YinFangColors.PrimaryDeepBlue else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (selected) YinFangColors.PrimaryDeepBlue else YinFangColors.TextTertiary.copy(alpha = 0.55f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已选中",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun FeedbackBanner(
    icon: ImageVector,
    title: String,
    message: String,
    background: Color,
    foreground: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = foreground,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = foreground
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = message,
            fontSize = 12.sp,
            color = foreground.copy(alpha = 0.9f),
            lineHeight = 18.sp
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = actionLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.PrimaryDeepBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
    }
}

@Composable
private fun EditFileNameDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YinFangColors.PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "修改文件名",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                suffix = { Text(".m4a", color = YinFangColors.TextTertiary) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft.trim()) }) {
                Text("确定", color = YinFangColors.PrimaryDeepBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = YinFangColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun GroupPickerDialog(
    groups: List<String>,
    displayNameProvider: (String) -> String,
    selectedGroup: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YinFangColors.PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "选择保存分组",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupOptionItem(
                    label = "默认（不分组）",
                    selected = selectedGroup == null,
                    onClick = { onSelect(null) }
                )
                groups.forEach { name ->
                    GroupOptionItem(
                        label = displayNameProvider(name),
                        selected = selectedGroup == name,
                        onClick = { onSelect(name) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = YinFangColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun GroupOptionItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) YinFangColors.PrimarySoftTint else YinFangColors.GlassTrack)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) YinFangColors.PrimaryDeepBlue else YinFangColors.TextPrimary
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "已选中",
                tint = YinFangColors.PrimaryDeepBlue,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

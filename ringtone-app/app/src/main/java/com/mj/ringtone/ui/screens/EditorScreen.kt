// OWNER: frontend
package com.mj.ringtone.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mj.ringtone.contract.PlaybackState
import com.mj.ringtone.ui.components.CoverThumbnail
import com.mj.ringtone.ui.components.GlassCard
import com.mj.ringtone.ui.components.GlassChipButton
import com.mj.ringtone.ui.components.LoadingStateCard
import com.mj.ringtone.ui.components.PrimaryActionButton
import com.mj.ringtone.ui.components.StateNoticeCard
import com.mj.ringtone.ui.components.WaveformTrimView
import com.mj.ringtone.ui.components.formatDurationSeconds
import com.mj.ringtone.ui.components.formatTimeWithTenth
import com.mj.ringtone.ui.state.YinFangUiState
import com.mj.ringtone.ui.theme.TimeCodeTextStyle
import com.mj.ringtone.ui.theme.YinFangColors

private val fadeDurations = listOf(0.5f, 1.0f, 2.0f, 3.0f)
private val zoomLevels = listOf(1.0f, 1.5f, 2.0f, 3.0f)

/**
 * 屏 ②：波形剪辑
 * - 深色小衬底整合波形 + 双手柄 + 起止微调 + 已选时长胶囊
 * - 试听播放/暂停、循环试听开关、缩放档位
 * - 淡入/淡出开关 + 0.5 / 1.0 / 2.0 / 3.0 秒档位
 * - 实色深蓝主按钮「下一步：导出」
 */
@Composable
fun EditorScreen(
    state: YinFangUiState,
    onBack: () -> Unit,
    onSelectionChange: (Long, Long) -> Unit,
    onNudgeStart: (Long) -> Unit,
    onNudgeEnd: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: (Boolean) -> Unit,
    onFadeInToggle: (Boolean) -> Unit,
    onFadeOutToggle: (Boolean) -> Unit,
    onFadeDurationSelect: (Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onNextToExport: () -> Unit,
    onPickAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = state.selectedItem
    var showMenu by remember { mutableStateOf(false) }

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
                contentDescription = "返回音频库",
                onClick = onBack
            )
            Text(
                text = "波形剪辑",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
            Box {
                CircleGlassIconButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "更多选项",
                    onClick = { showMenu = true }
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    zoomLevels.forEach { z ->
                        DropdownMenuItem(
                            text = { Text("波形缩放 ${if (z == 1f) "1x" else "${z}x"}") },
                            onClick = {
                                onZoomChange(z)
                                showMenu = false
                            }
                        )
                    }
                    if (item != null && item.durationMs > 0L) {
                        DropdownMenuItem(
                            text = { Text("重置为前 30 秒") },
                            onClick = {
                                onSelectionChange(0L, minOf(30_000L, item.durationMs))
                                showMenu = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (item == null) {
            StateNoticeCard(
                icon = Icons.Rounded.GraphicEq,
                title = "还没有选择音频",
                description = "请先从音频库中选择一首音频或视频来开始剪辑。",
                actionText = "去选择音频",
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
            // 顶部歌曲摘要卡
            GlassCard(
                shape = RoundedCornerShape(22.dp),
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
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "总时长",
                            fontSize = 11.sp,
                            color = YinFangColors.TextTertiary
                        )
                        Text(
                            text = item.formattedDuration,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = YinFangColors.TextPrimary
                        )
                    }
                }
            }

            // 深色波形编辑主卡（呼应参考图核心视觉焦点）
            when {
                state.isWaveformLoading -> {
                    LoadingStateCard(message = "正在提取音频波形…")
                }

                state.waveformError != null -> {
                    StateNoticeCard(
                        icon = Icons.Rounded.ErrorOutline,
                        title = "无法加载波形",
                        description = state.waveformError,
                        iconTint = YinFangColors.ErrorFg,
                        iconBackground = YinFangColors.ErrorBg,
                        actionText = "返回音频库",
                        onAction = onBack
                    )
                }

                else -> {
                    val playheadMs = when (val p = state.playbackState) {
                        is PlaybackState.Playing -> p.positionMs
                        is PlaybackState.Paused -> p.positionMs
                        PlaybackState.Idle -> null
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(YinFangColors.WaveformSurface)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        // 首尾总时长标注
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "00:00",
                                fontSize = 11.sp,
                                color = YinFangColors.TextTertiary
                            )
                            Text(
                                text = "缩放 ${if (state.zoomFactor == 1f) "1x" else "${state.zoomFactor}x"}",
                                fontSize = 11.sp,
                                color = YinFangColors.WaveformSelectedBar,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val nextIdx = (zoomLevels.indexOf(state.zoomFactor) + 1) % zoomLevels.size
                                        onZoomChange(zoomLevels[nextIdx])
                                    }
                                    .padding(horizontal = 8.dp, vertical = 1.dp)
                            )
                            Text(
                                text = item.formattedDuration,
                                fontSize = 11.sp,
                                color = YinFangColors.TextTertiary
                            )
                        }

                        // 波形视图（支持双手柄拖动）
                        WaveformTrimView(
                            peaks = state.waveformPeaks,
                            durationMs = item.durationMs,
                            startMs = state.selection.startMs,
                            endMs = state.selection.endMs,
                            playheadMs = playheadMs,
                            zoomFactor = state.zoomFactor,
                            onSelectionChange = onSelectionChange,
                            modifier = Modifier.height(144.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // 起止时间与 ±0.1 秒微调行
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            NudgeButton(text = "−", onClick = { onNudgeStart(-100L) })

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatTimeWithTenth(state.selection.startMs),
                                    style = TimeCodeTextStyle.copy(color = Color.White, fontSize = 15.sp)
                                )
                                Text(
                                    text = "起始 · ±0.1s",
                                    fontSize = 10.sp,
                                    color = YinFangColors.TextTertiary,
                                    modifier = Modifier.clickable { onNudgeStart(100L) }
                                )
                            }

                            Icon(
                                imageVector = Icons.Rounded.ArrowForward,
                                contentDescription = "至",
                                tint = YinFangColors.WaveformSelectedBar,
                                modifier = Modifier.size(16.dp)
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatTimeWithTenth(state.selection.endMs),
                                    style = TimeCodeTextStyle.copy(color = Color.White, fontSize = 15.sp)
                                )
                                Text(
                                    text = "结束 · ±0.1s",
                                    fontSize = 10.sp,
                                    color = YinFangColors.TextTertiary,
                                    modifier = Modifier.clickable { onNudgeEnd(-100L) }
                                )
                            }

                            NudgeButton(text = "+", onClick = { onNudgeEnd(100L) })
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // 已选时长胶囊（居中）
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(YinFangColors.PrimarySoftTint)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = YinFangColors.PrimaryDeepBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "已选 ${formatDurationSeconds(state.selection.durationMs)}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = YinFangColors.PrimaryDeepBlue
                                )
                            }
                        }
                    }

                    // 试听播放卡片
                    val isPlaying = state.playbackState is PlaybackState.Playing
                    val progress = when (val p = state.playbackState) {
                        is PlaybackState.Playing -> computeSelectionProgress(
                            p.positionMs, state.selection.startMs, state.selection.endMs
                        )
                        is PlaybackState.Paused -> computeSelectionProgress(
                            p.positionMs, state.selection.startMs, state.selection.endMs
                        )
                        PlaybackState.Idle -> 0f
                    }
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .shadow(
                                        elevation = 8.dp,
                                        shape = CircleShape,
                                        ambientColor = YinFangColors.PrimaryDeepBlue.copy(alpha = 0.25f),
                                        spotColor = YinFangColors.PrimaryDeepBlue.copy(alpha = 0.25f)
                                    )
                                    .clip(CircleShape)
                                    .background(YinFangColors.PrimaryDeepBlue)
                                    .clickable(onClick = onTogglePlay),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "暂停试听" else "开始试听",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isPlaying) "正在试听选区" else "试听播放",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = YinFangColors.TextPrimary
                                    )
                                    // 循环试听胶囊开关
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (state.selection.loopPreview) {
                                                    YinFangColors.PrimarySoftTint
                                                } else {
                                                    YinFangColors.GlassTrack
                                                }
                                            )
                                            .clickable { onToggleLoop(!state.selection.loopPreview) }
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Repeat,
                                            contentDescription = "循环试听",
                                            tint = if (state.selection.loopPreview) {
                                                YinFangColors.PrimaryDeepBlue
                                            } else {
                                                YinFangColors.TextTertiary
                                            },
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "循环",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (state.selection.loopPreview) {
                                                YinFangColors.PrimaryDeepBlue
                                            } else {
                                                YinFangColors.TextTertiary
                                            }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = YinFangColors.PrimaryDeepBlue,
                                    trackColor = YinFangColors.GlassTrack
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatTimeWithTenth(state.selection.startMs),
                                        fontSize = 11.sp,
                                        color = YinFangColors.TextTertiary
                                    )
                                    Text(
                                        text = formatTimeWithTenth(state.selection.endMs),
                                        fontSize = 11.sp,
                                        color = YinFangColors.TextTertiary
                                    )
                                }
                            }
                        }
                    }

                    // 淡入淡出设置卡片
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        ToggleOptionRow(
                            label = "淡入",
                            checked = state.fadeInEnabled,
                            onCheckedChange = onFadeInToggle
                        )
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = YinFangColors.GlassBorderSubtle
                        )
                        ToggleOptionRow(
                            label = "淡出",
                            checked = state.fadeOutEnabled,
                            onCheckedChange = onFadeOutToggle
                        )
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = YinFangColors.GlassBorderSubtle
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "淡入 / 淡出时长",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = YinFangColors.TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            fadeDurations.forEach { sec ->
                                val label = if (sec == sec.toInt().toFloat()) {
                                    "${sec.toInt()}.0 秒"
                                } else {
                                    "$sec 秒"
                                }
                                GlassChipButton(
                                    text = label,
                                    selected = state.fadeDurationSec == sec,
                                    onClick = { onFadeDurationSelect(sec) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // 实色深蓝主操作按钮
                    PrimaryActionButton(
                        text = "下一步：导出",
                        onClick = onNextToExport,
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CircleGlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(38.dp)
            .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                ambientColor = YinFangColors.GlassShadow,
                spotColor = YinFangColors.GlassShadow
            )
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = YinFangColors.GlassCardStrong,
        border = BorderStroke(1.dp, YinFangColors.GlassBorderLight)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = YinFangColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun NudgeButton(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.92f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = YinFangColors.WaveformSurface
        )
    }
}

@Composable
private fun ToggleOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = YinFangColors.TextPrimary
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = YinFangColors.PrimaryDeepBlue,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = YinFangColors.GlassTrack,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

private fun computeSelectionProgress(positionMs: Long, startMs: Long, endMs: Long): Float {
    val span = (endMs - startMs).coerceAtLeast(1L)
    return ((positionMs - startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
}

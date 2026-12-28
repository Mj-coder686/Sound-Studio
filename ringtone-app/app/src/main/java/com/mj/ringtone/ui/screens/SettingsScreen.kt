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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mj.ringtone.ui.components.GlassCard
import com.mj.ringtone.ui.components.PrimaryActionButton
import com.mj.ringtone.ui.state.YinFangUiState
import com.mj.ringtone.ui.theme.YinFangAccentPreset
import com.mj.ringtone.ui.theme.YinFangColors

private val suggestedScanDirs = listOf(
    "/storage/emulated/0/Music",
    "/storage/emulated/0/Download",
    "/storage/emulated/0/Recordings",
    "/storage/emulated/0/Ringtones",
    "/storage/emulated/0/Sounds"
)

/**
 * 音坊设置页（版本号 / 主题色 / 手动指定扫描路径入口）
 */
@Composable
fun SettingsScreen(
    state: YinFangUiState,
    onBack: () -> Unit,
    onSelectAccent: (YinFangAccentPreset) -> Unit,
    onAddScanPath: (String) -> Boolean,
    onRemoveScanPath: (String) -> Unit,
    onResetScanPaths: () -> Unit,
    onRescanNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddPathDialog by remember { mutableStateOf(false) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer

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
                text = "设置",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
            Spacer(modifier = Modifier.size(38.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 主题色卡片
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                elevation = 6.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(primarySoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "主题点缀色",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = YinFangColors.TextPrimary
                        )
                        Text(
                            text = "保持极简偏白玻璃基底，仅调整主按钮与高亮色",
                            fontSize = 12.sp,
                            color = YinFangColors.TextTertiary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YinFangAccentPreset.entries.forEach { preset ->
                        val selected = state.accentPreset == preset
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) preset.softTint else YinFangColors.GlassTrack)
                                .border(
                                    width = if (selected) 1.5.dp else 0.dp,
                                    color = if (selected) preset.primaryDeep else Color.Transparent,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSelectAccent(preset) }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(preset.primaryDeep),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "当前选中",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = preset.displayName,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) preset.primaryDeep else YinFangColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // 2. 扫描路径手动指定入口
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                elevation = 6.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(primarySoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "扫描路径设置",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = YinFangColors.TextPrimary
                            )
                            Text(
                                text = "手动指定本地音频扫描目录",
                                fontSize = 12.sp,
                                color = YinFangColors.TextTertiary
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onResetScanPaths,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "恢复默认路径",
                                tint = YinFangColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { showAddPathDialog = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "添加路径",
                                tint = primaryColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (state.scanPaths.isEmpty()) {
                    Text(
                        text = "当前未指定任何路径，点击右上角 + 添加或恢复默认。",
                        fontSize = 13.sp,
                        color = YinFangColors.TextTertiary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.scanPaths.forEach { path ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(YinFangColors.GlassTrack)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = path,
                                    fontSize = 13.sp,
                                    color = YinFangColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveScanPath(path) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "移除路径",
                                        tint = YinFangColors.TextTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                PrimaryActionButton(
                    text = "立即按路径重新扫描",
                    onClick = onRescanNow
                )
            }

            // 3. 版本号与关于卡片
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                elevation = 4.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(primarySoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "关于音坊",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = YinFangColors.TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.6.dp, color = YinFangColors.GlassBorderSubtle)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "当前版本",
                        fontSize = 14.sp,
                        color = YinFangColors.TextSecondary
                    )
                    Text(
                        text = "v${state.appVersion}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = YinFangColors.TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "默认导出格式",
                        fontSize = 14.sp,
                        color = YinFangColors.TextSecondary
                    )
                    Text(
                        text = "m4a（原生支持）",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = YinFangColors.TextPrimary
                    )
                }
            }
        }
    }

    if (showAddPathDialog) {
        AddScanPathDialog(
            existingPaths = state.scanPaths,
            onConfirm = { path ->
                if (onAddScanPath(path)) {
                    showAddPathDialog = false
                }
            },
            onDismiss = { showAddPathDialog = false }
        )
    }
}

@Composable
private fun AddScanPathDialog(
    existingPaths: List<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("/storage/emulated/0/") }
    val primaryColor = MaterialTheme.colorScheme.primary

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YinFangColors.PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "手动指定扫描路径",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("/storage/emulated/0/Music", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "常用目录快捷填充：",
                    fontSize = 12.sp,
                    color = YinFangColors.TextTertiary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestedScanDirs.filterNot { existingPaths.contains(it) }.forEach { dir ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(YinFangColors.GlassTrack)
                                .clickable { draft = dir }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = dir,
                                fontSize = 12.sp,
                                color = YinFangColors.TextPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) {
                Text("添加", color = primaryColor, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = YinFangColors.TextSecondary)
            }
        }
    )
}

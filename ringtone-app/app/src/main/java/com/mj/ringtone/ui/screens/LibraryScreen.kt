// OWNER: frontend
package com.mj.ringtone.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mj.ringtone.contract.AudioItem
import com.mj.ringtone.contract.LibraryTab
import com.mj.ringtone.ui.components.CoverThumbnail
import com.mj.ringtone.ui.components.GlassCard
import com.mj.ringtone.ui.components.GlassSegmentedControl
import com.mj.ringtone.ui.components.InfoBadge
import com.mj.ringtone.ui.components.LoadingStateCard
import com.mj.ringtone.ui.components.StateNoticeCard
import com.mj.ringtone.ui.state.YinFangUiState
import com.mj.ringtone.ui.theme.YinFangColors

private val libraryTabs = listOf(LibraryTab.ALL, LibraryTab.AUDIO, LibraryTab.FAVORITES)
private val rowTopShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
private val rowBottomShape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
private val rowSingleShape = RoundedCornerShape(22.dp)
private val rowMiddleShape = RoundedCornerShape(0.dp)

/**
 * 屏 ①：音频库（音坊）
 * - 分段控件：全部 / 音频 / 收藏（已去掉视频标签）
 * - 手动分组筛选条：录音 / 音乐 / 铃声组 / 闹钟组 / 自定义组
 * - 120Hz 滚动优化：LazyColumn 原生 itemsIndexed + key + contentType，列表项零离屏阴影
 */
@Composable
fun LibraryScreen(
    state: YinFangUiState,
    onTabSelected: (LibraryTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectGroupFilter: (String?) -> Unit,
    onItemClick: (AudioItem) -> Unit,
    onToggleFavorite: (AudioItem) -> Unit,
    onCreateGroup: (String) -> Boolean,
    onRenameGroup: (String, String) -> Boolean,
    onAddItemToGroup: (String, AudioItem) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onRetryScan: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showGroupDialog by remember { mutableStateOf(false) }
    var itemForGroupAssign by remember { mutableStateOf<AudioItem?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // 顶部品牌栏：圆角音符 + 「音坊」 + 右侧设置按钮
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(primarySoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = "音坊",
                        tint = primaryColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "音坊",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = YinFangColors.TextPrimary,
                    letterSpacing = (-0.3).sp
                )
            }

            Surface(
                modifier = Modifier
                    .size(38.dp)
                    .clickable(onClick = onOpenSettings),
                shape = CircleShape,
                color = YinFangColors.GlassCardStrong,
                border = BorderStroke(1.dp, YinFangColors.GlassBorderLight)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "设置",
                        tint = YinFangColors.TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 白色玻璃搜索胶囊
        GlassSearchField(
            query = state.searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = "搜索铃声、歌名或来源"
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 分段控件：全部 / 音频 / 收藏
        GlassSegmentedControl(
            items = libraryTabs,
            selectedItem = if (state.currentTab == LibraryTab.VIDEO) LibraryTab.ALL else state.currentTab,
            labelProvider = { tab ->
                when (tab) {
                    LibraryTab.ALL -> "全部"
                    LibraryTab.AUDIO -> "音频"
                    LibraryTab.FAVORITES -> "收藏"
                    LibraryTab.VIDEO -> "全部"
                }
            },
            onItemSelected = onTabSelected
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 手动分组快速筛选条（录音 / 音乐 / 铃声组 / 闹钟组 / 自定义）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GroupFilterChip(
                text = "不限分组",
                selected = state.selectedGroupFilter == null,
                onClick = { onSelectGroupFilter(null) }
            )
            state.groups.forEach { rawGroup ->
                GroupFilterChip(
                    text = state.displayGroupName(rawGroup),
                    selected = state.selectedGroupFilter == rawGroup,
                    onClick = {
                        onSelectGroupFilter(
                            if (state.selectedGroupFilter == rawGroup) null else rawGroup
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 懒加载列表（每条音频独立 Item，零离屏阴影，保障 120Hz 满帧）
        val filtered = state.filteredItems
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 106.dp)
        ) {
            when {
                !state.hasMediaPermission -> {
                    item(key = "permission_notice", contentType = "notice") {
                        StateNoticeCard(
                            icon = Icons.Rounded.Lock,
                            title = "需要读取媒体权限",
                            description = "请授予音频读取权限，音坊将为您扫描本地可剪辑的素材。",
                            actionText = "前往授权",
                            onAction = onRequestMediaPermission
                        )
                    }
                }

                state.isLibraryLoading -> {
                    item(key = "loading_card", contentType = "loading") {
                        LoadingStateCard(message = "正在扫描本地音频…")
                    }
                }

                state.libraryError != null -> {
                    item(key = "error_card", contentType = "notice") {
                        StateNoticeCard(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "扫描遇到问题",
                            description = state.libraryError,
                            iconTint = YinFangColors.ErrorFg,
                            iconBackground = YinFangColors.ErrorBg,
                            actionText = "重新扫描",
                            onAction = onRetryScan
                        )
                    }
                }

                filtered.isEmpty() -> {
                    item(key = "empty_card", contentType = "empty") {
                        if (state.selectedGroupFilter != null) {
                            EmptyHintCard(
                                title = "「${state.displayGroupName(state.selectedGroupFilter)}」还没有音频",
                                subtitle = "点击列表右侧文件夹图标，或长按音频即可加入分组"
                            )
                        } else if (state.currentTab == LibraryTab.FAVORITES) {
                            EmptyHintCard(
                                title = "收藏还是空的，点星标添加",
                                subtitle = "在列表中点 ☆ 即可收藏到这里"
                            )
                        } else if (state.searchQuery.isNotBlank()) {
                            EmptyHintCard(
                                title = "未找到匹配的内容",
                                subtitle = "换个关键词试试看"
                            )
                        } else {
                            StateNoticeCard(
                                icon = Icons.Rounded.FolderOpen,
                                title = "暂未发现音频文件",
                                description = "请确认手机内已有 mp3、m4a、wav 等音频文件，或在设置中指定扫描路径。",
                                actionText = "重新扫描",
                                onAction = onRetryScan
                            )
                        }
                    }
                }

                else -> {
                    itemsIndexed(
                        items = filtered,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "audio_row" }
                    ) { index, item ->
                        val shape = when {
                            filtered.size == 1 -> rowSingleShape
                            index == 0 -> rowTopShape
                            index == filtered.lastIndex -> rowBottomShape
                            else -> rowMiddleShape
                        }
                        AudioListRow(
                            item = item,
                            isFavorite = state.favoriteIds.contains(item.id),
                            shape = shape,
                            showDivider = index < filtered.lastIndex,
                            onClick = { onItemClick(item) },
                            onToggleFavorite = { onToggleFavorite(item) },
                            onAssignGroup = { itemForGroupAssign = item }
                        )
                    }
                }
            }

            item(key = "spacer_group", contentType = "spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }

            // 手动分组管理入口卡
            item(key = "group_entry", contentType = "group_entry") {
                GroupEntryCard(
                    groupCount = state.groups.size,
                    onClick = { showGroupDialog = true }
                )
            }

            if (state.hasMediaPermission &&
                !state.isLibraryLoading &&
                state.currentTab == LibraryTab.ALL &&
                state.selectedGroupFilter == null &&
                state.favoriteIds.isEmpty()
            ) {
                item(key = "spacer_empty_fav", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
                item(key = "empty_fav_hint", contentType = "empty") {
                    EmptyHintCard(
                        title = "收藏还是空的，点星标添加",
                        subtitle = "在列表中点 ☆ 即可收藏到这里"
                    )
                }
            }
        }
    }

    if (showGroupDialog) {
        GroupManagerDialog(
            state = state,
            onCreateGroup = onCreateGroup,
            onRenameGroup = onRenameGroup,
            onAddItemToGroup = onAddItemToGroup,
            onFilterByGroup = { raw ->
                onSelectGroupFilter(raw)
                showGroupDialog = false
            },
            onDismiss = { showGroupDialog = false }
        )
    }

    itemForGroupAssign?.let { targetItem ->
        AssignItemToGroupDialog(
            item = targetItem,
            state = state,
            onAssign = { rawGroup ->
                onAddItemToGroup(rawGroup, targetItem)
                itemForGroupAssign = null
            },
            onDismiss = { itemForGroupAssign = null }
        )
    }
}

@Composable
private fun GroupFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) primaryColor else YinFangColors.GlassCardStrong)
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else YinFangColors.GlassBorderSubtle,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else YinFangColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun GlassSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String
) {
    val shape = RoundedCornerShape(18.dp)
    val primaryColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(YinFangColors.GlassCardStrong)
            .border(1.dp, YinFangColors.GlassBorderLight, shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "搜索",
            tint = YinFangColors.TextTertiary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 14.sp,
                    color = YinFangColors.TextTertiary
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 14.sp,
                    color = YinFangColors.TextPrimary
                ),
                cursorBrush = SolidColor(primaryColor),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清除搜索",
                    tint = YinFangColors.TextTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioListRow(
    item: AudioItem,
    isFavorite: Boolean,
    shape: RoundedCornerShape,
    showDivider: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAssignGroup: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer
    val subtitleText = remember(item.id, item.folder, item.artist) {
        if (item.artist.isNotBlank()) "${item.folder} · ${item.artist}" else item.folder
    }
    val durationLabel = remember(item.id, item.durationMs) {
        if (item.durationMs > 0L) item.formattedDuration else "损坏"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(YinFangColors.PureWhite)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onAssignGroup
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverThumbnail(
                id = item.id,
                isVideo = item.isVideo,
                size = 46.dp,
                cornerRadius = 14.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = YinFangColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    fontSize = 12.sp,
                    color = YinFangColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = durationLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (item.durationMs > 0L) YinFangColors.TextSecondary else YinFangColors.ErrorFg
                )
                Spacer(modifier = Modifier.height(4.dp))
                InfoBadge(
                    text = item.format.lowercase(),
                    backgroundColor = primarySoft,
                    textColor = primaryColor
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAssignGroup),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CreateNewFolder,
                    contentDescription = "加入分组",
                    tint = YinFangColors.TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                    tint = if (isFavorite) primaryColor else YinFangColors.TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = YinFangColors.GlassBorderSubtle
            )
        }
    }
}

@Composable
private fun GroupEntryCard(
    groupCount: Int,
    onClick: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = "分组管理",
                    tint = primaryColor,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "手动分组管理",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = YinFangColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "共 $groupCount 个分组 · 支持新建、改名与添加音频",
                    fontSize = 12.sp,
                    color = YinFangColors.TextTertiary
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "打开分组管理",
                tint = YinFangColors.TextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EmptyHintCard(
    title: String,
    subtitle: String
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(primarySoft.copy(alpha = 0.42f))
            .border(
                width = 1.dp,
                color = primaryColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(vertical = 24.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(YinFangColors.PureWhite.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.StarOutline,
                    contentDescription = null,
                    tint = primaryColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = YinFangColors.TextTertiary
            )
        }
    }
}

@Composable
private fun GroupManagerDialog(
    state: YinFangUiState,
    onCreateGroup: (String) -> Boolean,
    onRenameGroup: (String, String) -> Boolean,
    onAddItemToGroup: (String, AudioItem) -> Unit,
    onFilterByGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newGroupName by remember { mutableStateOf("") }
    var renamingRawGroup by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var addingToRawGroup by remember { mutableStateOf<String?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YinFangColors.PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "手动分组管理",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = YinFangColors.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        placeholder = { Text("输入新分组名", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                if (onCreateGroup(newGroupName)) {
                                    newGroupName = ""
                                }
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = primaryColor
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "新建分组",
                                tint = YinFangColors.PureWhite
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.groups.forEach { rawName ->
                        val displayName = state.displayGroupName(rawName)
                        val count = state.groupMembers[rawName]?.size ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(YinFangColors.GlassTrack)
                                .clickable { onFilterByGroup(rawName) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = YinFangColors.TextPrimary
                                )
                                Text(
                                    text = "$count 首音频 · 点击筛选",
                                    fontSize = 11.sp,
                                    color = YinFangColors.TextTertiary
                                )
                            }
                            IconButton(
                                onClick = {
                                    renamingRawGroup = rawName
                                    renameDraft = displayName
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "改名",
                                    tint = YinFangColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { addingToRawGroup = rawName },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "加入音频",
                                    tint = primaryColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = primaryColor, fontWeight = FontWeight.SemiBold)
            }
        }
    )

    renamingRawGroup?.let { rawGroup ->
        AlertDialog(
            onDismissRequest = { renamingRawGroup = null },
            containerColor = YinFangColors.PureWhite,
            shape = RoundedCornerShape(22.dp),
            title = { Text("重命名分组", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onRenameGroup(rawGroup, renameDraft)) {
                            renamingRawGroup = null
                        }
                    }
                ) {
                    Text("保存", color = primaryColor, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingRawGroup = null }) {
                    Text("取消", color = YinFangColors.TextSecondary)
                }
            }
        )
    }

    addingToRawGroup?.let { rawGroup ->
        val groupLabel = state.displayGroupName(rawGroup)
        val existingIds = state.groupMembers[rawGroup].orEmpty()
        AlertDialog(
            onDismissRequest = { addingToRawGroup = null },
            containerColor = YinFangColors.PureWhite,
            shape = RoundedCornerShape(22.dp),
            title = { Text("将音频加入「$groupLabel」", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                if (state.allItems.isEmpty()) {
                    Text("暂无可选音频，请先扫描本地音频。", fontSize = 13.sp, color = YinFangColors.TextTertiary)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            items = state.allItems,
                            key = { _, item -> item.id }
                        ) { _, item ->
                            val added = existingIds.contains(item.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (added) MaterialTheme.colorScheme.primaryContainer else YinFangColors.GlassTrack)
                                    .clickable { onAddItemToGroup(rawGroup, item) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    fontSize = 14.sp,
                                    color = YinFangColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (added) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "已加入",
                                        tint = primaryColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addingToRawGroup = null }) {
                    Text("关闭", color = primaryColor)
                }
            }
        )
    }
}

@Composable
private fun AssignItemToGroupDialog(
    item: AudioItem,
    state: YinFangUiState,
    onAssign: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YinFangColors.PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "将「${item.title}」加入分组",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.groups.forEach { rawGroup ->
                    val displayName = state.displayGroupName(rawGroup)
                    val alreadyIn = state.groupMembers[rawGroup]?.contains(item.id) == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (alreadyIn) MaterialTheme.colorScheme.primaryContainer else YinFangColors.GlassTrack)
                            .clickable { onAssign(rawGroup) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = displayName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (alreadyIn) primaryColor else YinFangColors.TextPrimary
                        )
                        if (alreadyIn) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已在分组",
                                tint = primaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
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

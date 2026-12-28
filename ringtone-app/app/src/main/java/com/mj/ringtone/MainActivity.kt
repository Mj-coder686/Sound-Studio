package com.mj.ringtone

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Dark, clean theme. NOTE for Gemini (freecode) refinement pass:
// waveform editor + list polish live in this file; visual tokens below.
private val Bg = Color(0xFF0E1116)
private val Card = Color(0xFF171C26)
private val Accent = Color(0xFF7C5CFF)
private val Accent2 = Color(0xFF2DD4BF)
private val TextMain = Color(0xFFF2F4F8)
private val TextDim = Color(0xFF9AA3B2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent, background = Bg, surface = Card,
                    onBackground = TextMain, onSurface = TextMain
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Bg) { App() }
            }
        }
    }
}

private enum class GroupMode(val label: String) {
    ALL("全部"), FOLDER("文件夹"), FORMAT("格式"),
    FAVORITE("收藏"), CUSTOM("我的分组"), VIDEO("视频提声")
}

@Composable
private fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { GroupStore(context) }

    var granted by remember { mutableStateOf(hasMediaPermission(context)) }
    var items by remember { mutableStateOf<List<AudioItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(GroupMode.ALL) }
    var query by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(store.getFavorites()) }
    var groups by remember { mutableStateOf(store.getAllGroups()) }
    var editing by remember { mutableStateOf<AudioItem?>(null) }

    fun refresh() {
        if (!granted) return
        loading = true
        scope.launch {
            items = withContext(Dispatchers.IO) { AudioScanner.scanAll(context) }
            favorites = store.getFavorites()
            groups = store.getAllGroups()
            loading = false
        }
    }
    LaunchedEffect(granted) { refresh() }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> granted = result.values.any { it } }

    val current = editing
    if (current != null) {
        EditorScreen(
            item = current,
            onBack = { editing = null },
            onDone = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("铃声剪刀", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TextMain)
        Text("纯本地 · 无广告 · 无账号", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))

        if (!granted) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Card),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("需要读取手机里的音频和视频", color = TextMain, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("只在本机扫描和剪辑，不上传任何文件。", color = TextDim, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { launcher.launch(mediaPermissions()) }) {
                        Text("授权并扫描")
                    }
                }
            }
            return@Column
        }

        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("搜索标题 / 文件夹") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GroupMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(m.label, fontSize = 12.sp) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (loading) "扫描中…" else "共 ${items.size} 个媒体文件",
                color = TextDim, fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { refresh() }) {
                Icon(Icons.Default.Refresh, "重新扫描", tint = TextDim)
            }
        }

        val filtered = items.filter {
            query.isBlank() || it.title.contains(query, true) ||
                it.folder.contains(query, true)
        }
        val grouped: Map<String, List<AudioItem>> = when (mode) {
            GroupMode.ALL -> mapOf("全部音频与视频" to filtered)
            GroupMode.FOLDER -> AudioScanner.groupByFolder(filtered)
            GroupMode.FORMAT -> AudioScanner.groupByFormat(filtered)
            GroupMode.FAVORITE -> mapOf("收藏" to filtered.filter { it.id in favorites })
            GroupMode.VIDEO -> mapOf("视频（提取声音）" to filtered.filter { it.isVideo })
            GroupMode.CUSTOM -> {
                if (groups.isEmpty()) mapOf("还没有分组，长按文件右上角菜单添加" to emptyList())
                else groups.mapValues { (_, ids) -> filtered.filter { it.id in ids } }
            }
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            grouped.forEach { (title, list) ->
                item(key = "h-$title") {
                    Text(
                        "$title · ${list.size}",
                        color = Accent2, fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                    )
                }
                items(list, key = { "${it.isVideo}-${it.id}" }) { item ->
                    AudioRow(
                        item = item,
                        isFavorite = item.id in favorites,
                        groupNames = groups.keys.toList(),
                        onClick = { editing = item },
                        onToggleFavorite = {
                            store.toggleFavorite(item.id)
                            favorites = store.getFavorites()
                        },
                        onAddToGroup = { name ->
                            store.addToGroup(name, item.id)
                            groups = store.getAllGroups()
                            Toast.makeText(context, "已加入「$name」", Toast.LENGTH_SHORT).show()
                        },
                        onCreateGroup = { name ->
                            store.createGroup(name)
                            store.addToGroup(name, item.id)
                            groups = store.getAllGroups()
                            Toast.makeText(context, "已建分组「$name」", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioRow(
    item: AudioItem,
    isFavorite: Boolean,
    groupNames: List<String>,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToGroup: (String) -> Unit,
    onCreateGroup: (String) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var newGroupDialog by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Card).clickable { onClick() }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                .background(Accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (item.isVideo) Icons.Default.Movie else Icons.Default.MusicNote,
                null, tint = Accent
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title, color = TextMain, maxLines = 1,
                overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium
            )
            Text(
                "${item.format.uppercase()} · ${item.formattedDuration} · ${item.formattedSize} · ${item.folder}",
                color = TextDim, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                "收藏", tint = if (isFavorite) Color(0xFFFFC24B) else TextDim
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Default.MoreVert, "更多", tint = TextDim)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                groupNames.forEach { name ->
                    DropdownMenuItem(
                        text = { Text("加入分组：$name") },
                        onClick = { menuOpen = false; onAddToGroup(name) }
                    )
                }
                DropdownMenuItem(
                    text = { Text("新建分组并加入") },
                    onClick = { menuOpen = false; newGroupDialog = true }
                )
            }
        }
    }
    if (newGroupDialog) {
        AlertDialog(
            onDismissRequest = { newGroupDialog = false },
            title = { Text("新建分组") },
            text = {
                OutlinedTextField(
                    value = newGroupName, onValueChange = { newGroupName = it },
                    placeholder = { Text("例如：来电铃声候选") }, singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newGroupName.isNotBlank()) onCreateGroup(newGroupName.trim())
                    newGroupDialog = false; newGroupName = ""
                }) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { newGroupDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun EditorScreen(item: AudioItem, onBack: () -> Unit, onDone: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val durationMs = maxOf(item.durationMs, 1L)
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(minOf(durationMs, 30_000L)) }
    var peaks by remember { mutableStateOf(FloatArray(240)) }
    var playing by remember { mutableStateOf(false) }
    var fadeIn by remember { mutableStateOf(true) }
    var fadeOut by remember { mutableStateOf(true) }
    var fadeSec by remember { mutableFloatStateOf(1f) }
    var exportName by remember { mutableStateOf(item.title.take(30) + "_铃声") }
    var busy by remember { mutableStateOf(false) }
    val player = remember { MediaPlayer() }

    DisposableEffect(Unit) { onDispose { runCatching { player.release() } } }
    LaunchedEffect(item.id) {
        peaks = withContext(Dispatchers.IO) {
            AudioEngine.waveformPeaks(context, item.uri, durationMs)
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            if (runCatching { player.currentPosition }.getOrDefault(0) >= endMs) {
                runCatching { player.pause() }
                playing = false
            }
            delay(120)
        }
    }

    fun togglePlay() {
        if (playing) {
            runCatching { player.pause() }; playing = false; return
        }
        runCatching {
            player.reset()
            player.setDataSource(context, item.uri)
            player.prepare()
            player.seekTo(startMs.toInt())
            player.start()
            playing = true
        }.onFailure { onDone("试听失败：${it.message}") }
    }

    fun export(action: (File) -> String) {
        if (busy) return
        busy = true
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val safe = exportName.ifBlank { "ringtone" }
                        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    val out = File(context.cacheDir, "exports/$safe.m4a")
                    AudioEngine.transcodeTrim(
                        context, item.uri, startMs, endMs,
                        fadeInMs = if (fadeIn) (fadeSec * 1000).toLong() else 0,
                        fadeOutMs = if (fadeOut) (fadeSec * 1000).toLong() else 0,
                        outputFile = out
                    )
                    action(out)
                }.getOrElse { "失败：${it.message}" }
            }
            busy = false
            onDone(msg)
        }
    }

    fun setAs(type: RingtoneSetter.SoundType, label: String) {
        if (!RingtoneSetter.canWriteSettings(context)) {
            context.startActivity(RingtoneSetter.writeSettingsIntent(context))
            onDone("请先允许「修改系统设置」，回来再点一次设为$label")
            return
        }
        export { file ->
            RingtoneSetter.setAsDefault(context, file, exportName, type)
            "已设为$label 🎵"
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp)
            .verticalScrollSafe()
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = TextMain)
            }
            Column {
                Text(
                    item.title, color = TextMain, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${item.format.uppercase()} · 总时长 ${item.formattedDuration}" +
                        if (item.isVideo) " · 视频提声" else "",
                    color = TextDim, fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        WaveformSelector(
            peaks = peaks,
            startFrac = startMs.toFloat() / durationMs,
            endFrac = endMs.toFloat() / durationMs,
            onStartChange = { f ->
                startMs = (f * durationMs).toLong().coerceIn(0, endMs - 500)
            },
            onEndChange = { f ->
                endMs = (f * durationMs).toLong().coerceIn(startMs + 500, durationMs)
            }
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TimeField("开始(秒)", startMs / 1000f) { sec ->
                startMs = (sec * 1000).toLong().coerceIn(0, endMs - 500)
            }
            Text(
                "选段 ${"%.1f".format((endMs - startMs) / 1000f)} 秒",
                color = Accent2, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            TimeField("结束(秒)", endMs / 1000f) { sec ->
                endMs = (sec * 1000).toLong().coerceIn(startMs + 500, durationMs)
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { togglePlay() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text(if (playing) "暂停试听" else "试听选段")
        }
        Spacer(Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Card),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("淡入", color = TextMain, modifier = Modifier.weight(1f))
                    Switch(checked = fadeIn, onCheckedChange = { fadeIn = it })
                    Spacer(Modifier.width(16.dp))
                    Text("淡出", color = TextMain)
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = fadeOut, onCheckedChange = { fadeOut = it })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("淡化时长", color = TextDim, fontSize = 13.sp)
                    listOf(0.5f, 1f, 2f).forEach { sec ->
                        FilterChip(
                            selected = fadeSec == sec,
                            onClick = { fadeSec = sec },
                            label = { Text("${sec}秒") }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = exportName, onValueChange = { exportName = it },
                    label = { Text("导出名称") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("剪辑导出中…", color = TextDim)
            }
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = {
                export { file -> saveToMusic(context, file, exportName) }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("导出 m4a 到音乐库") }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { setAs(RingtoneSetter.SoundType.RINGTONE, "铃声") },
                enabled = !busy, modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("设为铃声") }
            OutlinedButton(
                onClick = { setAs(RingtoneSetter.SoundType.NOTIFICATION, "通知音") },
                enabled = !busy, modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("通知音") }
            OutlinedButton(
                onClick = { setAs(RingtoneSetter.SoundType.ALARM, "闹钟") },
                enabled = !busy, modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("闹钟") }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun TimeField(label: String, seconds: Float, onChange: (Float) -> Unit) {
    var text by remember(seconds) { mutableStateOf("%.1f".format(seconds)) }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = v
            v.toFloatOrNull()?.let(onChange)
        },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        modifier = Modifier.width(104.dp)
    )
}

@Composable
private fun WaveformSelector(
    peaks: FloatArray,
    startFrac: Float,
    endFrac: Float,
    onStartChange: (Float) -> Unit,
    onEndChange: (Float) -> Unit
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(150.dp)
            .clip(RoundedCornerShape(16.dp)).background(Card)
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val startState by rememberUpdatedState(startFrac)
        val endState by rememberUpdatedState(endFrac)
        val onStartState by rememberUpdatedState(onStartChange)
        val onEndState by rememberUpdatedState(onEndChange)
        Canvas(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 18.dp)) {
            val n = peaks.size
            if (n == 0) return@Canvas
            val barW = size.width / n
            for (i in 0 until n) {
                val frac = i.toFloat() / n
                val h = maxOf(4f, peaks[i] * size.height)
                val inSel = frac in startFrac..endFrac
                drawLine(
                    color = if (inSel) Accent else Color(0xFF3A4256),
                    start = Offset(i * barW + barW / 2, (size.height - h) / 2),
                    end = Offset(i * barW + barW / 2, (size.height + h) / 2),
                    strokeWidth = maxOf(2f, barW * 0.55f)
                )
            }
        }
        // Start handle
        Box(
            Modifier.offset(x = (maxWidth * startFrac) - 11.dp)
                .width(22.dp).fillMaxHeight()
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures { change, drag ->
                        change.consume()
                        onStartState(
                            (startState + drag / widthPx).coerceIn(0f, 1f)
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.width(5.dp).fillMaxHeight(0.86f)
                    .clip(RoundedCornerShape(3.dp)).background(Accent2)
            )
        }
        // End handle
        Box(
            Modifier.offset(x = (maxWidth * endFrac) - 11.dp)
                .width(22.dp).fillMaxHeight()
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures { change, drag ->
                        change.consume()
                        onEndState((endState + drag / widthPx).coerceIn(0f, 1f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.width(5.dp).fillMaxHeight(0.86f)
                    .clip(RoundedCornerShape(3.dp)).background(Accent2)
            )
        }
    }
}

private fun saveToMusic(
    context: android.content.Context, file: File, title: String
): String {
    val values = ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, "${title.ifBlank { "ringtone" }}.m4a")
        put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
        put(MediaStore.Audio.Media.TITLE, title)
        put(MediaStore.Audio.Media.IS_MUSIC, 1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
                MediaStore.Audio.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MUSIC + "/铃声剪刀"
            )
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
    }
    val uri = context.contentResolver.insert(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values
    ) ?: return "导出失败：无法写入音乐库"
    context.contentResolver.openOutputStream(uri)?.use { out ->
        file.inputStream().use { it.copyTo(out) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
    }
    return "已导出到 音乐/铃声剪刀 🎵"
}

private fun mediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun hasMediaPermission(context: android.content.Context): Boolean =
    mediaPermissions().any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

@Composable
private fun Modifier.verticalScrollSafe(): Modifier {
    val state = androidx.compose.foundation.rememberScrollState()
    return this.then(androidx.compose.foundation.verticalScroll(state))
}

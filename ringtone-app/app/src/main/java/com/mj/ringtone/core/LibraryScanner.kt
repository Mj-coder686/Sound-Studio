// OWNER: backend
package com.mj.ringtone.core

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.net.URLDecoder
import com.mj.ringtone.contract.AudioItem
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2 library scanner: audio only, damaged filtered, disk+memory cache,
 * plus known music-app download folders and user-picked custom folders
 * (files MediaStore may not have indexed yet, e.g. fresh NetEase/Kugou
 * downloads). Blocking; call off-main.
 */
class LibraryScanner(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    // v3 cache: carries modifiedMs and time-desc order; old v2 (title order) ignored.
    private val cacheFile = File(appContext.filesDir, "library_cache_v3.json")

    @Volatile private var memory: List<AudioItem>? = null
    @Volatile private var memoryModified: Map<Long, Long> = emptyMap()
    @Volatile var lastScanAtMs: Long = 0L
        private set

    /** Cached list if any (memory, else disk). Never scans. */
    @Synchronized
    fun cached(): List<AudioItem>? {
        memory?.let { return it }
        val disk = readDiskCache() ?: return null
        memory = disk.first
        memoryModified = disk.second
        lastScanAtMs = disk.third
        return disk.first
    }

    /** Full rescan and cache write. */
    @Synchronized
    fun scanFresh(): List<AudioItem> {
        val media = scanMediaStoreAudio()
        val knownPaths = media.mapNotNull { it.third }.toHashSet()
        val knownKeys = media.map { keyOf(it.first) }.toHashSet()
        val extra = scanExtraFolders(knownPaths, knownKeys)
        val merged = (media + extra).distinctBy { it.first.uri.toString() }
        // v3: newest first (modified time desc), title only as tiebreak.
        val sorted = merged.sortedWith(
            compareByDescending<Pair<AudioItem, Long>> { it.second }
                .thenBy { it.first.title.lowercase() }
        )
        val all = sorted.map { it.first }
        memory = all
        memoryModified = sorted.associate { it.first.id to it.second }
        lastScanAtMs = System.currentTimeMillis()
        writeDiskCache(all, memoryModified, lastScanAtMs)
        return all
    }

    fun invalidate() {
        synchronized(this) {
            memory = null; memoryModified = emptyMap(); lastScanAtMs = 0L
            // v3: also drop disk cache, else cached() resurrects the old
            // list and a just-added manual path appears to do nothing.
            runCatching { cacheFile.delete() }
        }
    }

    // ---------------- custom scan paths (settings UI) ----------------

    /** Persisted manual scan paths, in the order the user added them. */
    fun customScanPaths(): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_PATHS_JSON, null)
        if (raw != null) {
            return try {
                val arr = JSONArray(raw)
                List(arr.length()) { arr.optString(it) }.filter { it.isNotEmpty() }
            } catch (_: Throwable) { emptyList() }
        }
        // Migrate v2 StringSet (unordered) on first read.
        val old = prefs.getStringSet(KEY_CUSTOM_PATHS, emptySet())!!.sorted()
        if (old.isNotEmpty()) saveCustomScanPaths(old)
        return old
    }

    private fun saveCustomScanPaths(paths: List<String>) {
        // commit(), not apply(): apply() is async and a process kill right
        // after adding a path in settings lost it (v2 bug report).
        prefs.edit().putString(KEY_CUSTOM_PATHS_JSON, JSONArray(paths).toString())
            .remove(KEY_CUSTOM_PATHS).commit()
    }

    /**
     * Normalize + persist a manual path. Accepts plain paths, file:// URIs,
     * /sdcard/... shorthand and SAF content:// tree URIs from a folder
     * picker. Scoped storage makes File.exists() false for other apps'
     * folders on Android 13+, so an absolute /storage path is accepted and
     * resolved at scan time (direct walk, else MediaStore DATA prefix).
     * Returns false only for empty/garbage input.
     */
    fun addCustomScanPath(path: String): Boolean {
        val normalized = normalizePath(path) ?: return false
        val list = customScanPaths().toMutableList()
        if (normalized !in list) list.add(normalized)
        saveCustomScanPaths(list)
        invalidate()
        return true
    }

    fun removeCustomScanPath(path: String) {
        val normalized = normalizePath(path) ?: path
        saveCustomScanPaths(customScanPaths().filter { it != normalized && it != path })
        invalidate()
    }

    private fun normalizePath(raw: String): String? {
        var p = raw.trim().trim('"', '\'')
        if (p.isEmpty()) return null
        if (p.startsWith("content://")) return p
        if (p.startsWith("file://")) {
            p = try { URLDecoder.decode(Uri.parse(p).path ?: return null, "UTF-8") }
                catch (_: Throwable) { return null }
        }
        if (p == "/sdcard" || p.startsWith("/sdcard/")) {
            p = "/storage/emulated/0" + p.removePrefix("/sdcard")
        }
        if (!p.startsWith("/")) return null
        if (p.length > 1) p = p.trimEnd('/')
        return p
    }

    // ---------------- MediaStore (audio only) ----------------

    /**
     * Items with modified time (ms) and DATA path (for dedupe).
     * v3: DATE_MODIFIED DESC from the provider; no cursor.use lambda and
     * no continue inside it (Kotlin 2.0.20 experimental-feature error) --
     * plain try/finally + if-guards.
     */
    private fun scanMediaStoreAudio(
        pathPrefix: String? = null
    ): List<Triple<AudioItem, Long, String?>> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.TITLE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ARTIST,
            "bucket_display_name",
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_ADDED
        )
        var selection = "${MediaStore.Audio.Media.DURATION} > 1000 AND " +
            "${MediaStore.MediaColumns.SIZE} > 10240 AND " +
            "${MediaStore.MediaColumns.MIME_TYPE} LIKE 'audio/%'"
        var args: Array<String>? = null
        if (pathPrefix != null) {
            selection += " AND ${MediaStore.MediaColumns.DATA} LIKE ?"
            args = arrayOf(pathPrefix.trimEnd('/') + "/%")
        }
        val cursor = try {
            appContext.contentResolver.query(
                collection, projection, selection, args,
                MediaStore.MediaColumns.DATE_MODIFIED + " DESC"
            )
        } catch (_: Throwable) { null } ?: return emptyList()

        val out = ArrayList<Triple<AudioItem, Long, String?>>()
        try {
            fun idx(name: String) = cursor.getColumnIndex(name)
            val iId = idx(MediaStore.MediaColumns._ID)
            if (iId >= 0) {
                val iTitle = idx(MediaStore.MediaColumns.TITLE)
                val iName = idx(MediaStore.MediaColumns.DISPLAY_NAME)
                val iMime = idx(MediaStore.MediaColumns.MIME_TYPE)
                val iSize = idx(MediaStore.MediaColumns.SIZE)
                val iDur = idx(MediaStore.Audio.Media.DURATION)
                val iArtist = idx(MediaStore.Audio.Media.ARTIST)
                val iBucket = idx("bucket_display_name")
                val iData = idx(MediaStore.MediaColumns.DATA)
                val iModified = idx(MediaStore.MediaColumns.DATE_MODIFIED)
                val iAdded = idx(MediaStore.MediaColumns.DATE_ADDED)
                fun str(i: Int) =
                    if (i >= 0 && !cursor.isNull(i)) cursor.getString(i)?.trim().orEmpty() else ""
                fun lng(i: Int) = if (i >= 0 && !cursor.isNull(i)) cursor.getLong(i) else 0L

                while (cursor.moveToNext()) {
                    val duration = lng(iDur)
                    val size = lng(iSize)
                    val dataPath = str(iData)
                    val name = str(iName).ifEmpty { File(dataPath).name }
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val title = str(iTitle).ifEmpty { name.substringBeforeLast('.') }
                    val damaged = duration <= 1000L || size <= 10240L ||
                        ext in VIDEO_EXTS || ext in ENCRYPTED_EXTS ||
                        (ext.isNotEmpty() && ext !in AUDIO_EXTS) || title.isEmpty()
                    if (!damaged) {
                        val artist = str(iArtist).takeUnless { it == "<unknown>" }.orEmpty()
                        val folder = str(iBucket).ifEmpty {
                            File(dataPath).parentFile?.name.orEmpty()
                        }
                        val id = cursor.getLong(iId)
                        // DATE_MODIFIED/ADDED are seconds since epoch.
                        val modifiedMs = maxOf(lng(iModified), lng(iAdded)) * 1000L
                        out.add(
                            Triple(
                                AudioItem(
                                    id = id,
                                    uri = ContentUris.withAppendedId(collection, id),
                                    title = title,
                                    artist = artist,
                                    durationMs = duration,
                                    sizeBytes = size,
                                    folder = folder,
                                    format = ext.ifEmpty {
                                        str(iMime).substringAfter('/')
                                    }.uppercase(),
                                    isVideo = false
                                ),
                                modifiedMs,
                                dataPath.takeIf { it.isNotEmpty() }
                            )
                        )
                    }
                }
            }
        } finally {
            cursor.close()
        }
        return out
    }

    // ---------------- extra folders (music apps + custom) ----------------

    private fun scanExtraFolders(
        knownPaths: Set<String>,
        knownKeys: Set<String>
    ): List<Pair<AudioItem, Long>> {
        val root = Environment.getExternalStorageDirectory()
        val fileDirs = (KNOWN_RELATIVE_DIRS.map { File(root, it).absolutePath } +
            customScanPaths().filter { !it.startsWith("content://") })
            .distinct()
        val out = ArrayList<Pair<AudioItem, Long>>()
        val seenKeys = knownKeys.toMutableSet()
        fun offer(item: AudioItem, modifiedMs: Long) {
            if (keyOf(item) !in seenKeys) {
                seenKeys.add(keyOf(item))
                out.add(item to modifiedMs)
            }
        }
        for (dirPath in fileDirs) {
            val dir = File(dirPath)
            val files = when {
                dir.isFile -> listOf(dir)
                dir.isDirectory -> walkAudio(dir, MAX_DEPTH)
                else -> emptyList()
            }
            if (files.isEmpty()) {
                // Scoped storage: direct walk of another app's folder is
                // blocked on Android 13+, but MediaStore knows the files.
                // This is what makes a manual path actually take effect.
                for (row in scanMediaStoreAudio(pathPrefix = dirPath)) {
                    if (row.third == null || row.third !in knownPaths) {
                        offer(row.first, row.second)
                    }
                }
            } else {
                for (file in files) {
                    if (file.absolutePath !in knownPaths) {
                        val item = probeFile(file)
                        if (item != null) offer(item, file.lastModified())
                    }
                }
            }
        }
        // SAF folder-picker paths (content:// tree URIs).
        for (uriString in customScanPaths().filter { it.startsWith("content://") }) {
            for (row in scanDocumentTree(Uri.parse(uriString))) {
                offer(row.first, row.second)
            }
        }
        return out
    }

    /** Walk a SAF tree/document URI via DocumentsContract (no extra deps). */
    private fun scanDocumentTree(treeUri: Uri): List<Pair<AudioItem, Long>> {
        val out = ArrayList<Pair<AudioItem, Long>>()
        try {
            val rootDocId = if (DocumentsContract.isTreeUri(treeUri)) {
                DocumentsContract.getTreeDocumentId(treeUri)
            } else {
                DocumentsContract.getDocumentId(treeUri)
            }
            walkDocument(treeUri, rootDocId, MAX_DEPTH, out)
        } catch (_: Throwable) { /* permission revoked etc: skip */ }
        return out
    }

    private fun walkDocument(
        treeUri: Uri, docId: String, depth: Int,
        out: MutableList<Pair<AudioItem, Long>>
    ) {
        if (depth < 0) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val cursor = try {
            appContext.contentResolver.query(childrenUri, projection, null, null, null)
        } catch (_: Throwable) { null } ?: return
        try {
            while (cursor.moveToNext()) {
                val childId = cursor.getString(0) ?: ""
                val name = cursor.getString(1).orEmpty()
                val mime = cursor.getString(2).orEmpty()
                val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                val modified = if (cursor.isNull(4)) 0L else cursor.getLong(4)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walkDocument(treeUri, childId, depth - 1, out)
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext in AUDIO_EXTS && size > 10240L && childId.isNotEmpty()) {
                        val docUri = DocumentsContract
                            .buildDocumentUriUsingTree(treeUri, childId)
                        val item = probeUri(docUri, name, size)
                        if (item != null) out.add(item to modified)
                    }
                }
            }
        } finally {
            cursor.close()
        }
    }

    private fun probeUri(uri: Uri, name: String, size: Long): AudioItem? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (duration <= 1000L) {
                null
            } else {
                AudioItem(
                    id = -(uri.toString().hashCode().toLong() and 0x7fffffffL) - 1L,
                    uri = uri,
                    title = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.trim()?.takeIf { it.isNotEmpty() }
                        ?: name.substringBeforeLast('.'),
                    artist = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.trim()?.takeUnless { it == "<unknown>" }.orEmpty(),
                    durationMs = duration,
                    sizeBytes = size,
                    folder = "手动路径",
                    format = name.substringAfterLast('.', "").uppercase(),
                    isVideo = false
                )
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun walkAudio(dir: File, depth: Int): List<File> {
        if (depth < 0) return emptyList()
        val children = try { dir.listFiles() } catch (_: Throwable) { null }
            ?: return emptyList()
        val out = ArrayList<File>()
        for (child in children) {
            when {
                child.isDirectory -> out.addAll(walkAudio(child, depth - 1))
                child.isFile && child.extension.lowercase() in AUDIO_EXTS &&
                    child.length() > 10240L -> out.add(child)
            }
        }
        return out
    }

    private fun probeFile(file: File): AudioItem? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (duration <= 1000L) {
                null // damaged / not really audio
            } else {
                val title = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.trim()?.takeIf { it.isNotEmpty() }
                    ?: file.nameWithoutExtension
                val artist = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.trim()?.takeUnless { it == "<unknown>" }.orEmpty()
                AudioItem(
                    // Stable negative id: cannot collide with MediaStore ids.
                    id = -(file.absolutePath.hashCode().toLong() and 0x7fffffffL) - 1L,
                    uri = Uri.fromFile(file),
                    title = title,
                    artist = artist,
                    durationMs = duration,
                    sizeBytes = file.length(),
                    folder = file.parentFile?.name.orEmpty(),
                    format = file.extension.uppercase(),
                    isVideo = false
                )
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun keyOf(item: AudioItem): String =
        "${item.title.lowercase()}|${item.durationMs / 1000}|${item.sizeBytes}"

    // ---------------- disk cache ----------------

    private fun writeDiskCache(items: List<AudioItem>, modified: Map<Long, Long>, atMs: Long) {
        try {
            val arr = JSONArray()
            for (it in items) {
                arr.put(JSONObject().apply {
                    put("id", it.id); put("uri", it.uri.toString())
                    put("title", it.title); put("artist", it.artist)
                    put("durationMs", it.durationMs); put("sizeBytes", it.sizeBytes)
                    put("folder", it.folder); put("format", it.format)
                    put("modifiedMs", modified[it.id] ?: 0L)
                })
            }
            val root = JSONObject().apply { put("at", atMs); put("items", arr) }
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(cacheFile)
        } catch (_: Throwable) { /* cache is best-effort */ }
    }

    private fun readDiskCache(): Triple<List<AudioItem>, Map<Long, Long>, Long>? {
        return try {
            if (!cacheFile.exists()) return null
            val root = JSONObject(cacheFile.readText())
            val arr = root.getJSONArray("items")
            val items = ArrayList<AudioItem>(arr.length())
            val modified = HashMap<Long, Long>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items.add(
                    AudioItem(
                        id = o.getLong("id"),
                        uri = Uri.parse(o.getString("uri")),
                        title = o.optString("title"),
                        artist = o.optString("artist"),
                        durationMs = o.optLong("durationMs"),
                        sizeBytes = o.optLong("sizeBytes"),
                        folder = o.optString("folder"),
                        format = o.optString("format"),
                        isVideo = false
                    )
                )
                modified[o.getLong("id")] = o.optLong("modifiedMs", 0L)
            }
            // Keep time-desc even if an older cache slipped through.
            val order = items.sortedByDescending { modified[it.id] ?: 0L }
            Triple(order, modified, root.optLong("at", 0L))
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val PREFS = "yinfang_library"
        private const val KEY_CUSTOM_PATHS = "custom_scan_paths"
        private const val KEY_CUSTOM_PATHS_JSON = "custom_scan_paths_json"
        private const val MAX_DEPTH = 4

        private val AUDIO_EXTS = setOf(
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "amr", "awb", "wma", "ape", "aiff"
        )
        private val VIDEO_EXTS = setOf("mp4", "m4v", "mov", "mkv", "avi", "webm", "3gp", "ts")
        // Encrypted music-app caches cannot be played/trimmed; never list them.
        private val ENCRYPTED_EXTS = setOf(
            "kgm", "kgma", "ncm", "qmc0", "qmc3", "qmcflac", "qmcogg", "mgg", "mflac", "bkcmp3"
        )

        // Known download folders of common music apps (relative to storage root).
        private val KNOWN_RELATIVE_DIRS = listOf(
            "kgmusic/download", "kugou/download", "KuGou", "Music/kgmusic",
            "netease/cloudmusic/Music", "netease/cloudmusic/Download",
            "CloudMusic", "Music/CloudMusic",
            "QQMusic", "qqmusic/download", "Tencent/QQMusic", "Music/QQMusic",
            "Music", "Download",
            // Android/data locations (walk may be blocked; MediaStore
            // prefix fallback in scanExtraFolders covers these).
            "Android/data/com.netease.cloudmusic/files/Music",
            "Android/data/com.kugou.android/files/kgmusic/download",
            "Android/data/com.tencent.qqmusic/files/QQMusic"
        )
    }
}

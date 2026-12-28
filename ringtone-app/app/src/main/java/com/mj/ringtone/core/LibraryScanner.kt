// OWNER: backend
package com.mj.ringtone.core

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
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
    private val cacheFile = File(appContext.filesDir, "library_cache_v2.json")

    @Volatile private var memory: List<AudioItem>? = null
    @Volatile var lastScanAtMs: Long = 0L
        private set

    /** Cached list if any (memory, else disk). Never scans. */
    @Synchronized
    fun cached(): List<AudioItem>? {
        memory?.let { return it }
        val disk = readDiskCache() ?: return null
        memory = disk.first
        lastScanAtMs = disk.second
        return disk.first
    }

    /** Full rescan and cache write. */
    @Synchronized
    fun scanFresh(): List<AudioItem> {
        val media = scanMediaStoreAudio()
        val knownPaths = media.mapNotNull { it.second }.toHashSet()
        val knownKeys = media.map { keyOf(it.first) }.toHashSet()
        val extra = scanExtraFolders(knownPaths, knownKeys)
        val all = (media.map { it.first } + extra)
            .distinctBy { it.uri.toString() }
            .sortedBy { it.title.lowercase() }
        memory = all
        lastScanAtMs = System.currentTimeMillis()
        writeDiskCache(all, lastScanAtMs)
        return all
    }

    fun invalidate() {
        synchronized(this) { memory = null; lastScanAtMs = 0L }
    }

    // ---------------- custom scan paths (settings UI) ----------------

    fun customScanPaths(): List<String> =
        prefs.getStringSet(KEY_CUSTOM_PATHS, emptySet())!!.sorted()

    /** Returns false if path does not exist. Caller should refresh after. */
    fun addCustomScanPath(path: String): Boolean {
        val f = File(path.trim())
        if (!f.exists()) return false
        val set = customScanPaths().toMutableSet()
        set.add(f.absolutePath)
        prefs.edit().putStringSet(KEY_CUSTOM_PATHS, set).apply()
        invalidate()
        return true
    }

    fun removeCustomScanPath(path: String) {
        val set = customScanPaths().toMutableSet()
        set.remove(path)
        prefs.edit().putStringSet(KEY_CUSTOM_PATHS, set).apply()
        invalidate()
    }

    // ---------------- MediaStore (audio only) ----------------

    /** Returns items paired with their DATA path (for dedupe), path may be null. */
    private fun scanMediaStoreAudio(): List<Pair<AudioItem, String?>> {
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
            MediaStore.MediaColumns.DATA
        )
        // Damaged/placeholder rows: no duration or tiny size. Video never queried.
        val selection = "${MediaStore.Audio.Media.DURATION} > 1000 AND " +
            "${MediaStore.MediaColumns.SIZE} > 10240 AND " +
            "${MediaStore.MediaColumns.MIME_TYPE} LIKE 'audio/%'"
        val cursor = try {
            appContext.contentResolver.query(
                collection, projection, selection, null,
                MediaStore.MediaColumns.TITLE + " COLLATE NOCASE ASC"
            )
        } catch (_: Throwable) { null } ?: return emptyList()

        val out = ArrayList<Pair<AudioItem, String?>>()
        cursor.use { c ->
            fun idx(name: String) = c.getColumnIndex(name)
            val iId = idx(MediaStore.MediaColumns._ID)
            if (iId < 0) return emptyList()
            val iTitle = idx(MediaStore.MediaColumns.TITLE)
            val iName = idx(MediaStore.MediaColumns.DISPLAY_NAME)
            val iMime = idx(MediaStore.MediaColumns.MIME_TYPE)
            val iSize = idx(MediaStore.MediaColumns.SIZE)
            val iDur = idx(MediaStore.Audio.Media.DURATION)
            val iArtist = idx(MediaStore.Audio.Media.ARTIST)
            val iBucket = idx("bucket_display_name")
            val iData = idx(MediaStore.MediaColumns.DATA)
            fun str(i: Int) = if (i >= 0 && !c.isNull(i)) c.getString(i)?.trim().orEmpty() else ""
            fun lng(i: Int) = if (i >= 0 && !c.isNull(i)) c.getLong(i) else 0L

            while (c.moveToNext()) {
                val duration = lng(iDur)
                val size = lng(iSize)
                if (duration <= 1000L || size <= 10240L) continue // damaged
                val dataPath = str(iData)
                val name = str(iName).ifEmpty { File(dataPath).name }
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in VIDEO_EXTS || ext in ENCRYPTED_EXTS) continue
                if (ext.isNotEmpty() && ext !in AUDIO_EXTS) continue
                val title = str(iTitle).ifEmpty { name.substringBeforeLast('.') }
                    .ifEmpty { continue }
                val artist = str(iArtist).takeUnless { it == "<unknown>" }.orEmpty()
                val folder = str(iBucket).ifEmpty {
                    File(dataPath).parentFile?.name.orEmpty()
                }
                val id = c.getLong(iId)
                out.add(
                    AudioItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = title,
                        artist = artist,
                        durationMs = duration,
                        sizeBytes = size,
                        folder = folder,
                        format = ext.ifEmpty { str(iMime).substringAfter('/') }.uppercase(),
                        isVideo = false
                    ) to dataPath.takeIf { it.isNotEmpty() }
                )
            }
        }
        return out
    }

    // ---------------- extra folders (music apps + custom) ----------------

    private fun scanExtraFolders(
        knownPaths: Set<String>,
        knownKeys: Set<String>
    ): List<AudioItem> {
        val root = Environment.getExternalStorageDirectory()
        val dirs = (KNOWN_RELATIVE_DIRS.map { File(root, it) } +
            customScanPaths().map { File(it) })
            .distinctBy { it.absolutePath }
            .filter { it.exists() }
        val out = ArrayList<AudioItem>()
        for (dir in dirs) {
            val files = if (dir.isFile) listOf(dir) else walkAudio(dir, MAX_DEPTH)
            for (file in files) {
                if (file.absolutePath in knownPaths) continue
                val item = probeFile(file) ?: continue // damaged/unreadable filtered
                if (keyOf(item) in knownKeys) continue
                out.add(item)
            }
        }
        return out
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
            if (duration <= 1000L) return null // damaged / not really audio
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
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun keyOf(item: AudioItem): String =
        "${item.title.lowercase()}|${item.durationMs / 1000}|${item.sizeBytes}"

    // ---------------- disk cache ----------------

    private fun writeDiskCache(items: List<AudioItem>, atMs: Long) {
        try {
            val arr = JSONArray()
            for (it in items) {
                arr.put(JSONObject().apply {
                    put("id", it.id); put("uri", it.uri.toString())
                    put("title", it.title); put("artist", it.artist)
                    put("durationMs", it.durationMs); put("sizeBytes", it.sizeBytes)
                    put("folder", it.folder); put("format", it.format)
                })
            }
            val root = JSONObject().apply { put("at", atMs); put("items", arr) }
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(cacheFile)
        } catch (_: Throwable) { /* cache is best-effort */ }
    }

    private fun readDiskCache(): Pair<List<AudioItem>, Long>? {
        return try {
            if (!cacheFile.exists()) return null
            val root = JSONObject(cacheFile.readText())
            val arr = root.getJSONArray("items")
            val items = ArrayList<AudioItem>(arr.length())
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
            }
            items to root.optLong("at", 0L)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val PREFS = "yinfang_library"
        private const val KEY_CUSTOM_PATHS = "custom_scan_paths"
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
            "Music", "Download"
        )
    }
}

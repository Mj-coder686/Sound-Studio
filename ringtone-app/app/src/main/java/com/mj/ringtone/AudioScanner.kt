package com.mj.ringtone

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.util.Locale

/**
 * Scans audio and video files through MediaStore and provides grouping helpers.
 * All methods are blocking; call them from a background thread.
 */
object AudioScanner {

    private const val COL_BUCKET = "bucket_display_name"

    fun scanAudio(context: Context): List<AudioItem> = scan(context, video = false)

    fun scanVideo(context: Context): List<AudioItem> = scan(context, video = true)

    /** Audio first, then video. */
    fun scanAll(context: Context): List<AudioItem> =
        scanAudio(context) + scanVideo(context)

    /** Groups items by their parent folder name, sorted alphabetically. */
    fun groupByFolder(items: List<AudioItem>): Map<String, List<AudioItem>> {
        val grouped = LinkedHashMap<String, MutableList<AudioItem>>()
        for (item in items) {
            val key = item.folder.trim().ifEmpty { "Unknown" }
            grouped.getOrPut(key) { ArrayList() }.add(item)
        }
        return grouped.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    /** Groups items by file extension/format (e.g. MP3, M4A, MP4), sorted alphabetically. */
    fun groupByFormat(items: List<AudioItem>): Map<String, List<AudioItem>> {
        val grouped = LinkedHashMap<String, MutableList<AudioItem>>()
        for (item in items) {
            val key = item.format.trim().uppercase(Locale.US).ifEmpty { "UNKNOWN" }
            grouped.getOrPut(key) { ArrayList() }.add(item)
        }
        val sorted = grouped.mapValues { it.value.toList() }
        return sorted.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    /** Convenience: folder name -> format name -> items. */
    fun groupByFolderAndFormat(items: List<AudioItem>): Map<String, Map<String, List<AudioItem>>> =
        groupByFolder(items).mapValues { (_, list) -> groupByFormat(list) }

    private fun scan(context: Context, video: Boolean): List<AudioItem> {
        val collection: Uri =
            if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val durationColumn: String =
            if (video) MediaStore.Video.Media.DURATION
            else MediaStore.Audio.Media.DURATION

        val artistColumn: String =
            if (video) MediaStore.Video.Media.ARTIST
            else MediaStore.Audio.Media.ARTIST

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.TITLE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            durationColumn,
            artistColumn,
            COL_BUCKET,
            MediaStore.MediaColumns.DATA
        )

        val sortOrder = MediaStore.MediaColumns.TITLE + " COLLATE NOCASE ASC"
        val resolver = context.contentResolver
        val items = ArrayList<AudioItem>()

        val cursor = try {
            resolver.query(collection, projection, null, null, sortOrder)
        } catch (_: Throwable) {
            null
        } ?: return emptyList()

        cursor.use { c ->
            val idxId = c.getColumnIndex(MediaStore.MediaColumns._ID)
            val idxTitle = c.getColumnIndex(MediaStore.MediaColumns.TITLE)
            val idxName = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val idxMime = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val idxSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val idxDuration = c.getColumnIndex(durationColumn)
            val idxArtist = c.getColumnIndex(artistColumn)
            val idxBucket = c.getColumnIndex(COL_BUCKET)
            val idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA)

            if (idxId < 0) return emptyList()

            while (c.moveToNext()) {
                val id = if (c.isNull(idxId)) continue else c.getLong(idxId)
                val dataPath = if (idxData >= 0 && !c.isNull(idxData)) c.getString(idxData) ?: "" else ""

                val title = firstNonBlank(
                    if (idxTitle >= 0 && !c.isNull(idxTitle)) c.getString(idxTitle) else null,
                    if (idxName >= 0 && !c.isNull(idxName)) c.getString(idxName) else null,
                    baseName(dataPath),
                    "Untitled"
                )

                val artist = if (idxArtist >= 0 && !c.isNull(idxArtist)) {
                    c.getString(idxArtist) ?: ""
                } else {
                    ""
                }

                val durationMs = if (idxDuration >= 0 && !c.isNull(idxDuration)) {
                    c.getLong(idxDuration)
                } else {
                    0L
                }

                val sizeBytes = if (idxSize >= 0 && !c.isNull(idxSize)) {
                    c.getLong(idxSize)
                } else {
                    0L
                }

                val durationValid = durationMs > 0L
                val sizeValid = sizeBytes > 0L
                if (!durationValid && !sizeValid) continue

                val bucket = if (idxBucket >= 0 && !c.isNull(idxBucket)) {
                    c.getString(idxBucket) ?: ""
                } else {
                    ""
                }

                val folder = bucket.trim().ifEmpty { parentFolder(dataPath) }

                val displayName = if (idxName >= 0 && !c.isNull(idxName)) {
                    c.getString(idxName) ?: ""
                } else {
                    baseName(dataPath)
                }
                val mime = if (idxMime >= 0 && !c.isNull(idxMime)) {
                    c.getString(idxMime) ?: ""
                } else {
                    ""
                }

                val format = resolveFormat(displayName, dataPath, mime, video)

                val uri = ContentUris.withAppendedId(collection, id)
                items.add(
                    AudioItem(
                        id = id,
                        uri = uri,
                        title = title,
                        artist = artist,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        folder = folder,
                        format = format,
                        isVideo = video
                    )
                )
            }
        }
        return items
    }

    fun resolveFormat(displayName: String, dataPath: String, mime: String, video: Boolean): String {
        val ext = extensionOf(displayName).ifEmpty { extensionOf(baseName(dataPath)) }
        if (ext.isNotEmpty()) return ext.uppercase(Locale.US)
        val lowerMime = mime.lowercase(Locale.US)
        if (lowerMime.isNotEmpty()) {
            val sub = lowerMime.substringAfter('/', "").substringBefore(';')
            if (sub.isNotEmpty()) return sub.uppercase(Locale.US)
        }
        return if (video) "MP4" else "UNKNOWN"
    }

    private fun firstNonBlank(vararg values: String?): String {
        for (v in values) {
            if (!v.isNullOrBlank()) return v.trim()
        }
        return ""
    }

    private fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return ""
        return name.substring(dot + 1)
    }

    private fun baseName(path: String): String {
        if (path.isEmpty()) return ""
        val slash = path.lastIndexOf('/')
        return if (slash >= 0) path.substring(slash + 1) else path
    }

    private fun parentFolder(path: String): String {
        if (path.isEmpty()) return ""
        val slash = path.lastIndexOf('/')
        if (slash <= 0) return ""
        val parent = path.substring(0, slash)
        val parentSlash = parent.lastIndexOf('/')
        return if (parentSlash >= 0) parent.substring(parentSlash + 1) else parent
    }
}

package com.mj.ringtone

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import java.io.File

/**
 * Copies a trimmed file into the public ringtone/notification/alarm collection,
 * flags the MediaStore row accordingly and optionally makes it the system default.
 */
object RingtoneSetter {

    enum class SoundType(
        val ringtoneManagerType: Int,
        val flagColumn: String,
        val directoryName: String,
        val label: String
    ) {
        RINGTONE(
            RingtoneManager.TYPE_RINGTONE,
            MediaStore.Audio.Media.IS_RINGTONE,
            Environment.DIRECTORY_RINGTONES,
            "Ringtone"
        ),
        NOTIFICATION(
            RingtoneManager.TYPE_NOTIFICATION,
            MediaStore.Audio.Media.IS_NOTIFICATION,
            Environment.DIRECTORY_NOTIFICATIONS,
            "Notification"
        ),
        ALARM(
            RingtoneManager.TYPE_ALARM,
            MediaStore.Audio.Media.IS_ALARM,
            Environment.DIRECTORY_ALARMS,
            "Alarm"
        )
    }

    private const val MIME_M4A = "audio/mp4"

    /** True when the app may modify system settings (WRITE_SETTINGS granted). */
    fun canWriteSettings(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }

    /** Intent that opens the system WRITE_SETTINGS screen for this app. */
    fun writeSettingsIntent(context: Context): Intent {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Copies [sourceFile] into the appropriate public media directory, inserts it
     * into MediaStore with the proper IS_RINGTONE / IS_NOTIFICATION / IS_ALARM flag
     * and sets it as the system default sound of [type].
     *
     * Requires WRITE_SETTINGS to be granted; throws [SecurityException] otherwise.
     * Blocking: call from a background thread.
     */
    fun setAsDefault(
        context: Context,
        sourceFile: File,
        title: String,
        type: SoundType
    ): Uri {
        if (!canWriteSettings(context)) {
            throw SecurityException(
                "WRITE_SETTINGS permission is required; open writeSettingsIntent(context)"
            )
        }
        require(sourceFile.exists() && sourceFile.length() > 0L) {
            "Source file does not exist or is empty: ${sourceFile.absolutePath}"
        }
        val resolver = context.contentResolver
        val displayName = buildDisplayName(title, type)
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.TITLE, displayNameWithoutExtension(displayName))
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_M4A)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
            put(MediaStore.Audio.Media.IS_RINGTONE, if (type == SoundType.RINGTONE) 1 else 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, if (type == SoundType.NOTIFICATION) 1 else 0)
            put(MediaStore.Audio.Media.IS_ALARM, if (type == SoundType.ALARM) 1 else 0)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, type.directoryName)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val publicDir = Environment.getExternalStoragePublicDirectory(type.directoryName)
                if (!publicDir.exists()) publicDir.mkdirs()
                val target = uniqueFile(publicDir, displayName)
                sourceFile.copyTo(target, overwrite = true)
                @Suppress("DEPRECATION")
                put(MediaStore.MediaColumns.DATA, target.absolutePath)
            }
        }

        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Failed to insert $displayName into MediaStore")

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val stream = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open output stream for $uri")
                stream.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                val publish = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, publish, null, null)
            }
        } catch (t: Throwable) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Throwable) {
            }
            throw t
        }

        setDefault(context, uri, type)
        return uri
    }

    /** Non-throwing variant; returns the MediaStore uri or null on failure. */
    fun setAsDefaultSafe(
        context: Context,
        sourceFile: File,
        title: String,
        type: SoundType
    ): Uri? = try {
        setAsDefault(context, sourceFile, title, type)
    } catch (_: Throwable) {
        null
    }

    /**
     * Sets an existing MediaStore/sound uri as the system default for [type].
     * Requires WRITE_SETTINGS.
     */
    fun setDefault(context: Context, uri: Uri, type: SoundType) {
        if (!canWriteSettings(context)) {
            throw SecurityException(
                "WRITE_SETTINGS permission is required; open writeSettingsIntent(context)"
            )
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, type.ringtoneManagerType, uri)
    }

    /** Clears the system default for [type]. */
    fun clearDefault(context: Context, type: SoundType) {
        if (!canWriteSettings(context)) {
            throw SecurityException(
                "WRITE_SETTINGS permission is required; open writeSettingsIntent(context)"
            )
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, type.ringtoneManagerType, null)
    }

    /** Returns the current default sound uri for [type], or null when unset. */
    fun getDefault(context: Context, type: SoundType): Uri? =
        RingtoneManager.getActualDefaultRingtoneUri(context, type.ringtoneManagerType)

    /** Updates the MediaStore flag after an item was inserted elsewhere. */
    fun flagItem(context: Context, uri: Uri, type: SoundType): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.IS_RINGTONE, if (type == SoundType.RINGTONE) 1 else 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, if (type == SoundType.NOTIFICATION) 1 else 0)
            put(MediaStore.Audio.Media.IS_ALARM, if (type == SoundType.ALARM) 1 else 0)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
        }
        return context.contentResolver.update(uri, values, null, null) > 0
    }

    /** Removes a previously inserted ringtone entry. */
    fun deleteItem(context: Context, uri: Uri): Boolean =
        try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (_: Throwable) {
            false
        }

    private fun buildDisplayName(title: String, type: SoundType): String {
        val cleaned = title.trim()
            .ifEmpty { type.label.lowercase() + "_" + System.currentTimeMillis() }
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), "_")
            .replace(Regex("\\s+"), " ")
            .take(80)
        return if (cleaned.endsWith(".m4a", ignoreCase = true)) cleaned else "$cleaned.m4a"
    }

    private fun displayNameWithoutExtension(displayName: String): String {
        val dot = displayName.lastIndexOf('.')
        return if (dot > 0) displayName.substring(0, dot) else displayName
    }

    private fun uniqueFile(dir: File, displayName: String): File {
        var target = File(dir, displayName)
        if (!target.exists()) return target
        val dot = displayName.lastIndexOf('.')
        val base = if (dot > 0) displayName.substring(0, dot) else displayName
        val ext = if (dot > 0) displayName.substring(dot) else ""
        var counter = 1
        while (target.exists()) {
            target = File(dir, "${base}_$counter$ext")
            counter++
        }
        return target
    }
}

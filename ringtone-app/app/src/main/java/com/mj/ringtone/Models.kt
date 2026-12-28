package com.mj.ringtone

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * A single audio or video item discovered on the device.
 */
data class AudioItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val folder: String,
    val format: String,
    val isVideo: Boolean
) {
    val durationSeconds: Int
        get() = (durationMs / 1000L).toInt()

    val formattedDuration: String
        get() {
            val totalSec = durationMs / 1000L
            val m = totalSec / 60L
            val s = totalSec % 60L
            return "%d:%02d".format(m, s)
        }

    val formattedSize: String
        get() {
            val kb = sizeBytes / 1024.0
            return if (kb < 1024.0) "%.0f KB".format(kb) else "%.1f MB".format(kb / 1024.0)
        }
}

/**
 * Persists favorite ids and user defined groups in SharedPreferences as JSON.
 * Structure:
 *   favorites -> JSONArray of Long ids
 *   groups    -> JSONObject { "groupName": JSONArray of Long ids }
 */
class GroupStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---------------- favorites ----------------

    @Synchronized
    fun getFavorites(): Set<Long> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return emptySet()
        return try {
            parseIdArray(JSONArray(raw))
        } catch (_: Throwable) {
            emptySet()
        }
    }

    fun isFavorite(id: Long): Boolean = getFavorites().contains(id)

    /** Adds or removes [id]; returns true when it is now a favorite. */
    @Synchronized
    fun toggleFavorite(id: Long): Boolean {
        val current = getFavorites().toMutableSet()
        val added: Boolean
        if (current.contains(id)) {
            current.remove(id)
            added = false
        } else {
            current.add(id)
            added = true
        }
        saveFavorites(current)
        return added
    }

    @Synchronized
    fun addFavorite(id: Long) {
        val current = getFavorites().toMutableSet()
        if (current.add(id)) saveFavorites(current)
    }

    @Synchronized
    fun removeFavorite(id: Long) {
        val current = getFavorites().toMutableSet()
        if (current.remove(id)) saveFavorites(current)
    }

    @Synchronized
    fun clearFavorites() {
        prefs.edit().remove(KEY_FAVORITES).apply()
    }

    private fun saveFavorites(ids: Set<Long>) {
        prefs.edit().putString(KEY_FAVORITES, toJsonArray(ids).toString()).apply()
    }

    // ---------------- custom groups ----------------

    /** Group name -> member ids. Order of names follows insertion order. */
    @Synchronized
    fun getAllGroups(): Map<String, Set<Long>> {
        val result = LinkedHashMap<String, Set<Long>>()
        val raw = prefs.getString(KEY_GROUPS, null) ?: return result
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val arr = obj.optJSONArray(name) ?: continue
                result[name] = parseIdArray(arr)
            }
        } catch (_: Throwable) {
            // corrupted storage, return what we have
        }
        return result
    }

    @Synchronized
    fun getGroupNames(): List<String> = getAllGroups().keys.toList()

    @Synchronized
    fun getGroup(name: String): Set<Long> = getAllGroups()[name] ?: emptySet()

    /** Creates a group; returns false when the name is blank or already exists. */
    @Synchronized
    fun createGroup(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val groups = getAllGroups().toMutableMap()
        if (groups.containsKey(clean)) return false
        groups[clean] = emptySet()
        saveGroups(groups)
        return true
    }

    @Synchronized
    fun deleteGroup(name: String): Boolean {
        val groups = getAllGroups().toMutableMap()
        if (groups.remove(name) == null) return false
        saveGroups(groups)
        return true
    }

    /** Renames a group, creating it when [oldName] does not exist. */
    @Synchronized
    fun renameGroup(oldName: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        val groups = getAllGroups().toMutableMap()
        val members = groups.remove(oldName) ?: emptySet()
        groups[clean] = members
        saveGroups(groups)
        return true
    }

    /** Adds [id] to [groupName]; creates the group when missing. Returns true if added. */
    @Synchronized
    fun addToGroup(groupName: String, id: Long): Boolean {
        val clean = groupName.trim()
        if (clean.isEmpty()) return false
        val groups = getAllGroups().toMutableMap()
        val members = (groups[clean] ?: emptySet()).toMutableSet()
        val added = members.add(id)
        groups[clean] = members
        saveGroups(groups)
        return added
    }

    @Synchronized
    fun addAllToGroup(groupName: String, ids: Collection<Long>): Int {
        val clean = groupName.trim()
        if (clean.isEmpty()) return 0
        val groups = getAllGroups().toMutableMap()
        val members = (groups[clean] ?: emptySet()).toMutableSet()
        var added = 0
        for (id in ids) if (members.add(id)) added++
        groups[clean] = members
        saveGroups(groups)
        return added
    }

    @Synchronized
    fun removeFromGroup(groupName: String, id: Long): Boolean {
        val groups = getAllGroups().toMutableMap()
        val members = (groups[groupName] ?: return false).toMutableSet()
        if (!members.remove(id)) return false
        groups[groupName] = members
        saveGroups(groups)
        return true
    }

    /** Returns the names of all groups that contain [id]. */
    @Synchronized
    fun getGroupsContaining(id: Long): List<String> =
        getAllGroups().filterValues { it.contains(id) }.keys.toList()

    @Synchronized
    fun clearGroups() {
        prefs.edit().remove(KEY_GROUPS).apply()
    }

    private fun saveGroups(groups: Map<String, Set<Long>>) {
        val obj = JSONObject()
        for ((name, ids) in groups) {
            try {
                obj.put(name, toJsonArray(ids))
            } catch (_: Throwable) {
                // skip invalid names
            }
        }
        prefs.edit().putString(KEY_GROUPS, obj.toString()).apply()
    }

    // ---------------- helpers ----------------

    private fun toJsonArray(ids: Set<Long>): JSONArray {
        val arr = JSONArray()
        for (id in ids) arr.put(id)
        return arr
    }

    private fun parseIdArray(arr: JSONArray): Set<Long> {
        val set = LinkedHashSet<Long>()
        for (i in 0 until arr.length()) {
            val value = arr.optLong(i, Long.MIN_VALUE)
            if (value != Long.MIN_VALUE) set.add(value)
        }
        return set
    }

    companion object {
        private const val PREFS_NAME = "ringtone_group_store"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_GROUPS = "groups"
    }
}

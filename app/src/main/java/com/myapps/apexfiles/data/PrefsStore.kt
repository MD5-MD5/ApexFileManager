package com.myapps.apexfiles.data

import android.content.Context
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("apex_files_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        return AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "LIGHT")!!) }.getOrDefault(ThemeMode.LIGHT),
            useDynamicColor = prefs.getBoolean("dynamic_color", false),
            accentIndex = prefs.getInt("accent_index", 0),
            showHidden = prefs.getBoolean("show_hidden", false),
            appLockEnabled = prefs.getBoolean("app_lock", false),
            pinHash = prefs.getString("pin_hash", "") ?: "",
            strictOfflineMode = prefs.getBoolean("strict_offline", false),
            rootModeEnabled = prefs.getBoolean("root_mode", false),
            defaultViewMode = runCatching { ViewMode.valueOf(prefs.getString("view_mode", "LIST")!!) }.getOrDefault(ViewMode.LIST),
            foldersFirst = prefs.getBoolean("folders_first", true),
            showThumbnails = prefs.getBoolean("show_thumbnails", true)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putString("theme_mode", s.themeMode.name)
            .putBoolean("dynamic_color", s.useDynamicColor)
            .putInt("accent_index", s.accentIndex)
            .putBoolean("show_hidden", s.showHidden)
            .putBoolean("app_lock", s.appLockEnabled)
            .putString("pin_hash", s.pinHash)
            .putBoolean("strict_offline", s.strictOfflineMode)
            .putBoolean("root_mode", s.rootModeEnabled)
            .putString("view_mode", s.defaultViewMode.name)
            .putBoolean("folders_first", s.foldersFirst)
            .putBoolean("show_thumbnails", s.showThumbnails)
            .apply()
    }

    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getBookmarks(): List<String> {
        val raw = prefs.getString("bookmarks", null)
        if (raw == null) {
            val root = Environment.getExternalStorageDirectory().absolutePath
            return listOf(root, "$root/Download", "$root/DCIM", "$root/Documents")
        }
        val arr = JSONArray(raw)
        return List(arr.length()) { arr.getString(it) }
    }

    fun saveBookmarks(list: List<String>) {
        val arr = JSONArray()
        list.distinct().forEach { arr.put(it) }
        prefs.edit().putString("bookmarks", arr.toString()).apply()
    }

    fun removeBookmark(path: String) {
        saveBookmarks(getBookmarks().filter { it != path })
    }

    fun getRecentFiles(): List<String> {
        val raw = prefs.getString("recent_opened_files", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun addRecentFile(path: String) {
        val updated = (listOf(path) + getRecentFiles().filter { it != path }).take(20)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString("recent_opened_files", arr.toString()).apply()
    }

    fun getTags(): List<TagDefinition> {
        val raw = prefs.getString("tags", null)
        if (raw == null) {
            return listOf(
                TagDefinition("Important", 0xFFEF4444),
                TagDefinition("Work", 0xFF3B82F6),
                TagDefinition("Personal", 0xFF10B981),
                TagDefinition("Receipts", 0xFFF59E0B)
            )
        }
        val arr = JSONArray(raw)
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            TagDefinition(o.getString("name"), o.getLong("color"))
        }
    }

    fun saveTags(tags: List<TagDefinition>) {
        val arr = JSONArray()
        tags.forEach {
            arr.put(JSONObject().put("name", it.name).put("color", it.colorHex))
        }
        prefs.edit().putString("tags", arr.toString()).apply()
    }

    fun getFileTagsMap(): Map<String, List<String>> {
        val raw = prefs.getString("file_tags_map", "{}") ?: "{}"
        val obj = JSONObject(raw)
        val map = mutableMapOf<String, List<String>>()
        obj.keys().forEach { key ->
            val arr = obj.getJSONArray(key)
            map[key] = List(arr.length()) { arr.getString(it) }
        }
        return map
    }

    fun toggleFileTag(filePath: String, tagName: String) {
        val map = getFileTagsMap().toMutableMap()
        val current = (map[filePath] ?: emptyList()).toMutableList()
        if (current.contains(tagName)) current.remove(tagName) else current.add(tagName)
        if (current.isEmpty()) map.remove(filePath) else map[filePath] = current
        val obj = JSONObject()
        map.forEach { (k, v) ->
            val a = JSONArray()
            v.forEach { a.put(it) }
            obj.put(k, a)
        }
        prefs.edit().putString("file_tags_map", obj.toString()).apply()
    }

    fun getSavedSearches(): List<SavedSearch> {
        val raw = prefs.getString("saved_searches", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            SavedSearch(
                name = o.getString("name"),
                query = o.getString("query"),
                extensionFilter = o.optString("ext", ""),
                minSizeMb = o.optInt("minSizeMb", 0),
                contentSearch = o.optBoolean("content", false)
            )
        }
    }

    fun saveSavedSearches(list: List<SavedSearch>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("name", it.name)
                    .put("query", it.query)
                    .put("ext", it.extensionFilter)
                    .put("minSizeMb", it.minSizeMb)
                    .put("content", it.contentSearch)
            )
        }
        prefs.edit().putString("saved_searches", arr.toString()).apply()
    }

    fun getAutoSortRules(): List<AutoSortRule> {
        val raw = prefs.getString("auto_sort_rules", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            AutoSortRule(
                id = o.getString("id"),
                sourceDir = o.getString("source"),
                extension = o.getString("ext"),
                targetDir = o.getString("target")
            )
        }
    }

    fun saveAutoSortRules(list: List<AutoSortRule>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("source", it.sourceDir)
                    .put("ext", it.extension)
                    .put("target", it.targetDir)
            )
        }
        prefs.edit().putString("auto_sort_rules", arr.toString()).apply()
    }

    fun getNetworkProfiles(): List<NetworkProfile> {
        val raw = prefs.getString("net_profiles", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            NetworkProfile(
                id = o.getString("id"),
                name = o.getString("name"),
                protocol = NetworkProtocol.valueOf(o.getString("protocol")),
                host = o.getString("host"),
                port = o.getInt("port"),
                username = o.optString("user", ""),
                password = o.optString("pass", ""),
                shareOrPath = o.optString("path", "/")
            )
        }
    }

    fun saveNetworkProfiles(list: List<NetworkProfile>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("protocol", it.protocol.name)
                    .put("host", it.host)
                    .put("port", it.port)
                    .put("user", it.username)
                    .put("pass", it.password)
                    .put("path", it.shareOrPath)
            )
        }
        prefs.edit().putString("net_profiles", arr.toString()).apply()
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        prefs.all.forEach { (k, v) ->
            if (k != "pin_hash") root.put(k, v)
        }
        return root.toString(2)
    }

    fun importBackupJson(json: String): Boolean = runCatching {
        val obj = JSONObject(json)
        val ed = prefs.edit()
        obj.keys().forEach { key ->
            when (val v = obj.get(key)) {
                is Boolean -> ed.putBoolean(key, v)
                is Int -> ed.putInt(key, v)
                is String -> ed.putString(key, v)
            }
        }
        ed.apply()
        true
    }.getOrDefault(false)
}

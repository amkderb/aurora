package com.ace.aurora

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AuroraStore(private val ctx: Context) {
    companion object {
        const val HISTORY_LIMIT = 1000
    }

    val history = mutableStateListOf<HistoryEntry>()
    val bookmarks = mutableStateListOf<Bookmark>()
    val downloads = mutableStateListOf<DownloadEntry>()

    private val prefs = ctx.getSharedPreferences("aurora_prefs", Context.MODE_PRIVATE)

    var blockAds: Boolean = prefs.getBoolean("block_ads", true)
        private set
    var forceDark: Boolean = prefs.getBoolean("force_dark", false)
        private set
    var desktop: Boolean = prefs.getBoolean("desktop", false)
        private set
    var searchEngine: String = prefs.getString("search_engine", "duckduckgo") ?: "duckduckgo"
        private set
    val allowedSites = mutableStateListOf<String>()

    init {
        loadHistory()
        loadBookmarks()
        loadDownloads()
        loadSites()
    }

    fun setSearchEngine(id: String) {
        searchEngine = id
        prefs.edit().putString("search_engine", id).apply()
    }

    // ---- per-site ad block pause ----
    private fun loadSites() {
        try {
            val s = prefs.getString("ads_allowed_sites", "") ?: ""
            allowedSites.clear()
            if (s.isNotBlank()) {
                val arr = JSONArray(s)
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "")
                    if (h.isNotBlank()) allowedSites.add(h)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveSites() {
        try {
            val arr = JSONArray()
            allowedSites.forEach { arr.put(it) }
            prefs.edit().putString("ads_allowed_sites", arr.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    fun isSiteAllowed(host: String): Boolean = allowedSites.any { it == host }

    fun setSiteAllowed(host: String, allowed: Boolean) {
        if (host.isBlank()) return
        allowedSites.removeAll { it == host }
        if (allowed) allowedSites.add(host)
        saveSites()
    }

    // ---- backup ----
    fun backupJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exported", System.currentTimeMillis())
        val b = JSONArray()
        bookmarks.forEach { b.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
        root.put("bookmarks", b)
        val h = JSONArray()
        history.forEach { h.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
        root.put("history", h)
        root.put("searchEngine", searchEngine)
        root.put("blockAds", blockAds)
        root.put("forceDark", forceDark)
        root.put("desktop", desktop)
        val s = JSONArray()
        allowedSites.forEach { s.put(it) }
        root.put("allowedSites", s)
        return root.toString()
    }

    fun restoreBackupJson(text: String): String {
        return try {
            val root = JSONObject(text)
            val b = root.optJSONArray("bookmarks")
            if (b != null) {
                bookmarks.clear()
                for (i in 0 until b.length()) {
                    val o = b.optJSONObject(i) ?: continue
                    val u = o.optString("u", "")
                    if (u.isBlank()) continue
                    bookmarks.add(Bookmark(u, o.optString("t", ""), o.optLong("d", 0L)))
                }
                saveBookmarks()
            }
            val h = root.optJSONArray("history")
            if (h != null) {
                history.clear()
                for (i in 0 until h.length()) {
                    val o = h.optJSONObject(i) ?: continue
                    val u = o.optString("u", "")
                    if (u.isBlank()) continue
                    history.add(HistoryEntry(u, o.optString("t", ""), o.optLong("d", 0L)))
                }
                saveHistory()
            }
            val se = root.optString("searchEngine", "")
            if (se.isNotBlank()) setSearchEngine(se)
            if (root.has("blockAds")) setBlockAds(root.optBoolean("blockAds", true))
            if (root.has("forceDark")) setForceDark(root.optBoolean("forceDark", false))
            if (root.has("desktop")) setDesktop(root.optBoolean("desktop", false))
            val s = root.optJSONArray("allowedSites")
            if (s != null) {
                allowedSites.clear()
                for (i in 0 until s.length()) {
                    val host = s.optString(i, "")
                    if (host.isNotBlank()) allowedSites.add(host)
                }
                saveSites()
            }
            "Backup restored"
        } catch (e: Throwable) {
            "Restore failed: ${e.message}"
        }
    }

    fun saveInternalBackup(text: String) {
        try {
            File(ctx.filesDir, "backup.json").writeText(text)
        } catch (_: Throwable) {
        }
    }

    fun readInternalBackup(): String? {
        return try {
            val f = File(ctx.filesDir, "backup.json")
            if (f.exists()) f.readText() else null
        } catch (_: Throwable) {
            null
        }
    }

    fun setBlockAds(on: Boolean) {
        blockAds = on
        prefs.edit().putBoolean("block_ads", on).apply()
    }

    fun setForceDark(on: Boolean) {
        forceDark = on
        prefs.edit().putBoolean("force_dark", on).apply()
    }

    fun setDesktop(on: Boolean) {
        desktop = on
        prefs.edit().putBoolean("desktop", on).apply()
    }

    // ---- history ----
    private fun historyFile() = File(ctx.filesDir, "history.json")

    @Synchronized
    fun addHistory(url: String, title: String) {
        if (!url.startsWith("http")) return
        val cleanTitle = title.trim().take(140)
        history.removeAll { it.url == url }
        history.add(0, HistoryEntry(url, cleanTitle, System.currentTimeMillis()))
        while (history.size > HISTORY_LIMIT) history.removeAt(history.size - 1)
        saveHistory()
    }

    @Synchronized
    fun updateHistoryTitle(url: String, title: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        val idx = history.indexOfFirst { it.url == url }
        if (idx >= 0) {
            val old = history[idx]
            if (old.title != t) {
                history[idx] = HistoryEntry(old.url, t.take(140), old.time)
                saveHistory()
            }
        }
    }

    @Synchronized
    fun clearHistory() {
        history.clear()
        saveHistory()
    }

    private fun saveHistory() {
        try {
            val arr = JSONArray()
            ArrayList(history).forEach { arr.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
            historyFile().writeText(arr.toString())
        } catch (_: Throwable) {}
    }

    private fun loadHistory() {
        try {
            val f = historyFile()
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = ArrayList<HistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("u", "")
                if (u.isBlank()) continue
                out.add(HistoryEntry(u, o.optString("t", ""), o.optLong("d", 0L)))
            }
            history.clear()
            history.addAll(out)
        } catch (_: Throwable) {}
    }

    // ---- bookmarks ----
    private fun bookmarksFile() = File(ctx.filesDir, "bookmarks.json")

    @Synchronized
    fun toggleBookmark(url: String, title: String): Boolean {
        val idx = bookmarks.indexOfFirst { it.url == url }
        if (idx >= 0) {
            bookmarks.removeAt(idx)
            saveBookmarks()
            return false
        }
        bookmarks.add(0, Bookmark(url, title.trim().take(140), System.currentTimeMillis()))
        saveBookmarks()
        return true
    }

    @Synchronized
    fun removeBookmark(url: String) {
        bookmarks.removeAll { it.url == url }
        saveBookmarks()
    }

    fun isBookmarked(url: String): Boolean = bookmarks.any { it.url == url }

    private fun saveBookmarks() {
        try {
            val arr = JSONArray()
            ArrayList(bookmarks).forEach { arr.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
            bookmarksFile().writeText(arr.toString())
        } catch (_: Throwable) {}
    }

    private fun loadBookmarks() {
        try {
            val f = bookmarksFile()
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = ArrayList<Bookmark>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("u", "")
                if (u.isBlank()) continue
                out.add(Bookmark(u, o.optString("t", ""), o.optLong("d", 0L)))
            }
            bookmarks.clear()
            bookmarks.addAll(out)
        } catch (_: Throwable) {}
    }

    // ---- downloads ----
    private fun downloadsFile() = File(ctx.filesDir, "downloads.json")

    @Synchronized
    fun addDownload(entry: DownloadEntry) {
        downloads.add(0, entry)
        while (downloads.size > 100) downloads.removeAt(downloads.size - 1)
        saveDownloads()
    }

    @Synchronized
    fun updateDownload(entry: DownloadEntry) {
        saveDownloads()
    }

    @Synchronized
    fun clearFinishedDownloads() {
        val keep = downloads.filter { it.status == "downloading" }
        downloads.clear()
        downloads.addAll(keep)
        saveDownloads()
    }

    private fun saveDownloads() {
        try {
            val arr = JSONArray()
            ArrayList(downloads).forEach {
                arr.put(
                    JSONObject()
                        .put("id", it.id).put("n", it.name).put("u", it.url).put("m", it.mime)
                        .put("uri", it.uriString).put("p", it.path).put("d", it.time)
                        .put("s", it.total).put("st", it.status)
                )
            }
            downloadsFile().writeText(arr.toString())
        } catch (_: Throwable) {}
    }

    private fun loadDownloads() {
        try {
            val f = downloadsFile()
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = ArrayList<DownloadEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "")
                if (id.isBlank()) continue
                var st = o.optString("st", "done")
                if (st == "downloading") st = "failed"
                out.add(
                    DownloadEntry(
                        id, o.optString("n", "file"), o.optString("u", ""), o.optString("m", "application/octet-stream"),
                        o.optString("uri", ""), o.optString("p", ""), o.optLong("d", 0L), o.optLong("s", 0L), st
                    )
                )
            }
            downloads.clear()
            downloads.addAll(out)
        } catch (_: Throwable) {}
    }

    // ---- Chrome import ----
    @Synchronized
    fun mergeImported(bookmarksIn: List<Bookmark>, historyIn: List<HistoryEntry>): ImportCounts {
        var bmAdded = 0
        var bmSkipped = 0
        val knownBm = bookmarks.map { it.url }.toHashSet()
        val newBm = ArrayList<Bookmark>()
        for (b in bookmarksIn) {
            val url = b.url.trim()
            if (url.isBlank()) continue
            if (url in knownBm) {
                bmSkipped++
                continue
            }
            knownBm.add(url)
            newBm.add(Bookmark(url, b.title.trim().take(140), b.time))
            bmAdded++
        }
        if (newBm.isNotEmpty()) {
            val all = ArrayList<Bookmark>(bookmarks)
            all.addAll(newBm)
            all.sortWith(compareByDescending<Bookmark> { it.time })
            bookmarks.clear()
            bookmarks.addAll(all)
            saveBookmarks()
        }

        var hAdded = 0
        var hSkipped = 0
        val byUrl = LinkedHashMap<String, HistoryEntry>()
        ArrayList(history).forEach { byUrl[it.url] = it }
        for (h in historyIn) {
            val url = h.url.trim()
            if (url.isBlank()) continue
            val old = byUrl[url]
            if (old != null) {
                hSkipped++
                if (h.time > old.time) {
                    byUrl[url] = HistoryEntry(url, h.title.trim().ifBlank { old.title }.take(140), h.time)
                }
            } else {
                byUrl[url] = HistoryEntry(url, h.title.trim().take(140), h.time)
                hAdded++
            }
        }
        if (hAdded > 0 || hSkipped > 0) {
            val all = ArrayList(byUrl.values)
            all.sortWith(compareByDescending<HistoryEntry> { it.time })
            history.clear()
            history.addAll(all.take(HISTORY_LIMIT))
            saveHistory()
        }
        return ImportCounts(bmAdded, bmSkipped, hAdded, hSkipped)
    }

    fun setLastImport(msg: String) {
        prefs.edit().putString("last_import", msg).apply()
    }

    fun lastImport(): String = prefs.getString("last_import", "") ?: ""
}

package com.ace.aurora

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AuroraStore(private val ctx: Context) {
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

    init {
        loadHistory()
        loadBookmarks()
        loadDownloads()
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
        while (history.size > 300) history.removeAt(history.size - 1)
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
}

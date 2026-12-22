package com.ace.aurora

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    val readingList = mutableStateListOf<ReadingItem>()

    private val prefs = ctx.getSharedPreferences("aurora_prefs", Context.MODE_PRIVATE)

    var blockAds: Boolean = prefs.getBoolean("block_ads", true)
        private set
    var forceDark: Boolean = prefs.getBoolean("force_dark", false)
        private set
    var desktop: Boolean = prefs.getBoolean("desktop", false)
        private set
    var searchEngine: String by mutableStateOf(prefs.getString("search_engine", "duckduckgo") ?: "duckduckgo")
        private set
    var privateLock: Boolean by mutableStateOf(prefs.getBoolean("private_lock", false))
        private set
    var httpsOnly: Boolean by mutableStateOf(prefs.getBoolean("https_only", false))
        private set
    var clearOnExit: Boolean by mutableStateOf(prefs.getBoolean("clear_on_exit", false))
        private set
    var sendDnt: Boolean by mutableStateOf(prefs.getBoolean("send_dnt", false))
        private set
    var pageZoom: Int by mutableStateOf(prefs.getInt("page_zoom", 100))
        private set
    var homepageUrl: String by mutableStateOf(prefs.getString("homepage_url", "") ?: "")
        private set
    val hiddenEls = mutableStateListOf<String>()
    val allowedSites = mutableStateListOf<String>()
    val desktopSites = mutableStateListOf<String>()
    val shortcuts = mutableStateListOf<HomeShortcut>()
    val customEngines = mutableStateListOf<CustomEngine>()
    val darkSites = mutableStateListOf<String>()
    val lightSites = mutableStateListOf<String>()
    val noPullSites = mutableStateListOf<String>()
    val offlinePages = mutableStateListOf<OfflinePage>()
    val sitePermissions = mutableStateListOf<SitePermission>()

    init {
        loadHistory()
        loadBookmarks()
        loadReading()
        loadDownloads()
        loadSites()
        loadDesktopSites()
        loadShortcuts()
        loadCustomEngines()
        loadDarkSites()
        loadHiddenEls()
        loadNoPullSites()
        loadOfflinePages()
        loadSitePermissions()
    }

    fun updateSearchEngine(id: String) {
        searchEngine = id
        prefs.edit().putString("search_engine", id).apply()
    }

    fun engineLabel(id: String): String {
        if (id.startsWith("custom:")) return id.removePrefix("custom:")
        return SEARCH_ENGINES.firstOrNull { it.first == id }?.second ?: "DuckDuckGo"
    }

    fun searchUrl(query: String): String {
        if (searchEngine.startsWith("custom:")) {
            val nm = searchEngine.removePrefix("custom:")
            val e = customEngines.firstOrNull { it.name == nm }
            if (e != null) return customSearchUrl(e.url, query)
        }
        return searchUrlFor(searchEngine, query)
    }

    private fun loadCustomEngines() {
        try {
            val s = prefs.getString("custom_engines", "") ?: ""
            customEngines.clear()
            if (s.isNotBlank()) {
                val arr = JSONArray(s)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val n = o.optString("n", "")
                    val u = o.optString("u", "")
                    if (n.isNotBlank() && u.isNotBlank()) customEngines.add(CustomEngine(n, u))
                }
            }
        } catch (_: Throwable) {}
    }

    private fun saveCustomEngines() {
        try {
            val arr = JSONArray()
            customEngines.forEach { arr.put(JSONObject().put("n", it.name).put("u", it.url)) }
            prefs.edit().putString("custom_engines", arr.toString()).apply()
        } catch (_: Throwable) {}
    }

    fun addCustomEngine(rawName: String, rawUrl: String): Boolean {
        val name = rawName.trim().take(24)
        var u = rawUrl.trim()
        if (name.isBlank() || u.isBlank()) return false
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        if (!u.contains("%s")) {
            u += if (u.contains("?")) "&q=%s" else "?q=%s"
        }
        if (customEngines.any { it.name.equals(name, true) }) return false
        if (SEARCH_ENGINES.any { it.second.equals(name, true) }) return false
        if (customEngines.size >= 6) return false
        customEngines.add(CustomEngine(name, u))
        saveCustomEngines()
        return true
    }

    fun removeCustomEngine(name: String) {
        customEngines.removeAll { it.name == name }
        if (searchEngine == "custom:$name") updateSearchEngine("duckduckgo")
        saveCustomEngines()
    }

    private fun loadDarkSites() {
        try {
            val d = prefs.getString("dark_sites", "") ?: ""
            val l = prefs.getString("light_sites", "") ?: ""
            darkSites.clear()
            lightSites.clear()
            if (d.isNotBlank()) {
                val arr = JSONArray(d)
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "")
                    if (h.isNotBlank()) darkSites.add(h)
                }
            }
            if (l.isNotBlank()) {
                val arr = JSONArray(l)
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "")
                    if (h.isNotBlank()) lightSites.add(h)
                }
            }
        } catch (_: Throwable) {}
    }

    private fun saveDarkSites() {
        try {
            val d = JSONArray()
            darkSites.forEach { d.put(it) }
            val l = JSONArray()
            lightSites.forEach { l.put(it) }
            prefs.edit().putString("dark_sites", d.toString()).putString("light_sites", l.toString()).apply()
        } catch (_: Throwable) {}
    }

    fun siteForceDark(host: String, global: Boolean): Boolean {
        if (host.isBlank()) return global
        if (darkSites.contains(host)) return true
        if (lightSites.contains(host)) return false
        return global
    }

    fun setSiteForceDark(host: String, on: Boolean) {
        if (host.isBlank()) return
        darkSites.removeAll { it == host }
        lightSites.removeAll { it == host }
        if (on) darkSites.add(host) else lightSites.add(host)
        saveDarkSites()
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

    // ---- per-site desktop ----
    private fun loadDesktopSites() {
        try {
            val s = prefs.getString("desktop_sites", "") ?: ""
            desktopSites.clear()
            if (s.isNotBlank()) {
                val arr = JSONArray(s)
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "")
                    if (h.isNotBlank()) desktopSites.add(h)
                }
            }
        } catch (_: Throwable) {}
    }

    private fun saveDesktopSites() {
        try {
            val arr = JSONArray()
            desktopSites.forEach { arr.put(it) }
            prefs.edit().putString("desktop_sites", arr.toString()).apply()
        } catch (_: Throwable) {}
    }

    fun isDesktopSite(host: String): Boolean = desktopSites.any { it == host }

    fun setDesktopSite(host: String, on: Boolean) {
        if (host.isBlank()) return
        desktopSites.removeAll { it == host }
        if (on) desktopSites.add(host)
        saveDesktopSites()
    }

    // ---- private tab lock ----
    fun updatePrivateLock(on: Boolean) {
        privateLock = on
        prefs.edit().putBoolean("private_lock", on).apply()
    }

    // ---- home shortcuts ----
    private fun defaultShortcuts(): List<HomeShortcut> = listOf(
        HomeShortcut("YouTube", "https://m.youtube.com"),
        HomeShortcut("Scribd", "https://www.scribd.com"),
        HomeShortcut("Bookworm", "https://standardebooks.org"),
        HomeShortcut("Quran", "https://quran.com"),
        HomeShortcut("WhatsApp", "https://wa.me/"),
        HomeShortcut("Wikipedia", "https://www.wikipedia.org")
    )

    private fun loadShortcuts() {
        shortcuts.clear()
        val raw = prefs.getString("home_shortcuts", "") ?: ""
        if (raw.isNotBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("u", "")
                    val l = o.optString("l", "")
                    if (u.isNotBlank() && l.isNotBlank()) shortcuts.add(HomeShortcut(l, u))
                }
            } catch (_: Throwable) {}
        }
        if (shortcuts.isEmpty()) shortcuts.addAll(defaultShortcuts())
    }

    private fun saveShortcuts() {
        try {
            val arr = JSONArray()
            ArrayList(shortcuts).forEach { arr.put(JSONObject().put("l", it.label).put("u", it.url)) }
            prefs.edit().putString("home_shortcuts", arr.toString()).apply()
        } catch (_: Throwable) {}
    }

    private fun fixShortcutUrl(raw: String): String {
        var u = raw.trim()
        if (u.isBlank()) return ""
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        return u
    }

    private fun shortcutLabel(label: String, url: String): String {
        val l = label.trim()
        if (l.isNotBlank()) return l.take(24)
        return try {
            (android.net.Uri.parse(url).host ?: url).removePrefix("www.").take(24)
        } catch (_: Throwable) {
            url.take(24)
        }
    }

    @Synchronized
    fun addShortcut(label: String, rawUrl: String): Boolean {
        val u = fixShortcutUrl(rawUrl)
        if (u.isBlank()) return false
        if (shortcuts.size >= 12) return false
        shortcuts.add(HomeShortcut(shortcutLabel(label, u), u))
        saveShortcuts()
        return true
    }

    @Synchronized
    fun updateShortcut(index: Int, label: String, rawUrl: String): Boolean {
        if (index < 0 || index >= shortcuts.size) return false
        val u = fixShortcutUrl(rawUrl)
        if (u.isBlank()) return false
        shortcuts[index] = HomeShortcut(shortcutLabel(label, u), u)
        saveShortcuts()
        return true
    }

    @Synchronized
    fun removeShortcut(index: Int) {
        if (index >= 0 && index < shortcuts.size) {
            shortcuts.removeAt(index)
            saveShortcuts()
        }
    }

    @Synchronized
    fun resetShortcuts() {
        shortcuts.clear()
        shortcuts.addAll(defaultShortcuts())
        saveShortcuts()
    }

    @Synchronized
    fun moveShortcut(index: Int, dir: Int) {
        if (index < 0 || index >= shortcuts.size) return
        val to = index + dir
        if (to < 0 || to >= shortcuts.size) return
        val item = shortcuts.removeAt(index)
        shortcuts.add(to, item)
        saveShortcuts()
    }

    // ---- session restore (open tabs, never private ones) ----
    fun saveSession(json: String) {
        prefs.edit().putString("session_tabs", json).apply()
    }

    fun loadSessionJson(): String = prefs.getString("session_tabs", "") ?: ""

    // ---- backup ----
    fun backupJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exported", System.currentTimeMillis())
        val b = JSONArray()
        bookmarks.forEach { b.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time).put("f", it.folder)) }
        root.put("bookmarks", b)
        val h = JSONArray()
        history.forEach { h.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
        root.put("history", h)
        val rl = JSONArray()
        readingList.forEach { rl.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
        root.put("reading", rl)
        root.put("searchEngine", searchEngine)
        root.put("blockAds", blockAds)
        root.put("forceDark", forceDark)
        root.put("desktop", desktop)
        val s = JSONArray()
        allowedSites.forEach { s.put(it) }
        root.put("allowedSites", s)
        val ds = JSONArray()
        desktopSites.forEach { ds.put(it) }
        root.put("desktopSites", ds)
        val dsDark = JSONArray()
        darkSites.forEach { dsDark.put(it) }
        root.put("darkSites", dsDark)
        val dsLight = JSONArray()
        lightSites.forEach { dsLight.put(it) }
        root.put("lightSites", dsLight)
        val ce = JSONArray()
        customEngines.forEach { ce.put(JSONObject().put("n", it.name).put("u", it.url)) }
        root.put("customEngines", ce)
        val sc = JSONArray()
        shortcuts.forEach { sc.put(JSONObject().put("l", it.label).put("u", it.url)) }
        root.put("shortcuts", sc)
        root.put("privateLock", privateLock)
        root.put("httpsOnly", httpsOnly)
        root.put("clearOnExit", clearOnExit)
        root.put("sendDnt", sendDnt)
        root.put("pageZoom", pageZoom)
        val hs = JSONArray()
        hiddenEls.forEach { hs.put(it) }
        root.put("hiddenEls", hs)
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
                    bookmarks.add(Bookmark(u, o.optString("t", ""), o.optLong("d", 0L), o.optString("f", "")))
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
            val rl = root.optJSONArray("reading")
            if (rl != null) {
                readingList.clear()
                for (i in 0 until rl.length()) {
                    val o = rl.optJSONObject(i) ?: continue
                    val u = o.optString("u", "")
                    if (u.isBlank()) continue
                    readingList.add(ReadingItem(u, o.optString("t", ""), o.optLong("d", 0L)))
                }
                saveReading()
            }
            val se = root.optString("searchEngine", "")
            if (se.isNotBlank()) updateSearchEngine(se)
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
            val ds = root.optJSONArray("desktopSites")
            if (ds != null) {
                desktopSites.clear()
                for (i in 0 until ds.length()) {
                    val host = ds.optString(i, "")
                    if (host.isNotBlank()) desktopSites.add(host)
                }
                saveDesktopSites()
            }
            val dk = root.optJSONArray("darkSites")
            if (dk != null) {
                darkSites.clear()
                for (i in 0 until dk.length()) {
                    val host = dk.optString(i, "")
                    if (host.isNotBlank()) darkSites.add(host)
                }
            }
            val lt = root.optJSONArray("lightSites")
            if (lt != null) {
                lightSites.clear()
                for (i in 0 until lt.length()) {
                    val host = lt.optString(i, "")
                    if (host.isNotBlank()) lightSites.add(host)
                }
            }
            if (dk != null || lt != null) saveDarkSites()
            val ceng = root.optJSONArray("customEngines")
            if (ceng != null) {
                customEngines.clear()
                for (i in 0 until ceng.length()) {
                    val o = ceng.optJSONObject(i) ?: continue
                    val n = o.optString("n", "")
                    val u = o.optString("u", "")
                    if (n.isNotBlank() && u.isNotBlank()) customEngines.add(CustomEngine(n, u))
                }
                saveCustomEngines()
            }
            val sc = root.optJSONArray("shortcuts")
            if (sc != null) {
                val list = ArrayList<HomeShortcut>()
                for (i in 0 until sc.length()) {
                    val o = sc.optJSONObject(i) ?: continue
                    val u = o.optString("u", "")
                    val l = o.optString("l", "")
                    if (u.isNotBlank() && l.isNotBlank()) list.add(HomeShortcut(l, u))
                }
                if (list.isNotEmpty()) {
                    shortcuts.clear()
                    shortcuts.addAll(list)
                    saveShortcuts()
                }
            }
            if (root.has("privateLock")) updatePrivateLock(root.optBoolean("privateLock", false))
            if (root.has("httpsOnly")) updateHttpsOnly(root.optBoolean("httpsOnly", false))
            if (root.has("clearOnExit")) updateClearOnExit(root.optBoolean("clearOnExit", false))
            if (root.has("sendDnt")) updateSendDnt(root.optBoolean("sendDnt", false))
            if (root.has("pageZoom")) updatePageZoom(root.optInt("pageZoom", 100))
            val hs = root.optJSONArray("hiddenEls")
            if (hs != null) {
                hiddenEls.clear()
                for (i in 0 until hs.length()) {
                    val e = hs.optString(i, "")
                    if (e.contains("\t")) hiddenEls.add(e)
                }
                saveHiddenEls()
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

    fun updateHttpsOnly(on: Boolean) {
        httpsOnly = on
        prefs.edit().putBoolean("https_only", on).apply()
    }

    // ---- clear on exit ----
    fun updateClearOnExit(on: Boolean) {
        clearOnExit = on
        prefs.edit().putBoolean("clear_on_exit", on).apply()
        if (on) markDirtyForClear() else prefs.edit().putBoolean("clear_on_exit_pending", false).apply()
    }

    fun markDirtyForClear() {
        prefs.edit().putBoolean("clear_on_exit_pending", true).apply()
    }

    fun consumePendingClear(): Boolean {
        if (!clearOnExit) return false
        val pending = prefs.getBoolean("clear_on_exit_pending", false)
        if (pending) prefs.edit().putBoolean("clear_on_exit_pending", false).apply()
        return pending
    }

    // ---- send do not track ----
    fun updateSendDnt(on: Boolean) {
        sendDnt = on
        prefs.edit().putBoolean("send_dnt", on).apply()
    }

    // ---- page zoom ----
    fun updatePageZoom(z: Int) {
        val clamped = when {
            z < 50 -> 50
            z > 200 -> 200
            else -> (z / 25) * 25
        }
        pageZoom = clamped
        prefs.edit().putInt("page_zoom", clamped).apply()
    }

    // ---- hidden elements (per site, selector list) ----
    private fun loadHiddenEls() {
        try {
            val raw = prefs.getString("hidden_els", "") ?: ""
            hiddenEls.clear()
            if (raw.isNotBlank()) {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val e = arr.optString(i, "")
                    if (e.contains("\t")) hiddenEls.add(e)
                }
            }
        } catch (_: Throwable) {}
    }

    private fun saveHiddenEls() {
        try {
            val arr = JSONArray()
            hiddenEls.forEach { arr.put(it) }
            prefs.edit().putString("hidden_els", arr.toString()).apply()
        } catch (_: Throwable) {}
    }

    fun hiddenFor(host: String): List<String> {
        val prefix = host + "\t"
        return hiddenEls.filter { it.startsWith(prefix) }.map { it.substring(prefix.length) }
    }

    fun hiddenCountFor(host: String): Int = hiddenFor(host).size

    fun addHidden(host: String, selector: String): Boolean {
        if (host.isBlank() || selector.isBlank()) return false
        val entry = host + "\t" + selector
        if (hiddenEls.contains(entry)) return false
        if (hiddenEls.size >= 300) hiddenEls.removeAt(0)
        hiddenEls.add(entry)
        saveHiddenEls()
        return true
    }

    fun clearHidden(host: String) {
        val prefix = host + "\t"
        hiddenEls.removeAll { it.startsWith(prefix) }
        saveHiddenEls()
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
    fun removeHistory(url: String) {
        history.removeAll { it.url == url }
        saveHistory()
    }

    @Synchronized
    fun clearHistory() {
        history.clear()
        saveHistory()
    }

    @Synchronized
    fun clearHistorySince(sinceMs: Long) {
        history.removeAll { it.time >= sinceMs }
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
        bookmarks.add(0, Bookmark(url, title.trim().take(140), System.currentTimeMillis(), ""))
        saveBookmarks()
        return true
    }

    @Synchronized
    fun removeBookmark(url: String) {
        bookmarks.removeAll { it.url == url }
        saveBookmarks()
    }

    @Synchronized
    fun addBookmarkManual(rawTitle: String, rawUrl: String, folder: String = ""): Boolean {
        val u = fixBookmarkUrl(rawUrl)
        if (u.isBlank()) return false
        val title = rawTitle.trim().take(140).ifBlank { titleForUrl(u) }
        bookmarks.removeAll { it.url == u }
        bookmarks.add(0, Bookmark(u, title, System.currentTimeMillis(), folder.trim().take(40)))
        saveBookmarks()
        return true
    }

    @Synchronized
    fun updateBookmark(oldUrl: String, rawTitle: String, rawUrl: String, folder: String = ""): Boolean {
        val idx = bookmarks.indexOfFirst { it.url == oldUrl }
        if (idx < 0) return false
        val u = fixBookmarkUrl(rawUrl)
        if (u.isBlank()) return false
        val old = bookmarks[idx]
        val title = rawTitle.trim().take(140).ifBlank { titleForUrl(u) }
        bookmarks[idx] = Bookmark(u, title, old.time, folder.trim().take(40))
        val seen = HashSet<String>()
        val kept = ArrayList<Bookmark>()
        for (b in bookmarks) {
            if (seen.add(b.url)) kept.add(b)
        }
        if (kept.size != bookmarks.size) {
            bookmarks.clear()
            bookmarks.addAll(kept)
        }
        saveBookmarks()
        return true
    }

    private fun fixBookmarkUrl(raw: String): String {
        var u = raw.trim()
        if (u.isBlank()) return ""
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        return u
    }

    fun isBookmarked(url: String): Boolean = bookmarks.any { it.url == url }

    private fun saveBookmarks() {
        try {
            val arr = JSONArray()
            ArrayList(bookmarks).forEach { arr.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time).put("f", it.folder)) }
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
                out.add(Bookmark(u, o.optString("t", ""), o.optLong("d", 0L), o.optString("f", "")))
            }
            bookmarks.clear()
            bookmarks.addAll(out)
        } catch (_: Throwable) {}
    }

    // ---- reading list ----
    private fun readingFile() = File(ctx.filesDir, "reading.json")

    @Synchronized
    fun toggleReading(url: String, title: String): Boolean {
        val idx = readingList.indexOfFirst { it.url == url }
        if (idx >= 0) {
            readingList.removeAt(idx)
            saveReading()
            return false
        }
        readingList.add(0, ReadingItem(url, title.trim().take(140), System.currentTimeMillis()))
        saveReading()
        return true
    }

    @Synchronized
    fun removeReading(url: String) {
        readingList.removeAll { it.url == url }
        saveReading()
    }

    @Synchronized
    fun clearReadingList() {
        readingList.clear()
        saveReading()
    }

    fun isInReadingList(url: String): Boolean = readingList.any { it.url == url }

    private fun saveReading() {
        try {
            val arr = JSONArray()
            ArrayList(readingList).forEach { arr.put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time)) }
            readingFile().writeText(arr.toString())
        } catch (_: Throwable) {}
    }

    private fun loadReading() {
        try {
            val f = readingFile()
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = ArrayList<ReadingItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("u", "")
                if (u.isBlank()) continue
                out.add(ReadingItem(u, o.optString("t", ""), o.optLong("d", 0L)))
            }
            readingList.clear()
            readingList.addAll(out)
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
    fun removeDownload(entry: DownloadEntry) {
        downloads.removeAll { it.id == entry.id }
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

    // ---- 2.9: homepage, per-site pull, offline pages, site permissions ----
    fun updateHomepageUrl(raw: String) {
        homepageUrl = raw.trim()
        prefs.edit().putString("homepage_url", homepageUrl).apply()
    }

    private fun loadNoPullSites() {
        noPullSites.clear()
        val raw = prefs.getString("no_pull_sites", "") ?: ""
        if (raw.isNotBlank()) raw.split("\n").forEach { if (it.isNotBlank()) noPullSites.add(it.trim()) }
    }

    private fun saveNoPullSites() {
        prefs.edit().putString("no_pull_sites", noPullSites.joinToString("\n")).apply()
    }

    fun isPullBlocked(host: String): Boolean = host.isNotBlank() && noPullSites.any { it == host }

    fun setPullBlocked(host: String, on: Boolean) {
        if (host.isBlank()) return
        noPullSites.removeAll { it == host }
        if (on) noPullSites.add(host)
        saveNoPullSites()
    }

    private fun offlineFile() = File(ctx.filesDir, "offline_pages.json")

    private fun saveOfflinePages() {
        try {
            val arr = JSONArray()
            ArrayList(offlinePages).forEach {
                arr.put(JSONObject().put("u", it.url).put("t", it.title).put("n", it.name).put("uri", it.uriString).put("p", it.path).put("d", it.time))
            }
            offlineFile().writeText(arr.toString())
        } catch (_: Throwable) {}
    }

    private fun loadOfflinePages() {
        try {
            val f = offlineFile()
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = ArrayList<OfflinePage>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val n = o.optString("n", "")
                if (n.isBlank()) continue
                out.add(OfflinePage(o.optString("u", ""), o.optString("t", ""), n, o.optString("uri", ""), o.optString("p", ""), o.optLong("d", 0L)))
            }
            offlinePages.clear()
            offlinePages.addAll(out)
        } catch (_: Throwable) {}
    }

    @Synchronized
    fun addOfflinePage(page: OfflinePage) {
        offlinePages.removeAll { it.name == page.name && it.url == page.url }
        offlinePages.add(0, page)
        saveOfflinePages()
    }

    @Synchronized
    fun removeOfflinePage(page: OfflinePage) {
        offlinePages.removeAll { it.name == page.name && it.url == page.url }
        saveOfflinePages()
        try { File(File(ctx.filesDir, "offline"), page.name).delete() } catch (_: Throwable) {}
    }

    private fun loadSitePermissions() {
        sitePermissions.clear()
        val raw = prefs.getString("site_perms", "") ?: ""
        if (raw.isBlank()) return
        raw.split("\n").forEach { line ->
            val p = line.split("|")
            if (p.size >= 3 && p[0].isNotBlank() && p[1].isNotBlank()) sitePermissions.add(SitePermission(p[0], p[1], p[2] == "1"))
        }
    }

    private fun saveSitePermissions() {
        prefs.edit().putString("site_perms", sitePermissions.joinToString("\n") {
            it.host + "|" + it.permission + "|" + (if (it.allowed) "1" else "0")
        }).apply()
    }

    fun sitePermissionAllowed(host: String, permission: String): Boolean {
        if (host.isBlank()) return false
        val e = sitePermissions.lastOrNull { it.host == host && it.permission == permission }
        return e?.allowed ?: true
    }

    fun setSitePermission(host: String, permission: String, allowed: Boolean) {
        if (host.isBlank() || permission.isBlank()) return
        sitePermissions.removeAll { it.host == host && it.permission == permission }
        sitePermissions.add(SitePermission(host, permission, allowed))
        saveSitePermissions()
    }
}

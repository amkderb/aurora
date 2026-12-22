package com.ace.aurora

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ImportCounts(
    val bookmarks: Int,
    val bookmarksSkipped: Int,
    val history: Int,
    val historySkipped: Int
) {
    val total: Int get() = bookmarks + history
    val skipped: Int get() = bookmarksSkipped + historySkipped

    fun summary(source: String): String {
        if (total == 0 && skipped == 0) return "Chrome had no bookmarks or history to import"
        if (total == 0) return "Nothing new from $source - all $skipped already in Aurora"
        val base = "Imported $bookmarks bookmarks and $history history from $source"
        return if (skipped > 0) "$base ($skipped already in Aurora)" else base
    }
}

object ChromeImport {
    private val DIRS = listOf(
        "/data/data/com.android.chrome/app_chrome/Default",
        "/data/user/0/com.android.chrome/app_chrome/Default",
        "/data/data/com.android.chrome/app_chrome/Default/Profile 1"
    )

    data class Result(
        val ok: Boolean,
        val message: String,
        val bookmarks: List<Bookmark> = emptyList(),
        val history: List<HistoryEntry> = emptyList()
    )

    // Chrome stores timestamps as microseconds since 1601-01-01.
    private const val CHROME_EPOCH_DIFF_MS = 11644473600000L

    private fun chromeTimeToMs(v: Long): Long {
        if (v <= 0) return 0L
        val ms = v / 1000 - CHROME_EPOCH_DIFF_MS
        return if (ms > 0) ms else 0L
    }

    private fun safeTime(ms: Long): Long = if (ms > 0) ms else System.currentTimeMillis()

    private fun isWebUrl(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://")

    // ---- root path (optional, fails safely) ----

    private fun suCat(remote: String, local: File): Boolean {
        return try {
            val p = ProcessBuilder("su", "-c", "cat '$remote'").redirectErrorStream(false).start()
            var ok = false
            try {
                p.inputStream.use { input ->
                    FileOutputStream(local).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                        out.flush()
                        ok = true
                    }
                }
            } catch (_: Throwable) {
                ok = false
            }
            val finished = try { p.waitFor(15, TimeUnit.SECONDS) } catch (_: Throwable) { false }
            if (!finished) {
                try { p.destroy() } catch (_: Throwable) {}
                return false
            }
            val code = try { p.exitValue() } catch (_: Throwable) { 1 }
            ok && code == 0 && local.length() > 0L
        } catch (_: Throwable) {
            false
        }
    }

    fun hasRoot(): Boolean {
        return try {
            val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val out = try {
                p.inputStream.bufferedReader().use { it.readText() }
            } catch (_: Throwable) {
                ""
            }
            val finished = try { p.waitFor(8, TimeUnit.SECONDS) } catch (_: Throwable) { false }
            if (!finished) {
                try { p.destroy() } catch (_: Throwable) {}
                return false
            }
            out.contains("uid=0")
        } catch (_: Throwable) {
            false
        }
    }

    private fun cleanup(dir: File) {
        try {
            dir.listFiles()?.forEach { try { it.delete() } catch (_: Throwable) {} }
            try { dir.delete() } catch (_: Throwable) {}
        } catch (_: Throwable) {
        }
    }

    fun readFromRoot(ctx: Context): Result {
        if (!hasRoot()) {
            return Result(false, "Root access not available - grant superuser to Aurora, or use the file import below")
        }
        val cache = File(ctx.cacheDir, "chrome_import")
        try {
            cache.mkdirs()
        } catch (_: Throwable) {
        }
        val bmFile = File(cache, "Bookmarks")
        val histFile = File(cache, "History")
        val histWal = File(cache, "History-wal")
        val histShm = File(cache, "History-shm")
        var bmText = ""
        var histOk = false
        try {
            for (dir in DIRS) {
                if (suCat("$dir/Bookmarks", bmFile)) {
                    bmText = try { bmFile.readText() } catch (_: Throwable) { "" }
                }
                histOk = suCat("$dir/History", histFile)
                if (histOk) {
                    suCat("$dir/History-wal", histWal)
                    suCat("$dir/History-shm", histShm)
                }
                if (bmText.isNotBlank() || histOk) break
            }
            if (bmText.isBlank() && !histOk) {
                return Result(false, "Could not read Chrome's data - open Chrome once, then try again")
            }
            val bookmarks = if (bmText.isNotBlank()) parseChromeBookmarksJson(bmText) else emptyList()
            val history = if (histOk) readHistoryDb(histFile) else emptyList()
            return Result(true, "", bookmarks, history)
        } catch (e: Throwable) {
            return Result(false, "Chrome import failed: ${e.message ?: "unknown error"}")
        } finally {
            cleanup(cache)
        }
    }

    private fun readHistoryDb(db: File): List<HistoryEntry> {
        val out = ArrayList<HistoryEntry>()
        var dbObj: SQLiteDatabase? = null
        try {
            val opener = SQLiteDatabase.openDatabase(db.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            dbObj = opener
            opener.rawQuery(
                "SELECT url, title, last_visit_time FROM urls WHERE url LIKE 'http%' ORDER BY last_visit_time DESC LIMIT 1500",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val url = c.getString(0) ?: continue
                    if (!isWebUrl(url)) continue
                    val title = (c.getString(1) ?: "").trim()
                    val t = chromeTimeToMs(c.getLong(2))
                    out.add(HistoryEntry(url, title.ifBlank { url }.take(140), safeTime(t)))
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { dbObj?.close() } catch (_: Throwable) {}
        }
        return out
    }

    // ---- Chrome's own Bookmarks JSON export ----

    fun parseChromeBookmarksJson(text: String): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        try {
            val root = JSONObject(text)
            val roots = root.optJSONObject("roots")
            if (roots != null) {
                val it = roots.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val node = roots.optJSONObject(k) ?: continue
                    walkBookmarkNode(node, out)
                }
            } else {
                walkBookmarkNode(root, out)
            }
        } catch (_: Throwable) {
        }
        return out
    }

    private fun walkBookmarkNode(node: JSONObject, out: MutableList<Bookmark>) {
        val type = node.optString("type", "")
        if (type == "url") {
            val url = node.optString("url", "").trim()
            if (isWebUrl(url)) {
                val name = node.optString("name", "").trim()
                val added = node.optString("date_added", "0").toLongOrNull() ?: 0L
                out.add(Bookmark(url, name.ifBlank { url }.take(140), safeTime(chromeTimeToMs(added))))
            }
        }
        val children = node.optJSONArray("children")
        if (children != null) {
            for (i in 0 until children.length()) {
                val c = children.optJSONObject(i) ?: continue
                walkBookmarkNode(c, out)
            }
        }
    }

    // ---- bookmarks.html (Netscape bookmark file) ----

    fun parseBookmarksHtml(html: String): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        val re = Regex(
            "<a\\s+[^>]*href\\s*=\\s*\"([^\"]+)\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val dateRe = Regex("add_date\\s*=\\s*\"(\\d+)\"", RegexOption.IGNORE_CASE)
        for (m in re.findAll(html)) {
            val url = m.groupValues[1].trim()
            if (!isWebUrl(url)) continue
            val rawTitle = m.groupValues[2]
            val title = try {
                Html.fromHtml(rawTitle, Html.FROM_HTML_MODE_LEGACY).toString().trim()
            } catch (_: Throwable) {
                rawTitle.replace(Regex("<[^>]+>"), "").trim()
            }
            val tag = m.value.substringBefore(">")
            val sec = dateRe.find(tag)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val time = if (sec > 0) sec * 1000L else System.currentTimeMillis()
            out.add(Bookmark(url, title.ifBlank { url }.take(140), time))
        }
        return out
    }

    // ---- history.html (Netscape history export, e.g. Aurora's own export) ----

    fun parseHistoryHtml(html: String): List<HistoryEntry> {
        val out = ArrayList<HistoryEntry>()
        val re = Regex(
            "<a\\s+[^>]*href\\s*=\\s*\"([^\"]+)\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val dateRe = Regex("add_date\\s*=\\s*\"(\\d+)\"", RegexOption.IGNORE_CASE)
        for (m in re.findAll(html)) {
            val url = m.groupValues[1].trim()
            if (!isWebUrl(url)) continue
            val rawTitle = m.groupValues[2]
            val title = try {
                Html.fromHtml(rawTitle, Html.FROM_HTML_MODE_LEGACY).toString().trim()
            } catch (_: Throwable) {
                rawTitle.replace(Regex("<[^>]+>"), "").trim()
            }
            val tag = m.value.substringBefore(">")
            val sec = dateRe.find(tag)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val time = if (sec > 0) sec * 1000L else System.currentTimeMillis()
            out.add(HistoryEntry(url, title.ifBlank { url }.take(140), safeTime(time)))
        }
        return out
    }

    // ---- Google Takeout History.json ----

    fun parseTakeoutHistoryJson(text: String): List<HistoryEntry> {
        val out = ArrayList<HistoryEntry>()
        try {
            val root = JSONObject(text)
            val arr: JSONArray? = root.optJSONArray("Browser History")
                ?: root.optJSONArray("history")
                ?: root.optJSONArray("History")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    if (!isWebUrl(url)) continue
                    val title = o.optString("title", "").trim()
                    val usec = o.optString("time_usec", "").toLongOrNull()
                        ?: o.optLong("time_usec", 0L)
                    val ms = if (usec > 0) usec / 1000L else System.currentTimeMillis()
                    out.add(HistoryEntry(url, title.ifBlank { url }.take(140), safeTime(ms)))
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }
}

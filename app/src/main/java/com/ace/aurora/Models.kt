package com.ace.aurora

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.GeckoSession
import java.util.Locale

class TabState(val id: String, val isPrivate: Boolean) {
    var session: GeckoSession? by mutableStateOf(null)
    var bridge: PageBridge? = null
    var url: String by mutableStateOf("")
    var title: String by mutableStateOf("")
    var isHome: Boolean by mutableStateOf(true)
    var progress: Int by mutableStateOf(0)
    var loading: Boolean by mutableStateOf(false)
    var canBack: Boolean by mutableStateOf(false)
    var canForward: Boolean by mutableStateOf(false)
    var secure: Boolean by mutableStateOf(false)
    var desktop: Boolean by mutableStateOf(false)
    var error: String by mutableStateOf("")
    var muted: Boolean by mutableStateOf(false)

    val label: String
        get() = when {
            isHome -> if (isPrivate) "Private" else "Home"
            title.isNotBlank() -> title
            url.isNotBlank() -> url
            else -> "New tab"
        }
}

data class HistoryEntry(val url: String, val title: String, val time: Long)
data class Bookmark(val url: String, val title: String, val time: Long, val folder: String = "")
data class ReadingItem(val url: String, val title: String, val time: Long)
data class TopSite(val host: String, val count: Int, val title: String, val url: String, val time: Long)

/** Most visited sites from the history list: one row per host, most visits first. */
fun topSitesFrom(history: List<HistoryEntry>, limit: Int = 4): List<TopSite> {
    val byHost = LinkedHashMap<String, MutableList<HistoryEntry>>()
    for (h in history) {
        val host = try {
            (android.net.Uri.parse(h.url).host ?: "").removePrefix("www.")
        } catch (_: Throwable) {
            ""
        }
        if (host.isBlank()) continue
        byHost.getOrPut(host) { mutableListOf() }.add(h)
    }
    return byHost.map { (host, list) ->
        TopSite(host, list.size, list.first().title.ifBlank { host }, list.first().url, list.first().time)
    }.sortedWith(compareByDescending<TopSite> { it.count }.thenByDescending { it.time }).take(limit)
}

class DownloadEntry(
    val id: String,
    val name: String,
    val url: String,
    val mime: String,
    uriString: String,
    path: String,
    val time: Long,
    totalBytes: Long,
    status: String
) {
    var uriString: String = uriString
    var path: String = path
    var total: Long = totalBytes
    var status: String by mutableStateOf(status)
    var progress: Float by mutableStateOf(if (status == "done") 1f else 0f)
    var speed: Float by mutableStateOf(0f)
    var etaSec: Long by mutableStateOf(-1L)
}

data class VideoItem(val url: String, val kind: String, val title: String, val meta: String)

class DetectState {
    var loading: Boolean by mutableStateOf(false)
    var scanned: Boolean by mutableStateOf(false)
    var error: String by mutableStateOf("")
    var items: List<VideoItem> by mutableStateOf(emptyList())
    var pageTitle: String by mutableStateOf("")
    var pageUrl: String by mutableStateOf("")
}

data class CustomEngine(val name: String, val url: String)
data class ClosedTab(val url: String, val title: String)
data class HomeShortcut(val label: String, val url: String)
data class SessionTab(val url: String, val title: String, val active: Boolean)
data class LinkTarget(val url: String, val label: String, val kind: String)
data class Suggestion(val title: String, val url: String)
data class ReaderArticle(val title: String, val site: String, val byline: String, val text: String)
data class FindInfo(val current: Int, val total: Int)

class HomeStats(
    val tabCount: Int,
    val blocked: Int,
    val blockAds: Boolean,
    val privateTab: Boolean,
    val lastTitle: String
)

fun fmtSize(b: Long): String {
    if (b <= 0) return "size n/a"
    if (b < 1024) return "$b B"
    if (b < 1024 * 1024) return "${b / 1024} KB"
    return String.format(Locale.US, "%.1f MB", b / 1048576.0)
}

fun fmtDay(ms: Long): String {
    return try {
        val now = java.util.Calendar.getInstance()
        val c = java.util.Calendar.getInstance()
        c.timeInMillis = ms
        if (now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR)) {
            val diff = now.get(java.util.Calendar.DAY_OF_YEAR) - c.get(java.util.Calendar.DAY_OF_YEAR)
            if (diff == 0) return "Today"
            if (diff == 1) return "Yesterday"
        }
        java.text.SimpleDateFormat("d MMM yyyy", Locale.US).format(java.util.Date(ms))
    } catch (_: Throwable) {
        ""
    }
}

fun fmtTime(ms: Long): String {
    return try {
        java.text.SimpleDateFormat("d MMM HH:mm", Locale.US).format(java.util.Date(ms))
    } catch (_: Throwable) {
        ""
    }
}

data class OfflinePage(
    val url: String,
    val title: String,
    val name: String,
    val uriString: String,
    val path: String,
    val time: Long
)

data class SitePermission(val host: String, val permission: String, val allowed: Boolean)

fun fmtSpeed(bps: Float): String {
    if (bps <= 0f) return ""
    if (bps < 1024f) return "${bps.toInt()} B/s"
    if (bps < 1048576f) return String.format(Locale.US, "%.0f KB/s", bps / 1024f)
    return String.format(Locale.US, "%.1f MB/s", bps / 1048576f)
}

fun fmtEta(sec: Long): String {
    if (sec <= 0L) return ""
    val s = sec.coerceAtMost(5999L)
    return if (s >= 60L) "${s / 60}:${String.format(Locale.US, "%02d", (s % 60).toInt())}" else "${s}s"
}

package com.ace.aurora

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun BaseSheet(title: String, subtitle: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF0C1420)).border(1.dp, A.Line, shape)
            .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF2A3648)))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = A.Text, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 24.sp)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = A.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape)
                    .semantics { contentDescription = "Close sheet" }
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = A.Muted, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        content()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun TabsSheet(
    tabs: List<TabState>,
    activeId: String,
    closedCount: Int,
    onPick: (TabState) -> Unit,
    onCloseTab: (TabState) -> Unit,
    onReopenClosed: () -> Unit,
    onRestoreWindow: () -> Unit = {},
    lastWindowCount: Int = 0,
    onMuteTab: (TabState) -> Unit = {},
    onNewTab: () -> Unit,
    onNewPrivate: () -> Unit,
    onCloseAll: () -> Unit,
    onCloseOthers: () -> Unit = {},
    onClosePrivate: () -> Unit = {},
    onCloseDuplicates: () -> Unit = {},
    onBookmarkAll: () -> Unit = {},
    onMove: (TabState, Int) -> Unit = { _, _ -> },
    onDuplicate: () -> Unit = {},
    onClose: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    val needle = q.trim().lowercase()
    val shownTabs = if (needle.isEmpty()) tabs else tabs.filter {
        it.label.lowercase().contains(needle) || it.url.lowercase().contains(needle)
    }
    val normalShown = shownTabs.filter { !it.isPrivate }
    val privateShown = shownTabs.filter { it.isPrivate }
    BaseSheet("Tabs", "${tabs.size} open \u00b7 grid", onClose) {
        if (tabs.size > 1) {
            SheetSearchField(q, "Search tabs") { q = it }
            Spacer(Modifier.height(8.dp))
        }
        if (shownTabs.isEmpty()) {
            Text("No matching tabs", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            normalShown.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { tab ->
                        val iAll = tabs.indexOf(tab)
                        TabCard(
                            tab, tab.id == activeId, Modifier.weight(1f), onPick, onCloseTab,
                            canLeft = iAll > 0,
                            canRight = iAll >= 0 && iAll < tabs.size - 1,
                            onMove = onMove,
                            onMuteTab = onMuteTab
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (privateShown.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IncognitoIcon(A.Gold, Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("Private tabs", color = A.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f).height(1.dp).background(A.GraphiteLine))
                Spacer(Modifier.width(8.dp))
                Text(privateShown.size.toString(), color = A.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            privateShown.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { tab ->
                        val iAll = tabs.indexOf(tab)
                        TabCard(
                            tab, tab.id == activeId, Modifier.weight(1f), onPick, onCloseTab,
                            canLeft = iAll > 0,
                            canRight = iAll >= 0 && iAll < tabs.size - 1,
                            onMove = onMove,
                            onMuteTab = onMuteTab
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Graphite2)
                    .border(1.dp, A.Gold.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .clickable { onClosePrivate() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Close all private tabs", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (tabs.isNotEmpty()) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onDuplicate() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Duplicate current tab", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                    .clickable { onNewTab() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+ New tab", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Graphite)
                    .border(1.dp, A.Gold.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).clickable { onNewPrivate() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+ Private tab", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        if (closedCount > 0) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onReopenClosed() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Reopen closed tab ($closedCount)", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
        if (lastWindowCount > 0) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Gold, RoundedCornerShape(16.dp)).clickable { onRestoreWindow() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Restore last window ($lastWindowCount " + (if (lastWindowCount == 1) "tab" else "tabs") + ")", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
        if (tabs.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onCloseOthers() }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Close other tabs", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onCloseAll() }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Close all tabs", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onCloseDuplicates() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Close duplicate tabs", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onBookmarkAll() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Bookmark all tabs", color = A.Emerald, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun TabCard(
    tab: TabState,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onPick: (TabState) -> Unit,
    onCloseTab: (TabState) -> Unit,
    canLeft: Boolean = false,
    canRight: Boolean = false,
    onMove: (TabState, Int) -> Unit = { _, _ -> },
    onMuteTab: (TabState) -> Unit = {}
) {
    Column(
        modifier.height(92.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) (if (tab.isPrivate) Color(0xFF123024) else Color(0xFF0F3323)) else if (tab.isPrivate) A.Graphite else A.Card)
            .border(1.dp, if (selected) A.Emerald else if (tab.isPrivate) A.Gold.copy(alpha = 0.55f) else A.Line, RoundedCornerShape(16.dp))
            .clickable { onPick(tab) }.padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (tab.isPrivate) {
                IncognitoIcon(if (selected) A.Emerald else A.Gold, Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                tab.label,
                color = A.Text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (canLeft) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .semantics { contentDescription = "Move tab left" }
                        .clickable { onMove(tab, -1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u25C0", color = A.Gold, fontSize = 9.sp)
                }
            }
            if (canRight) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .semantics { contentDescription = "Move tab right" }
                        .clickable { onMove(tab, 1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u25B6", color = A.Gold, fontSize = 9.sp)
                }
            }
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .semantics { contentDescription = if (tab.muted) "Unmute tab" else "Mute tab" }
                    .clickable { onMuteTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(if (tab.muted) "\uD83D\uDD07" else "\uD83D\uDD0A", color = if (tab.muted) A.Gold else A.Muted, fontSize = 10.sp)
            }
            Box(
                Modifier.size(24.dp).clip(CircleShape).clickable { onCloseTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = A.Muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(5.dp))
        if (tab.isHome) {
            Text(if (tab.isPrivate) "Private \u00b7 not saved" else "Home", color = A.Muted, fontSize = 10.sp)
        } else {
            Text(tab.url, color = A.Muted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun LinkSheet(
    target: LinkTarget,
    onOpenNew: () -> Unit,
    onOpenPrivate: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    showBookworm: Boolean = false,
    showSonar: Boolean = false,
    onDownload: () -> Unit = {},
    onSaveImage: () -> Unit = {},
    onBookworm: () -> Unit = {},
    onSonar: () -> Unit = {},
    onAskPally: () -> Unit = {},
    onReadLater: () -> Unit = {},
    linkBookmarked: Boolean = false,
    onBookmarkLink: () -> Unit = {},
    onClose: () -> Unit
) {
    val title = when (target.kind) {
        "image" -> "Image"
        "media" -> "Media"
        else -> "Link"
    }
    val sub = if (target.label.isNotBlank()) target.label else target.url
    BaseSheet(title, sub, onClose) {
        Text(target.url, color = A.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                    .clickable { onOpenNew() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Open in new tab", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable { onOpenPrivate() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Open in private", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable { onCopy() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Copy link", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable { onShare() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Share link", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                .clickable { if (target.kind == "image") onSaveImage() else onDownload() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (target.kind == "image") "Save image" else "Download link",
                color = A.Text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable { onReadLater() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Read later", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable { onBookmarkLink() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (linkBookmarked) "Bookmarked \u2713" else "Bookmark link",
                    color = if (linkBookmarked) A.Emerald else A.Text,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0F3323))
                .border(1.dp, A.Emerald, RoundedCornerShape(16.dp))
                .clickable { onAskPally() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Ask Pally about link", color = A.Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        if (showBookworm || showSonar) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showBookworm) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                            .clickable { onBookworm() }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Open in Bookworm", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                if (showSonar) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                            .border(1.dp, A.Gold, RoundedCornerShape(16.dp))
                            .clickable { onSonar() }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Send to Sonar", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadsSheet(
    items: List<DownloadEntry>,
    onOpen: (DownloadEntry) -> Unit,
    onShare: (DownloadEntry) -> Unit = {},
    onDelete: (DownloadEntry) -> Unit = {},
    onRetry: (DownloadEntry) -> Unit = {},
    onPause: (DownloadEntry) -> Unit = {},
    onResume: (DownloadEntry) -> Unit = {},
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    val dlCtx = LocalContext.current
    val needle = q.trim().lowercase()
    val shown = if (needle.isEmpty()) items else items.filter {
        it.name.lowercase().contains(needle) || it.url.lowercase().contains(needle)
    }
    BaseSheet("Downloads", if (items.isEmpty()) "${items.size} saved in Downloads/Aurora" else "${shown.size} of ${items.size} saved in Downloads/Aurora", onClose) {
        if (items.isEmpty()) {
            Text(
                "Nothing downloaded yet. Files go to Downloads/Aurora.",
                color = A.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        } else {
            SheetSearchField(q, "Search downloads") { q = it }
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) {
                Text("No matching downloads", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            } else {
            shown.take(30).forEach { e ->
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                        .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                        .clickable { onOpen(e) }.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(e.name, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    val speedTxt = if (e.speed > 1f) " \u00b7 " + fmtSpeed(e.speed) else ""
                    val etaTxt = if (e.etaSec > 0) " \u00b7 " + fmtEta(e.etaSec) + " left" else ""
                    val status = when (e.status) {
                        "downloading" -> "Downloading\u2026 ${(e.progress * 100).toInt()}%$speedTxt$etaTxt"
                        "paused" -> "Paused \u00b7 ${(e.progress * 100).toInt()}%$speedTxt"
                        "done" -> "Saved \u00b7 ${fmtSize(e.total)} \u00b7 ${fmtTime(e.time)}"
                        else -> "Failed \u00b7 tap Retry to try again"
                    }
                    Text(status, color = if (e.status == "done") A.Emerald else A.Muted, fontSize = 11.sp)
                    if (e.status == "downloading" || e.status == "paused") {
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(A.Line)) {
                            Box(
                                Modifier.fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)).background(A.Emerald)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (e.status == "downloading") {
                            Text(
                                "Pause",
                                color = A.Gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onPause(e) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        if (e.status == "paused") {
                            Text(
                                "Resume download",
                                color = A.Emerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onResume(e) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        if (e.status == "failed") {
                            Text(
                                "Retry",
                                color = A.Emerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onRetry(e) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            "Share file",
                            color = A.Gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onShare(e) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text(
                            "Copy link",
                            color = A.Gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                try {
                                    val cm = dlCtx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("link", e.url))
                                } catch (_: Throwable) {
                                }
                            }.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Delete file",
                            color = A.Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onDelete(e) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            }
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClear() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Clear finished list", color = A.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun SheetSearchField(query: String, placeholder: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
            .border(1.dp, A.Line, RoundedCornerShape(14.dp))
            .semantics { contentDescription = placeholder }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(placeholder, color = A.Muted, fontSize = 13.sp, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                cursorBrush = SolidColor(A.Emerald),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Text("\u2715", color = A.Muted, fontSize = 13.sp, modifier = Modifier.clickable { onChange("") }.padding(start = 8.dp))
        }
    }
}

@Composable
fun BookmarksSheet(
    items: List<Bookmark>,
    onOpen: (Bookmark) -> Unit,
    onOpenNewTab: (Bookmark) -> Unit = {},
    onRemove: (Bookmark) -> Unit,
    onEdit: (String, String, String, String) -> Boolean = { _, _, _, _ -> false },
    onAdd: (String, String, String) -> Boolean = { _, _, _ -> false },
    onClose: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    var editingUrl by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("") }
    var folderFilter by remember { mutableStateOf("") }
    var sortAz by remember { mutableStateOf(false) }
    val inEditor = editingUrl.isNotBlank() || adding
    val needle = q.trim().lowercase()
    val shown = if (needle.isEmpty()) items else items.filter {
        it.title.lowercase().contains(needle) || it.url.lowercase().contains(needle)
    }
    val ordered = if (sortAz) shown.sortedBy { it.title.lowercase() } else shown
    BaseSheet("Bookmarks", if (items.isEmpty()) "" else "${shown.size} of ${items.size} saved", onClose) {
        if (inEditor) {
            Text(
                if (adding) "ADD BOOKMARK" else "EDIT BOOKMARK",
                color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (title.isEmpty()) Text("Bookmark name", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                        cursorBrush = SolidColor(A.Emerald),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Bookmark name" }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (url.isEmpty()) Text("Bookmark link (example.com)", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                    BasicTextField(
                        value = url,
                        onValueChange = { url = it },
                        singleLine = true,
                        textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                        cursorBrush = SolidColor(A.Emerald),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Bookmark link" }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (folder.isEmpty()) Text("Folder (optional)", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                    BasicTextField(
                        value = folder,
                        onValueChange = { folder = it },
                        singleLine = true,
                        textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                        cursorBrush = SolidColor(A.Emerald),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Bookmark folder" }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                        .clickable {
                            val ok = if (adding) onAdd(title, url, folder) else onEdit(editingUrl, title, url, folder)
                            if (ok) {
                                adding = false
                                editingUrl = ""
                                title = ""
                                url = ""
                                folder = ""
                            }
                        }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Save bookmark", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                        .clickable {
                            adding = false
                            editingUrl = ""
                            title = ""
                            url = ""
                            folder = ""
                        }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        } else {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                    .border(1.dp, A.Emerald, RoundedCornerShape(14.dp))
                    .clickable {
                        adding = true
                        editingUrl = ""
                        title = ""
                        url = ""
                        folder = ""
                    }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Add bookmark", color = A.Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (items.isEmpty()) {
                Text(
                    "No bookmarks yet. Tap Add bookmark, or open More on a page and tap Bookmark.",
                    color = A.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 14.dp)
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SheetSearchField(q, "Search bookmarks") { q = it } }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(A.Card)
                            .border(1.dp, A.Line, RoundedCornerShape(12.dp))
                            .semantics { contentDescription = "Sort bookmarks" }
                            .clickable { sortAz = !sortAz }.padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (sortAz) "A-Z" else "Newest", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                val folders = items.map { it.folder }.filter { it.isNotBlank() }.distinct()
                if (folders.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(if (folderFilter.isEmpty()) A.Emerald else A.Card)
                                .border(1.dp, if (folderFilter.isEmpty()) A.Emerald else A.Line, RoundedCornerShape(12.dp))
                                .clickable { folderFilter = "" }.padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("All folders", color = if (folderFilter.isEmpty()) A.EmeraldDeep else A.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        folders.take(4).forEach { f ->
                            Box(
                                Modifier.clip(RoundedCornerShape(12.dp)).background(if (folderFilter == f) A.Emerald else A.Card)
                                    .border(1.dp, if (folderFilter == f) A.Emerald else A.Line, RoundedCornerShape(12.dp))
                                    .clickable { folderFilter = f }.padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(f, color = if (folderFilter == f) A.EmeraldDeep else A.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val folderShown = if (folderFilter.isEmpty()) shown else shown.filter { it.folder == folderFilter }
                if (folderShown.isEmpty()) {
                    Text("No matching bookmarks", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
                } else {
                    (if (sortAz) folderShown.sortedBy { it.title.lowercase() } else folderShown).take(60).forEach { bm ->
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                                .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                                .clickable { onOpen(bm) }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(bm.title.ifBlank { bm.url }, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (bm.folder.isNotBlank()) "Folder: " + bm.folder else bm.url, color = A.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "New tab",
                                color = A.Emerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                    .semantics { contentDescription = "Open bookmark in new tab" }
                                    .clickable { onOpenNewTab(bm) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                            Text(
                                "Edit",
                                color = A.Gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                    .semantics { contentDescription = "Edit bookmark" }
                                    .clickable {
                                        adding = false
                                        editingUrl = bm.url
                                        title = bm.title
                                        url = bm.url
                                        folder = bm.folder
                                    }.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).clickable { onRemove(bm) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("\u2715", color = A.Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistorySheet(
    items: List<HistoryEntry>,
    onOpen: (HistoryEntry) -> Unit,
    onOpenNewTab: (HistoryEntry) -> Unit = {},
    onRemove: (HistoryEntry) -> Unit = {},
    onClear: () -> Unit,
    onClearHour: () -> Unit = {},
    onClearToday: () -> Unit = {},
    onClose: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    val needle = q.trim().lowercase()
    val shown = if (needle.isEmpty()) items else items.filter {
        it.title.lowercase().contains(needle) || it.url.lowercase().contains(needle)
    }
    BaseSheet("History", if (items.isEmpty()) "" else "${shown.size} of ${items.size} pages", onClose) {
        if (items.isEmpty()) {
            Text("No history yet. Pages you open show up here.", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            SheetSearchField(q, "Search history") { q = it }
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) {
                Text("No matching history", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            } else {
                var lastDay = ""
                shown.take(80).forEach { h ->
                    val day = fmtDay(h.time)
                    if (day.isNotEmpty() && day != lastDay) {
                        lastDay = day
                        Text(
                            day.uppercase(),
                            color = A.Gold,
                            fontSize = 10.sp,
                            letterSpacing = 1.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                            .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                            .clickable { onOpen(h) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(h.title.ifBlank { h.url }, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(h.url, color = A.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(fmtTime(h.time), color = A.Muted, fontSize = 10.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape)
                                        .semantics { contentDescription = "Open history page in new tab" }
                                        .clickable { onOpenNewTab(h) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("\u2197", color = A.Emerald, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape)
                                        .semantics { contentDescription = "Remove from history" }
                                        .clickable { onRemove(h) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("\u2715", color = A.Muted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(14.dp)).clickable { onClearHour() }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Clear last hour", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(14.dp)).clickable { onClearToday() }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Clear today", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(14.dp)).clickable { onClear() }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Clear all", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun ReadingListSheet(items: List<ReadingItem>, onOpen: (ReadingItem) -> Unit, onOpenNewTab: (ReadingItem) -> Unit = {}, onRemove: (ReadingItem) -> Unit, onClearAll: () -> Unit = {}, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var sortAz by remember { mutableStateOf(false) }
    val needle = q.trim().lowercase()
    val shown = if (needle.isEmpty()) items else items.filter {
        it.title.lowercase().contains(needle) || it.url.lowercase().contains(needle)
    }
    val ordered = if (sortAz) shown.sortedBy { it.title.lowercase() } else shown
    BaseSheet("Reading list", if (items.isEmpty()) "" else "${shown.size} of ${items.size} saved to read later", onClose) {
        if (items.isEmpty()) {
            Text(
                "Nothing saved yet. Open a page, tap More and tap Read later.",
                color = A.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SheetSearchField(q, "Search reading list") { q = it } }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(12.dp))
                        .semantics { contentDescription = "Sort reading list" }
                        .clickable { sortAz = !sortAz }.padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (sortAz) "A-Z" else "Newest", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) {
                Text("No matching reading list", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            } else {
            ordered.take(60).forEach { item ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                        .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                        .clickable { onOpen(item) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title.ifBlank { item.url }, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.url, color = A.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "New tab",
                        color = A.Emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .semantics { contentDescription = "Open reading list item in new tab" }
                            .clickable { onOpenNewTab(item) }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .semantics { contentDescription = "Remove from reading list" }
                            .clickable { onRemove(item) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("\u2715", color = A.Muted, fontSize = 12.sp)
                    }
                }
            }
            }
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClearAll() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Clear reading list", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun ShortcutsSheet(
    shortcuts: List<HomeShortcut>,
    currentUrl: String,
    onAdd: (String, String) -> Boolean,
    onUpdate: (Int, String, String) -> Boolean,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit = { _, _ -> },
    onReset: () -> Unit = {},
    onPinCurrent: () -> Boolean,
    onClose: () -> Unit
) {
    var editIndex by remember { mutableStateOf(-1) }
    var label by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    BaseSheet("Home shortcuts", "Pin, edit or remove the circles on the home screen", onClose) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onReset() }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Reset shortcuts", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        if (currentUrl.isNotBlank()) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                    .clickable { if (onPinCurrent()) { editIndex = -1; label = ""; url = "" } }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Pin current page", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
        }
        shortcuts.forEachIndexed { i, sc ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (editIndex == i) Color(0xFF0F3323) else A.Card)
                    .border(1.dp, if (editIndex == i) A.Emerald else A.Line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(sc.label, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sc.url, color = A.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(26.dp).clip(CircleShape).semantics { contentDescription = "Move shortcut left" }
                        .clickable { onMove(i, -1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2039", color = A.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    Modifier.size(26.dp).clip(CircleShape).semantics { contentDescription = "Move shortcut right" }
                        .clickable { onMove(i, 1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u203A", color = A.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Edit",
                    color = A.Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        editIndex = i
                        label = sc.label
                        url = sc.url
                    }.padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Box(
                    Modifier.size(30.dp).clip(CircleShape).clickable {
                        onRemove(i)
                        if (editIndex == i) { editIndex = -1; label = ""; url = "" }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2715", color = A.Muted, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (editIndex >= 0) "EDITING ${shortcuts.getOrNull(editIndex)?.label ?: ""}" else "ADD A SHORTCUT",
            color = A.Muted,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (label.isEmpty()) Text("Shortcut name", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                BasicTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(A.Emerald),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Shortcut name" }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (url.isEmpty()) Text("Shortcut link (example.com)", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                BasicTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(A.Emerald),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Shortcut link" }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                    .clickable {
                        if (editIndex >= 0) {
                            if (onUpdate(editIndex, label, url)) { editIndex = -1; label = ""; url = "" }
                        } else {
                            if (onAdd(label, url)) { label = ""; url = "" }
                        }
                    }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (editIndex >= 0) "Save changes" else "Add shortcut", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            if (editIndex >= 0) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                        .clickable { editIndex = -1; label = ""; url = "" }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun ReaderOverlay(article: ReaderArticle, onClose: () -> Unit, inReadingList: Boolean = false, onToggleReadLater: () -> Unit = {}) {
    val ctx = LocalContext.current
    var speaking by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val tts = remember {
        try {
            TextToSpeech(ctx.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
            }
        } catch (_: Throwable) {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Throwable) {
            }
        }
    }
    fun toggleSpeak() {
        val engine = tts ?: return
        if (speaking) {
            try {
                engine.stop()
            } catch (_: Throwable) {
            }
            speaking = false
            return
        }
        try {
            engine.language = Locale.US
            val body = (article.title + ". " + article.text).take(4000)
            engine.speak(body, TextToSpeech.QUEUE_FLUSH, null, "aurora-reader")
            speaking = true
        } catch (_: Throwable) {
        }
    }
    val readerPrefs = remember { ctx.getSharedPreferences("aurora_prefs", Context.MODE_PRIVATE) }
    var textSize by remember { mutableStateOf(readerPrefs.getFloat("reader_size", 17f)) }
    var theme by remember { mutableStateOf(readerPrefs.getInt("reader_theme", 0)) }
    var serif by remember { mutableStateOf(readerPrefs.getBoolean("reader_serif", true)) }
    var lineSpacing by remember { mutableStateOf(readerPrefs.getFloat("reader_line", 1.5f)) }
    val spacingLabel = when {
        lineSpacing < 1.45f -> "1.35\u00d7"
        lineSpacing < 1.65f -> "1.5\u00d7"
        lineSpacing < 1.9f -> "1.75\u00d7"
        else -> "2\u00d7"
    }
    val words = article.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    val readMin = ((words + 199) / 200).coerceAtLeast(1)
    val bg = when (theme) {
        1 -> Color(0xFFF4ECD8)
        2 -> Color(0xFFFAFAF7)
        else -> A.Ink
    }
    val fg = when (theme) {
        1 -> Color(0xFF3A2E1F)
        2 -> Color(0xFF16181C)
        else -> A.Text
    }
    val sub = when (theme) {
        1 -> Color(0xFF7A6547)
        2 -> Color(0xFF5A6070)
        else -> A.Muted
    }
    val chip = when (theme) {
        1 -> Color(0xFFE7DCC2)
        2 -> Color(0xFFEDEEE8)
        else -> A.Card
    }
    val line = when (theme) {
        1 -> Color(0xFFD2C3A2)
        2 -> Color(0xFFD8DAD2)
        else -> A.Line
    }
    val body = if (serif) A.Serif else FontFamily.SansSerif
    Column(
        Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Reader mode", color = sub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    (if (article.site.isNotBlank()) article.site + " \u00b7 " else "") + "$readMin min read",
                    color = sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = if (speaking) "Stop reading aloud" else "Read aloud" }
                    .clickable { toggleSpeak() }.padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (speaking) "Stop" else "Listen", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Reader theme" }
                    .clickable { theme = (theme + 1) % 3; readerPrefs.edit().putInt("reader_theme", theme).apply() }.padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when (theme) {
                        1 -> "Sepia"
                        2 -> "Light"
                        else -> "Dark"
                    },
                    color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Reader font" }
                    .clickable { serif = !serif; readerPrefs.edit().putBoolean("reader_serif", serif).apply() }.padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (serif) "Serif" else "Sans", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(chip).border(1.dp, line, CircleShape)
                    .clickable { if (textSize > 13f) { textSize -= 1f; readerPrefs.edit().putFloat("reader_size", textSize).apply() } },
                contentAlignment = Alignment.Center
            ) {
                Text("A-", color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(chip).border(1.dp, line, CircleShape)
                    .clickable { if (textSize < 24f) { textSize += 1f; readerPrefs.edit().putFloat("reader_size", textSize).apply() } },
                contentAlignment = Alignment.Center
            ) {
                Text("A+", color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(chip).border(1.dp, line, CircleShape)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = fg, fontSize = 15.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Copy article text" }
                    .clickable {
                        try {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(article.title, article.title + "\n\n" + article.text))
                            copied = true
                        } catch (_: Throwable) {
                        }
                    }.padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (copied) "Copied" else "Copy text", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Share article text" }
                    .clickable {
                        try {
                            val i = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, article.title)
                                putExtra(Intent.EXTRA_TEXT, article.title + "\n\n" + article.text)
                            }
                            ctx.startActivity(Intent.createChooser(i, "Share article").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Throwable) {
                        }
                    }.padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Share text", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Save article to reading list" }
                    .clickable { onToggleReadLater() }.padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (inReadingList) "Saved to list \u2713" else "Save to list", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(chip).border(1.dp, line, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Reader line spacing" }
                    .clickable {
                        lineSpacing = when {
                            lineSpacing < 1.45f -> 1.5f
                            lineSpacing < 1.65f -> 1.75f
                            lineSpacing < 1.9f -> 2.0f
                            else -> 1.35f
                        }
                        readerPrefs.edit().putFloat("reader_line", lineSpacing).apply()
                    }.padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Spacing $spacingLabel", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
        ) {
            Text(article.title, color = fg, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 31.sp)
            if (article.byline.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(article.byline, color = if (theme == 0) A.Gold else sub, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text(article.text, color = fg.copy(alpha = 0.92f), fontFamily = body, fontSize = textSize.sp, lineHeight = (textSize * lineSpacing).sp)
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
fun FindBar(
    query: String,
    info: FindInfo?,
    onQuery: (String) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Find in page", color = A.Muted, fontSize = 13.sp, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                cursorBrush = SolidColor(A.Emerald),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onNext() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        val label = when {
            info == null || query.isBlank() -> ""
            info.total <= 0 -> "No matches"
            else -> "${info.current}/${info.total}"
        }
        if (label.isNotEmpty()) {
            Text(label, color = A.Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
        Text("\u2191", color = A.Text, fontSize = 16.sp, modifier = Modifier.clickable { onPrev() }.padding(horizontal = 8.dp))
        Text("\u2193", color = A.Text, fontSize = 16.sp, modifier = Modifier.clickable { onNext() }.padding(horizontal = 8.dp))
        Text("\u2715", color = A.Muted, fontSize = 13.sp, modifier = Modifier.clickable { onClose() }.padding(horizontal = 6.dp))
    }
}

@Composable
fun PermissionsSheet(
    host: String,
    camera: Boolean,
    microphone: Boolean,
    location: Boolean,
    notifications: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    val rows = listOf(
        Triple("camera", "Camera", camera),
        Triple("microphone", "Microphone", microphone),
        Triple("location", "Location", location),
        Triple("notifications", "Notifications", notifications)
    )
    BaseSheet("Site permissions", if (host.isBlank()) "Open a page first" else "For $host only", onClose) {
        rows.forEach { (id, label, on) ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(14.dp)).clickable { onToggle(id, !on) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = A.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (on) "Allowed on $host" else "Blocked on $host", color = A.Muted, fontSize = 11.sp)
                }
                Text(if (on) "ON" else "BLOCKED", color = if (on) A.Emerald else A.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text("Tap a permission to allow or block it for this site.", color = A.Muted, fontSize = 11.sp)
    }
}

@Composable
fun OfflinePagesSheet(
    items: List<OfflinePage>,
    onOpen: (OfflinePage) -> Unit,
    onRemove: (OfflinePage) -> Unit,
    onClose: () -> Unit
) {
    BaseSheet("Saved pages", if (items.isEmpty()) "Pages saved to read offline" else "${items.size} saved offline", onClose) {
        if (items.isEmpty()) {
            Text("Nothing saved yet. Open a page, then tap More and Save offline.", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            items.take(40).forEach { page ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(14.dp)).clickable { onOpen(page) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(page.title.ifBlank { page.url }, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(page.url, color = A.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Saved offline \u00b7 " + fmtTime(page.time), color = A.Muted, fontSize = 10.sp)
                    }
                    Text(
                        "Open",
                        color = A.Emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpen(page) }.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        "Remove",
                        color = A.Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).semantics { contentDescription = "Remove offline page" }.clickable { onRemove(page) }.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

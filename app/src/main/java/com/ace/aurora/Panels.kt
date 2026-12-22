package com.ace.aurora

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape).clickable { onClose() },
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
    onNewTab: () -> Unit,
    onNewPrivate: () -> Unit,
    onCloseAll: () -> Unit,
    onClose: () -> Unit
) {
    BaseSheet("Tabs", "${tabs.size} open", onClose) {
        tabs.forEach { tab ->
            val selected = tab.id == activeId
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (selected) Color(0xFF0F3323) else A.Card)
                    .border(1.dp, if (selected) A.Emerald else A.Line, RoundedCornerShape(14.dp))
                    .clickable { onPick(tab) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tab.isPrivate) {
                            Text("\uD83D\uDD76 ", fontSize = 12.sp, color = A.Gold)
                        }
                        Text(
                            tab.label,
                            color = A.Text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!tab.isHome) {
                        Text(
                            tab.url,
                            color = A.Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape).clickable { onCloseTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2715", color = A.Muted, fontSize = 13.sp)
                }
            }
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
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onNewPrivate() }.padding(vertical = 12.dp),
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
        if (tabs.size > 1) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onCloseAll() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Close all tabs", color = A.Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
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
    }
}

@Composable
fun DownloadsSheet(items: List<DownloadEntry>, onOpen: (DownloadEntry) -> Unit, onClear: () -> Unit, onClose: () -> Unit) {
    BaseSheet("Downloads", "${items.size} saved in Downloads/Aurora", onClose) {
        if (items.isEmpty()) {
            Text(
                "Nothing downloaded yet. Files go to Downloads/Aurora.",
                color = A.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        } else {
            items.take(30).forEach { e ->
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                        .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                        .clickable { onOpen(e) }.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(e.name, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    val status = when (e.status) {
                        "downloading" -> "Downloading\u2026 ${(e.progress * 100).toInt()}%"
                        "done" -> "Saved \u00b7 ${fmtSize(e.total)} \u00b7 ${fmtTime(e.time)}"
                        else -> "Failed \u00b7 tap to see where it was meant to go"
                    }
                    Text(status, color = if (e.status == "done") A.Emerald else A.Muted, fontSize = 11.sp)
                    if (e.status == "downloading") {
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(A.Line)) {
                            Box(
                                Modifier.fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)).background(A.Emerald)
                            )
                        }
                    }
                }
            }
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
fun BookmarksSheet(items: List<Bookmark>, onOpen: (Bookmark) -> Unit, onRemove: (Bookmark) -> Unit, onClose: () -> Unit) {
    BaseSheet("Bookmarks", if (items.isEmpty()) "" else "${items.size} saved", onClose) {
        if (items.isEmpty()) {
            Text("No bookmarks yet. Open More on a page and tap Bookmark.", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            items.take(60).forEach { bm ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                        .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                        .clickable { onOpen(bm) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(bm.title.ifBlank { bm.url }, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bm.url, color = A.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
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

@Composable
fun HistorySheet(items: List<HistoryEntry>, onOpen: (HistoryEntry) -> Unit, onClear: () -> Unit, onClose: () -> Unit) {
    BaseSheet("History", if (items.isEmpty()) "" else "${items.size} pages", onClose) {
        if (items.isEmpty()) {
            Text("No history yet. Pages you open show up here.", color = A.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            items.take(80).forEach { h ->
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
                    Text(fmtTime(h.time), color = A.Muted, fontSize = 10.sp)
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClear() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Clear history", color = A.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun ReaderOverlay(article: ReaderArticle, onClose: () -> Unit) {
    var textSize by remember { mutableStateOf(17f) }
    Column(
        Modifier.fillMaxSize().background(A.Ink).statusBarsPadding().navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Reader mode", color = A.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (article.site.isNotBlank()) {
                    Text(article.site, color = A.Muted, fontSize = 11.sp)
                }
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape)
                    .clickable { if (textSize > 13f) textSize -= 1f },
                contentAlignment = Alignment.Center
            ) {
                Text("A-", color = A.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape)
                    .clickable { if (textSize < 24f) textSize += 1f },
                contentAlignment = Alignment.Center
            ) {
                Text("A+", color = A.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = A.Text, fontSize = 15.sp)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
        ) {
            Text(article.title, color = A.Text, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 31.sp)
            if (article.byline.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(article.byline, color = A.Gold, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text(article.text, color = A.Text.copy(alpha = 0.92f), fontFamily = A.Serif, fontSize = textSize.sp, lineHeight = (textSize * 1.5f).sp)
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
        val label = if (info != null && query.isNotBlank()) "${info.current}/${info.total}" else ""
        if (label.isNotEmpty()) {
            Text(label, color = A.Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
        Text("\u2191", color = A.Text, fontSize = 16.sp, modifier = Modifier.clickable { onPrev() }.padding(horizontal = 8.dp))
        Text("\u2193", color = A.Text, fontSize = 16.sp, modifier = Modifier.clickable { onNext() }.padding(horizontal = 8.dp))
        Text("\u2715", color = A.Muted, fontSize = 13.sp, modifier = Modifier.clickable { onClose() }.padding(horizontal = 6.dp))
    }
}

package com.ace.aurora

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

@Composable
fun HomeScreen(
    stats: HomeStats,
    recent: List<HistoryEntry>,
    shortcuts: List<HomeShortcut>,
    onContinue: () -> Unit,
    onRecent: (HistoryEntry) -> Unit,
    onShortcut: (HomeShortcut) -> Unit,
    onEditShortcuts: () -> Unit,
    onClearRecent: () -> Unit = {},
    bookmarks: List<Bookmark> = emptyList(),
    onBookmark: (Bookmark) -> Unit = {},
    onBookmarkNew: (Bookmark) -> Unit = {},
    onSeeBookmarks: () -> Unit = {},
    reading: List<ReadingItem> = emptyList(),
    onReading: (ReadingItem) -> Unit = {},
    onReadingNew: (ReadingItem) -> Unit = {},
    onSeeReading: () -> Unit = {},
    onTopSite: (TopSite) -> Unit = {},
    onTopSiteNew: (TopSite) -> Unit = {},
    onRecentNew: (HistoryEntry) -> Unit = {},
    onSeeRecent: () -> Unit = {},
    onSeeTopSites: () -> Unit = {},
    onPrivate: () -> Unit = {},
    onClosePrivate: () -> Unit = {}
) {
    Box(
        Modifier.fillMaxSize()
            .background(
                if (stats.privateTab) Brush.verticalGradient(listOf(Color(0xFF0A0C11), Color(0xFF15181E), Color(0xFF0A0C11)))
                else Brush.verticalGradient(listOf(Color(0xFF070B12), Color(0xFF0A1322), Color(0xFF070B12)))
            )
    ) {
        if (stats.privateTab) {
            PrivateHome(blocked = stats.blocked, blockAds = stats.blockAds, onClosePrivate = onClosePrivate)
        } else {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Masthead()
            Spacer(Modifier.height(14.dp))
            HeroCard(stats = stats, onContinue = onContinue, onPrivate = onPrivate)
            Spacer(Modifier.height(14.dp))
            ShortcutRow(shortcuts, onShortcut, onEditShortcuts)
            if (bookmarks.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                BookmarksRow(bookmarks, onBookmark, onSeeBookmarks, onBookmarkNew)
            }
            if (reading.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                ReadingRow(reading, onReading, onSeeReading, onReadingNew)
            }
            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                RecentRow(recent, onRecent, onClearRecent, onSeeRecent, onRecentNew)
                val top = topSitesFrom(recent)
                if (top.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    TopSitesRow(top, onTopSite, onSeeTopSites, onTopSiteNew)
                }
            }
            Spacer(Modifier.height(12.dp))
            StatsStrip(stats)
            Spacer(Modifier.height(12.dp))
            FooterLine("AURORA 2.9 \u00b7 GeckoView engine \u00b7 nothing leaves your phone")
            Spacer(Modifier.height(10.dp))
        }
        }
    }
}

@Composable
fun PrivateHome(blocked: Int, blockAds: Boolean, onClosePrivate: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(26.dp))
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(A.Graphite2)
                .border(1.5.dp, A.Gold.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            IncognitoIcon(A.Gold, Modifier.size(46.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "You've gone Incognito",
            color = A.Text,
            fontFamily = A.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text("PRIVATE BROWSING IN AURORA", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(A.Graphite)
                .border(1.dp, A.GraphiteLine, RoundedCornerShape(22.dp)).padding(16.dp)
        ) {
            PrivatePoint("History and cookies are not saved", "Pages you open in private tabs stay out of your history, and their cookies and site data are cleared when the tabs close.", A.Emerald)
            Spacer(Modifier.height(12.dp))
            PrivatePoint("Downloads and bookmarks are still saved", "Anything you download or bookmark is kept just like in a normal tab.", A.Gold)
            Spacer(Modifier.height(12.dp))
            PrivatePoint("Your network can still see your visits", "Sites you visit, your school or workplace and your internet provider may still see your activity.", A.Spy)
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(A.Gold)
                .clickable { onClosePrivate() }.padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Close private tabs", color = A.Ink, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(A.Graphite2)
                .border(1.dp, A.GraphiteLine, RoundedCornerShape(18.dp)).padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IncognitoIcon(A.Emerald, Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("$blocked blocked", color = A.Muted, fontSize = 12.sp)
            Spacer(Modifier.width(14.dp))
            Text(if (blockAds) "Shield ON" else "Shield OFF", color = A.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(16.dp))
        FooterLine("AURORA 2.9 \u00b7 private tab \u00b7 nothing is saved")
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun PrivatePoint(title: String, body: String, dot: Color) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(body, color = A.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun Masthead() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "AURORA",
            style = TextStyle(
                brush = Brush.linearGradient(listOf(Color(0xFF3DDC84), Color(0xFF8BF3BC), Color(0xFF1FB6A6))),
                fontFamily = A.Serif,
                fontWeight = FontWeight.Black,
                fontSize = 46.sp,
                letterSpacing = 7.sp
            )
        )
        Spacer(Modifier.height(2.dp))
        Flourish(Modifier.width(200.dp).height(16.dp))
    }
}

@Composable
fun Flourish(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path()
        p.moveTo(w * 0.04f, h * 0.50f)
        p.cubicTo(w * 0.28f, h * 0.05f, w * 0.40f, h * 0.95f, w * 0.50f, h * 0.50f)
        p.cubicTo(w * 0.60f, h * 0.05f, w * 0.72f, h * 0.95f, w * 0.96f, h * 0.50f)
        drawPath(p, A.Gold, style = Stroke(width = h * 0.16f, cap = StrokeCap.Round))
        drawCircle(A.Gold, radius = h * 0.30f, center = Offset(w * 0.50f, h * 0.50f))
        drawCircle(A.Ink, radius = h * 0.12f, center = Offset(w * 0.50f, h * 0.50f))
    }
}

@Composable
fun HeroCard(stats: HomeStats, onContinue: () -> Unit, onPrivate: () -> Unit = {}) {
    val t = rememberInfiniteTransition(label = "heroGlow")
    val shift by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "shift"
    )
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greet = when {
        hour < 12 -> "Good morning, Ahmed"
        hour < 18 -> "Good afternoon, Ahmed"
        else -> "Good evening, Ahmed"
    }
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF0E1C2B), Color(0xFF0A1520), Color(0xFF0B1A17))))
            .border(1.dp, Brush.linearGradient(listOf(A.Gold.copy(alpha = 0.60f), A.Emerald.copy(alpha = 0.45f), A.Line)), shape)
    ) {
        AuroraGlow(shift, Modifier.matchParentSize())
        Column(Modifier.padding(18.dp)) {
            Text(greet, color = A.Text, fontFamily = A.Serif, fontWeight = FontWeight.Bold, fontSize = 23.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                if (stats.privateTab) "Private tab \u00b7 nothing is saved"
                else if (stats.lastTitle.isNotBlank()) "Pick up where you left off: ${stats.lastTitle.take(44)}"
                else "Pick up where you left off, or jump to a shortcut",
                color = A.Muted,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(A.Emerald).clickable { onContinue() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayIcon(A.EmeraldDeep, Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (stats.lastTitle.isNotBlank()) "Continue" else "Browse", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onPrivate() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IncognitoIcon(A.Gold, Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Private", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
fun AuroraGlow(shift: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(brush = Brush.radialGradient(colors = listOf(A.Emerald.copy(alpha = 0.42f), Color.Transparent), center = Offset(w * (0.12f + 0.76f * shift), h * 0.18f), radius = w * 0.52f))
        drawRect(brush = Brush.radialGradient(colors = listOf(A.Gold.copy(alpha = 0.26f), Color.Transparent), center = Offset(w * (0.90f - 0.66f * shift), h * 0.80f), radius = w * 0.46f))
        drawRect(brush = Brush.radialGradient(colors = listOf(Color(0xFF35B6FF).copy(alpha = 0.22f), Color.Transparent), center = Offset(w * (0.50f + 0.25f * (shift - 0.5f)), h * 0.95f), radius = w * 0.50f))
    }
}

@Composable
fun ShortcutRow(shortcuts: List<HomeShortcut>, onShortcut: (HomeShortcut) -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(A.Card2)
            .border(1.dp, A.Line, RoundedCornerShape(22.dp)).padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(shortcuts) { _, sc ->
                Shortcut(sc.label, onClick = { onShortcut(sc) }) { ShortcutGlyph(sc) }
            }
        }
        Spacer(Modifier.width(4.dp))
        Column(
            Modifier.clip(RoundedCornerShape(16.dp)).semantics { contentDescription = "Edit shortcuts" }.clickable { onEdit() }.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF0B1320)).border(1.5.dp, A.Line, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("\u270E", color = A.Gold, fontSize = 20.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text("Edit", color = A.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun ShortcutGlyph(sc: HomeShortcut) {
    val key = (sc.label + " " + sc.url).lowercase()
    when {
        key.contains("youtube") -> YouTubeGlyph(A.Gold, Modifier.size(24.dp))
        key.contains("scribd") -> ScribdGlyph(A.Gold, Modifier.size(22.dp))
        key.contains("book") -> BookGlyph(A.Gold, Modifier.size(24.dp))
        key.contains("quran") -> CrescentGlyph(A.Gold, Modifier.size(24.dp))
        else -> GlobeIcon(A.Gold, Modifier.size(22.dp))
    }
}

@Composable
fun Shortcut(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        Modifier.widthIn(max = 74.dp).clip(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF0B1320)).border(1.5.dp, A.Gold, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = A.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StatsStrip(stats: HomeStats) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(A.Card2)
            .border(1.dp, A.Line, RoundedCornerShape(20.dp)).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Stat(stats.tabCount.toString(), "TABS", Modifier.weight(1f))
        Stat(stats.blocked.toString(), "BLOCKED", Modifier.weight(1f))
        Stat(if (stats.blockAds) "ON" else "OFF", "SHIELD", Modifier.weight(1f))
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = A.Emerald, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 20.sp)
        Text(label, color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun BookmarksRow(items: List<Bookmark>, onOpen: (Bookmark) -> Unit, onSeeAll: () -> Unit, onOpenNew: (Bookmark) -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(A.Card2)
            .border(1.dp, A.Line, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("BOOKMARKS", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "See all bookmarks" }
                    .clickable { onSeeAll() }.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("See all", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(4.dp))
        items.take(4).forEach { bm ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(bm) }
                    .padding(vertical = 7.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(A.Emerald))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        bm.title.ifBlank { bm.url },
                        color = A.Text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(bm.url, color = A.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .semantics { contentDescription = "Open in new tab" }
                        .clickable { onOpenNew(bm) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2197", color = A.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ReadingRow(items: List<ReadingItem>, onOpen: (ReadingItem) -> Unit, onSeeAll: () -> Unit, onOpenNew: (ReadingItem) -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(A.Card2)
            .border(1.dp, A.Line, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("READ LATER", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "See reading list" }
                    .clickable { onSeeAll() }.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("See all", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(4.dp))
        items.take(4).forEach { item ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(item) }
                    .padding(vertical = 7.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(A.Gold))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title.ifBlank { item.url },
                        color = A.Text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(item.url, color = A.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .semantics { contentDescription = "Open in new tab" }
                        .clickable { onOpenNew(item) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2197", color = A.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun TopSitesRow(items: List<TopSite>, onOpen: (TopSite) -> Unit, onSeeAll: () -> Unit = {}, onOpenNew: (TopSite) -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(A.Card2)
            .border(1.dp, A.Line, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("TOP SITES", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "See all top sites" }
                    .clickable { onSeeAll() }.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("See all", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(4.dp))
        items.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(s) }
                    .padding(vertical = 7.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(A.Emerald))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.host,
                        color = A.Text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(s.title, color = A.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .semantics { contentDescription = "Open in new tab" }
                        .clickable { onOpenNew(s) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2197", color = A.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (s.count == 1) "1 visit" else "${s.count} visits",
                    color = A.Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun RecentRow(items: List<HistoryEntry>, onOpen: (HistoryEntry) -> Unit, onClear: () -> Unit = {}, onSeeAll: () -> Unit = {}, onOpenNew: (HistoryEntry) -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(A.Card2)
            .border(1.dp, A.Line, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("RECENT", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "See all recent" }
                    .clickable { onSeeAll() }.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("See all", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "Clear recent" }
                    .clickable { onClear() }.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("Clear", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(4.dp))
        items.take(4).forEach { h ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(h) }
                    .padding(vertical = 7.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(A.Gold))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        h.title.ifBlank { h.url },
                        color = A.Text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(h.url, color = A.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .semantics { contentDescription = "Open in new tab" }
                        .clickable { onOpenNew(h) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2197", color = A.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

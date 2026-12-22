package com.ace.aurora

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DetectSheet(state: DetectState, onClose: () -> Unit, onRefresh: () -> Unit, onSend: (VideoItem) -> Unit, onOpen: (VideoItem) -> Unit) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF0C1420)).border(1.dp, A.Line, shape)
            .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF2A3648)))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Detect videos", color = A.Text, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 24.sp)
                val sub = when {
                    state.loading -> "Scanning this page\u2026"
                    state.error.isNotBlank() -> state.error
                    state.scanned -> "Scanned this page \u00b7 ${state.items.size} found"
                    else -> "Open a page, then scan it"
                }
                Text(sub, color = if (state.error.isNotBlank() && !state.loading) A.Gold else A.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = A.Muted, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (state.pageUrl.isNotBlank()) {
            Text(state.pageUrl, color = A.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
        }
        when {
            state.loading -> {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Looking for video, audio, streams and embeds\u2026", color = A.Muted, fontSize = 13.sp)
                }
            }
            state.items.isEmpty() -> {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                        .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DetectIcon(A.Gold, Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.error.isNotBlank()) state.error else "No videos found on this page",
                        color = A.Text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Try a page that is playing a video, or one with an embedded player, then scan again",
                        color = A.Muted,
                        fontSize = 12.sp
                    )
                }
            }
            else -> {
                state.items.take(12).forEachIndexed { i, item ->
                    VideoFoundRow(i + 1, item, onOpen = { onOpen(item) }, onClick = { onSend(item) })
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                        .clickable { onSend(state.items.first()) }.padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Download with Sonar?", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tap any result to send its link to Sonar \u00b7 the link is also copied",
                    color = A.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onRefresh() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Scan again", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClose() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Close", color = A.Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        FooterLine("Scans video/audio tags, source files, streams (.m3u8/.mpd), embeds, YouTube links, page data and player URLs")
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun VideoFoundRow(index: Int, item: VideoItem, onOpen: () -> Unit, onClick: () -> Unit) {
    val kindLabel = when (item.kind) {
        "audio" -> "AUDIO"
        "stream" -> "STREAM"
        "embed" -> "EMBED"
        else -> "VIDEO"
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
            .border(1.dp, A.Line, RoundedCornerShape(14.dp)).clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(A.Emerald.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(index.toString(), color = A.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title.ifBlank { item.url },
                color = A.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                lineHeight = 16.sp,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(kindLabel, color = A.Muted, fontSize = 11.sp)
            Text(item.url, color = A.Muted.copy(alpha = 0.7f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(A.Card2)
                    .border(1.dp, A.Line, RoundedCornerShape(10.dp)).clickable { onOpen() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("Open", color = A.Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text("Sonar \u203a", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

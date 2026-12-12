package com.swipeclean

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private data class Tile(val scope: Scope, val cover: MediaItem?, val count: Int, val subtitle: String)

@Composable
fun HomeScreen(items: List<MediaItem>, loaded: Boolean, onOpen: (Scope) -> Unit, onClean: () -> Unit) {
    val tiles = remember(items) {
        val pics = items.filter { !it.isVideo }
        val vids = items.filter { it.isVideo }
        val albums = items.groupBy { it.bucketId }.values
            .sortedByDescending { it.size }
            .map { list ->
                val f = list.first()
                Tile(Scope.Album(f.bucketId, f.bucketName), f, list.size, "${list.size} items")
            }
        listOf(
            Tile(Scope.Pictures, pics.firstOrNull(), pics.size, "${pics.size} photos"),
            Tile(Scope.Videos, vids.firstOrNull(), vids.size, "${vids.size} videos"),
        ) to albums
    }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(span = { GridItemSpan(2) }) {
                Column(Modifier.padding(bottom = 4.dp)) {
                    Text("Declutter", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (loaded) "${items.size} items · ${formatSize(items.sumOf { it.size })}" else "Loading…",
                        color = Color.Gray,
                    )
                }
            }
            items(tiles.first) { TileCard(it, big = true) { onOpen(it.scope) } }
            if (tiles.second.isNotEmpty()) item(span = { GridItemSpan(2) }) {
                Text("Albums", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            }
            items(tiles.second) { TileCard(it, big = false) { onOpen(it.scope) } }
        }
        CleanButton(Modifier.align(Alignment.BottomCenter), enabled = items.isNotEmpty(), onClick = onClean)
    }
}

@Composable
private fun TileCard(t: Tile, big: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(if (big) 1f else 1f)
            .clip(RoundedCornerShape(16.dp)).background(Color(0xFF22222B)).clickable(onClick = onClick)
    ) {
        if (t.cover != null) AsyncImage(t.cover.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(t.scope.title, fontWeight = FontWeight.Bold, fontSize = if (big) 20.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
            Text(t.subtitle, fontSize = 13.sp, color = Color(0xFFDDDDDD))
        }
    }
}

@Composable
fun CleanButton(modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
        modifier = modifier.navigationBarsPadding().padding(bottom = 24.dp),
    ) { Text("Clean", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun GridScreen(scope: Scope, items: List<MediaItem>, onBack: () -> Unit, onItem: (MediaItem) -> Unit, onClean: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Back", fontSize = 16.sp) }
                Column(Modifier.weight(1f)) {
                    Text(scope.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${items.size} items · ${formatSize(items.sumOf { it.size })}", color = Color.Gray, fontSize = 13.sp)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items, key = { it.id }) { m ->
                    Box(Modifier.aspectRatio(1f).background(Color(0xFF22222B)).clickable { onItem(m) }) {
                        AsyncImage(m.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (m.isVideo) Text(
                            "▶ " + formatDuration(m.durationMs), fontSize = 11.sp, color = Color.White,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                .background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
        CleanButton(Modifier.align(Alignment.BottomCenter), enabled = items.isNotEmpty(), onClick = onClean)
    }
}

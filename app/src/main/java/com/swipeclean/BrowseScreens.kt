package com.swipeclean

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.NumberFormat

private data class Album(val scope: Scope.Album, val items: List<MediaItem>)

fun count(n: Int): String = NumberFormat.getIntegerInstance().format(n)
private fun plural(n: Int, one: String, many: String) = "${count(n)} ${if (n == 1) one else many}"

@Composable
fun HomeScreen(items: List<MediaItem>, loaded: Boolean, kept: KeptStore, updateNote: @Composable () -> Unit = {}, onOpen: (Scope) -> Unit, onClean: () -> Unit) {
    val pics = remember(items) { items.filter { !it.isVideo } }
    val vids = remember(items) { items.filter { it.isVideo } }
    val albums = remember(items) {
        items.groupBy { it.bucketId }.values.sortedByDescending { it.size }
            .map { Album(Scope.Album(it.first().bucketId, it.first().bucketName), it) }
    }

    Box(Modifier.fillMaxSize().background(Ink.Lighttable)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 24.dp)) {
                    Text("Declutter", style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            !loaded -> "Reading your gallery"
                            items.isEmpty() -> "No photos or videos on this phone yet"
                            else -> "${plural(items.size, "photo or video", "photos and videos")}, ${formatSize(items.sumOf { it.size })} in total"
                        },
                        style = MaterialTheme.typography.bodyLarge, color = Ink.Graphite,
                    )
                }
            }
            item { updateNote() }
            item {
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PrintTile("Pictures", withKept(plural(pics.size, "photo", "photos"), kept.countIn(pics)), pics.firstOrNull(), Modifier.weight(1f)) { onOpen(Scope.Pictures) }
                    PrintTile("Videos", withKept(plural(vids.size, "video", "videos"), kept.countIn(vids)), vids.firstOrNull(), Modifier.weight(1f)) { onOpen(Scope.Videos) }
                }
            }
            if (albums.isNotEmpty()) item {
                Text(
                    "Albums", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 4.dp),
                )
            }
            items(albums, key = { it.scope.bucketId }) { a -> AlbumRow(a, kept.countIn(a.items)) { onOpen(a.scope) } }
        }
        CleanDock("Clean everything", enabled = items.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter), onClick = onClean)
    }
}

/** A photo print: white border, the cover image, caption written underneath. */
@Composable
private fun PrintTile(title: String, caption: String, cover: MediaItem?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.82f)
                .shadow(3.dp, RoundedCornerShape(2.dp))
                .background(Ink.Print).padding(7.dp)
                .background(Ink.Rule)
        ) {
            if (cover != null) AsyncImage(cover.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = Ink.Graphite)
    }
}

/** An album as a strip cut from a contact sheet. */
@Composable
private fun AlbumRow(a: Album, keptCount: Int, kept: KeptStore = LocalKept.current, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                a.scope.name, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (keptCount > 0) Text(
                "${count(keptCount)} kept", style = MaterialTheme.typography.bodyMedium, color = Ink.Pick,
                modifier = Modifier.padding(end = 10.dp),
            )
            Text(count(a.items.size), style = MaterialTheme.typography.bodyMedium, color = Ink.Graphite)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().background(Ink.Print).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(4) { i ->
                Box(Modifier.weight(1f).aspectRatio(1f).background(Ink.Rule)) {
                    a.items.getOrNull(i)?.let {
                        AsyncImage(it.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (kept.contains(it.id)) KeptRing(Modifier.align(Alignment.TopEnd).padding(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun CleanDock(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Ink.Lighttable))
            .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp)
    ) {
        Button(
            onClick = onClick, enabled = enabled,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Ink.Ink, contentColor = Ink.Print),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
fun GridScreen(scope: Scope, items: List<MediaItem>, kept: KeptStore, onBack: () -> Unit, onItem: (MediaItem) -> Unit, onClean: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.Lighttable)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp, top = 4.dp)) {
                Text("Back", color = Ink.Graphite)
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                Text(scope.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    withKept("${plural(items.size, "item", "items")}, ${formatSize(items.sumOf { it.size })}", kept.countIn(items)),
                    style = MaterialTheme.typography.bodyMedium, color = Ink.Graphite,
                )
            }
            // Contact sheet: white paper, tight frames.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                modifier = Modifier.fillMaxSize().background(Ink.Print),
                contentPadding = PaddingValues(start = 3.dp, end = 3.dp, top = 3.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(items, key = { it.id }) { m ->
                    Box(Modifier.aspectRatio(1f).background(Ink.Rule).clickable { onItem(m) }) {
                        AsyncImage(m.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (kept.contains(m.id)) KeptRing(Modifier.align(Alignment.TopEnd).padding(5.dp))
                        if (m.isVideo) Text(
                            formatDuration(m.durationMs), style = MaterialTheme.typography.labelMedium, color = Ink.Print,
                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        val label = when (scope) {
            Scope.All -> "Clean everything"
            else -> "Clean ${scope.title}"
        }
        CleanDock(label, enabled = items.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter), onClick = onClean)
    }
}

private fun withKept(text: String, kept: Int) = if (kept > 0) "$text, ${count(kept)} kept" else text

val LocalKept = androidx.compose.runtime.staticCompositionLocalOf<KeptStore> { error("KeptStore not provided") }

/** The grease-pencil ring used for "kept", shrunk to a corner mark on a white halo. */
@Composable
fun KeptRing(modifier: Modifier, size: androidx.compose.ui.unit.Dp = 18.dp) {
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val c = center; val r = this.size.minDimension / 2
        drawCircle(Ink.Print.copy(alpha = 0.92f), r, c)
        drawArc(
            Ink.Pick, startAngle = -110f, sweepAngle = 375f, useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(c.x - r * 0.62f, c.y - r * 0.58f),
            size = androidx.compose.ui.geometry.Size(r * 1.24f, r * 1.16f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.3f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
}

sealed class UpdateState {
    data class Available(val update: Update) : UpdateState()
    data class Downloading(val update: Update, val progress: Float) : UpdateState()
    data class NeedsPermission(val update: Update, val apk: java.io.File) : UpdateState()
    data class Failed(val update: Update, val message: String) : UpdateState()
}

/** A slip of paper on the light table announcing a new version. */
@Composable
fun UpdateNote(state: UpdateState, onUpdate: () -> Unit, onLater: () -> Unit) {
    val version = when (state) {
        is UpdateState.Available -> state.update.version
        is UpdateState.Downloading -> state.update.version
        is UpdateState.NeedsPermission -> state.update.version
        is UpdateState.Failed -> state.update.version
    }
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp).fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(2.dp)).background(Ink.Print).padding(16.dp)
    ) {
        Text("Version $version is ready", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            when (state) {
                is UpdateState.Available -> "Update now to get the latest improvements. Your kept photos stay as they are."
                is UpdateState.Downloading -> "Downloading, ${(state.progress * 100).toInt()}%"
                is UpdateState.NeedsPermission -> "Allow Declutter to install updates, then come back here to finish."
                is UpdateState.Failed -> "${state.message}. Check your connection and try again."
            },
            style = MaterialTheme.typography.bodyMedium, color = Ink.Graphite,
        )
        if (state is UpdateState.Downloading) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { state.progress }, color = Ink.Pick, trackColor = Ink.Lighttable,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(Modifier.padding(top = 8.dp)) {
                Button(
                    onClick = onUpdate, shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Ink.Ink, contentColor = Ink.Print),
                ) {
                    Text(
                        when (state) {
                            is UpdateState.NeedsPermission -> "Allow installing"
                            is UpdateState.Failed -> "Try again"
                            else -> "Update"
                        }
                    )
                }
                TextButton(onClick = onLater) { Text("Later", color = Ink.Graphite) }
            }
        }
    }
}

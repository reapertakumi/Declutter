package com.swipeclean

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.NumberFormat

fun count(n: Int): String = NumberFormat.getIntegerInstance().format(n)
private fun plural(n: Int, one: String, many: String) = "${count(n)} ${if (n == 1) one else many}"

val LocalKept = androidx.compose.runtime.staticCompositionLocalOf<KeptStore> { error("KeptStore not provided") }

private data class Group(val scope: Scope, val items: List<MediaItem>)

// The home grid has 6 columns: big tiles span 3, albums span 3, months span 2.
private const val COLS = 6

@Composable
fun HomeScreen(
    items: List<MediaItem>, loaded: Boolean, kept: KeptStore,
    byMonth: Boolean, onByMonth: (Boolean) -> Unit,
    updateNote: @Composable () -> Unit = {},
    onOpen: (Scope) -> Unit, onClean: () -> Unit,
) {
    val pics = remember(items) { items.filter { !it.isVideo } }
    val vids = remember(items) { items.filter { it.isVideo } }
    val albums = remember(items) {
        items.groupBy { it.bucketId }.values.sortedByDescending { it.size }
            .map { Group(Scope.Album(it.first().bucketId, it.first().bucketName), it) }
    }
    // Newest month first, grouped under their year.
    val years = remember(items) {
        items.groupBy { monthKey(it.date) }.entries.sortedByDescending { it.key }
            .map { (k, list) -> Group(Scope.Month(k / 12, k % 12), list) }
            .groupBy { (it.scope as Scope.Month).year }
    }

    Box(Modifier.fillMaxSize().background(Tone.Night)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLS),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(span = { GridItemSpan(COLS) }) {
                Column(Modifier.padding(start = 4.dp, top = 28.dp, bottom = 6.dp)) {
                    Text("Declutter", style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when {
                            !loaded -> "Reading your gallery"
                            items.isEmpty() -> "No photos or videos on this phone yet"
                            else -> "${formatSize(items.sumOf { it.size })} in ${plural(items.size, "item", "items")}"
                        },
                        style = MaterialTheme.typography.bodyLarge, color = Tone.Fog,
                    )
                }
            }
            item(span = { GridItemSpan(COLS) }) { updateNote() }
            item(span = { GridItemSpan(COLS / 2) }) {
                Tile("Pictures", plural(pics.size, "photo", "photos"), pics, kept, 0.78f, 22.dp, big = true) { onOpen(Scope.Pictures) }
            }
            item(span = { GridItemSpan(COLS / 2) }) {
                Tile("Videos", plural(vids.size, "video", "videos"), vids, kept, 0.78f, 22.dp, big = true) { onOpen(Scope.Videos) }
            }
            item(span = { GridItemSpan(COLS) }) {
                Row(Modifier.padding(top = 22.dp, bottom = 2.dp)) { Toggle(byMonth, onByMonth) }
            }
            if (!byMonth) {
                items(albums, key = { "a" + (it.scope as Scope.Album).bucketId }, span = { GridItemSpan(COLS / 2) }) { g ->
                    Tile(g.scope.title, plural(g.items.size, "item", "items"), g.items, kept, 1f, 18.dp, big = false) { onOpen(g.scope) }
                }
            } else years.forEach { (year, months) ->
                item(key = "y$year", span = { GridItemSpan(COLS) }) {
                    Text(
                        year.toString(), style = MaterialTheme.typography.titleLarge, color = Tone.Fog,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }
                items(months, key = { "m" + it.scope.title }, span = { GridItemSpan(COLS / 3) }) { g ->
                    val m = g.scope as Scope.Month
                    Tile(shortMonth(m.month), count(g.items.size), g.items, kept, 1f, 14.dp, big = false) { onOpen(g.scope) }
                }
            }
        }
        val label = "Clean everything"
        CleanPill(label, enabled = items.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter), onClick = onClean)
    }
}

/** Two-way switch between albums and months, styled as a single pill. */
@Composable
private fun Toggle(byMonth: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Tone.Slate).padding(3.dp)) {
        listOf(false to "Albums", true to "Months").forEach { (value, label) ->
            val selected = value == byMonth
            val bg by animateColorAsState(if (selected) Tone.Lilac else Color.Transparent, label = "toggle")
            Text(
                label, style = MaterialTheme.typography.labelLarge,
                color = if (selected) Tone.LilacInk else Tone.Fog,
                modifier = Modifier.clip(CircleShape).background(bg).clickable { onChange(value) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Cover image with its name and a bar showing how much of it has been reviewed. */
@Composable
private fun Tile(
    title: String, caption: String, items: List<MediaItem>, kept: KeptStore,
    ratio: Float, radius: Dp, big: Boolean, onClick: () -> Unit,
) {
    val done = if (items.isEmpty()) 0f else kept.countIn(items).toFloat() / items.size
    Column(Modifier.clip(RoundedCornerShape(radius)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(radius)).background(Tone.Slate)) {
            items.firstOrNull()?.let { AsyncImage(it.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (big) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xD9000000))))
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(caption, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDADAE0))
                    Spacer(Modifier.height(10.dp))
                    Bar(done, Modifier.fillMaxWidth(), track = Color(0x55FFFFFF))
                }
            }
        }
        if (!big) {
            Text(
                title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 2.dp, top = 8.dp),
            )
            Text(caption, style = MaterialTheme.typography.labelMedium, color = Tone.Fog, modifier = Modifier.padding(start = 2.dp))
            Bar(done, Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 2.dp))
        }
    }
}

/** Thin progress bar; green once everything has been reviewed. */
@Composable
fun Bar(progress: Float, modifier: Modifier, track: Color = Tone.Raise, height: Dp = 4.dp) {
    Box(modifier.height(height).clip(CircleShape).background(track)) {
        if (progress > 0f) Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(CircleShape)
                .background(if (progress >= 1f) Tone.Pick else Tone.Lilac)
        )
    }
}

/** Round check marking something already kept. */
@Composable
fun KeptBadge(modifier: Modifier, size: Dp = 22.dp) {
    Box(modifier.size(size).background(Tone.Pick, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Check, "Kept", tint = Tone.Night, modifier = Modifier.size(size * 0.66f))
    }
}

@Composable
fun CleanPill(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Tone.Night))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 14.dp)
    ) {
        Button(
            onClick = onClick, enabled = enabled, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Tone.Lilac, contentColor = Tone.LilacInk,
                disabledContainerColor = Tone.Raise, disabledContentColor = Tone.Fog,
            ),
            modifier = Modifier.fillMaxWidth().height(58.dp),
        ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
fun GridScreen(scope: Scope, items: List<MediaItem>, kept: KeptStore, onBack: () -> Unit, onItem: (MediaItem) -> Unit, onClean: () -> Unit) {
    val keptCount = kept.countIn(items)
    Box(Modifier.fillMaxSize().background(Tone.Night)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 10.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Tone.Mist)
                    }
                    Text(scope.title, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${plural(items.size, "item", "items")}, ${formatSize(items.sumOf { it.size })}",
                        style = MaterialTheme.typography.bodyLarge, color = Tone.Fog, modifier = Modifier.padding(start = 4.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Bar(if (items.isEmpty()) 0f else keptCount.toFloat() / items.size, Modifier.weight(1f), height = 6.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("${count(keptCount)} of ${count(items.size)} reviewed", style = MaterialTheme.typography.labelMedium, color = Tone.Fog)
                    }
                }
            }
            items(items, key = { it.id }) { m ->
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Tone.Slate).clickable { onItem(m) }) {
                    AsyncImage(m.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (m.isVideo) Text(
                        formatDuration(m.durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                            .background(Color(0x99000000), CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                    if (kept.contains(m.id)) KeptBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
            }
        }
        CleanPill("Clean ${scope.title}", enabled = items.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter), onClick = onClean)
    }
}

sealed class UpdateState {
    abstract val update: Update
    data class Available(override val update: Update) : UpdateState()
    data class Downloading(override val update: Update, val progress: Float) : UpdateState()
    data class NeedsPermission(override val update: Update, val apk: java.io.File) : UpdateState()
    data class Failed(override val update: Update, val message: String) : UpdateState()
}

@Composable
fun UpdateNote(state: UpdateState, onUpdate: () -> Unit, onLater: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tone.Slate).padding(18.dp)) {
        Text("Version ${state.update.version} is ready", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            when (state) {
                is UpdateState.Available -> "Your kept photos stay as they are."
                is UpdateState.Downloading -> "Downloading, ${(state.progress * 100).toInt()}%"
                is UpdateState.NeedsPermission -> "Allow Declutter to install updates, then come back to finish."
                is UpdateState.Failed -> "${state.message}. Check your connection and try again."
            },
            style = MaterialTheme.typography.bodyMedium, color = Tone.Fog,
        )
        Spacer(Modifier.height(12.dp))
        if (state is UpdateState.Downloading) Bar(state.progress, Modifier.fillMaxWidth(), height = 6.dp)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onUpdate, shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Tone.Lilac, contentColor = Tone.LilacInk),
            ) {
                Text(
                    when (state) {
                        is UpdateState.NeedsPermission -> "Allow installing"
                        is UpdateState.Failed -> "Try again"
                        else -> "Update"
                    }
                )
            }
            TextButton(onClick = onLater) { Text("Later", color = Tone.Fog) }
        }
    }
}

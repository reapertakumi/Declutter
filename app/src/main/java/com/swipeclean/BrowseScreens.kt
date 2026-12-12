package com.swipeclean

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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.NumberFormat

private data class Album(val scope: Scope.Album, val items: List<MediaItem>)

fun count(n: Int): String = NumberFormat.getIntegerInstance().format(n)
private fun plural(n: Int, one: String, many: String) = "${count(n)} ${if (n == 1) one else many}"

val LocalKept = androidx.compose.runtime.staticCompositionLocalOf<KeptStore> { error("KeptStore not provided") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    items: List<MediaItem>, loaded: Boolean, kept: KeptStore,
    updateNote: @Composable () -> Unit = {},
    onOpen: (Scope) -> Unit, onClean: () -> Unit,
) {
    val pics = remember(items) { items.filter { !it.isVideo } }
    val vids = remember(items) { items.filter { it.isVideo } }
    val albums = remember(items) {
        items.groupBy { it.bucketId }.values.sortedByDescending { it.size }
            .map { Album(Scope.Album(it.first().bucketId, it.first().bucketName), it) }
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Declutter") },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = { CleanFab("Clean everything", enabled = items.isNotEmpty(), onClick = onClean) },
        floatingActionButtonPosition = FabPosition.Center,
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(2) }) { updateNote() }
            item(span = { GridItemSpan(2) }) { StorageCard(items, loaded, kept.countIn(items)) }
            item { Collection("Pictures", plural(pics.size, "photo", "photos"), pics.firstOrNull(), kept.countIn(pics), 24.dp) { onOpen(Scope.Pictures) } }
            item { Collection("Videos", plural(vids.size, "video", "videos"), vids.firstOrNull(), kept.countIn(vids), 24.dp) { onOpen(Scope.Videos) } }
            if (albums.isNotEmpty()) item(span = { GridItemSpan(2) }) {
                Text("Albums", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
            }
            items(albums, key = { it.scope.bucketId }) { a ->
                Collection(a.scope.name, plural(a.items.size, "item", "items"), a.items.first(), kept.countIn(a.items), 16.dp) { onOpen(a.scope) }
            }
        }
    }
}

@Composable
private fun StorageCard(items: List<MediaItem>, loaded: Boolean, keptCount: Int) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            if (!loaded) {
                Text("Looking through your gallery", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            Text(formatSize(items.sumOf { it.size }), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Medium)
            Text(
                if (items.isEmpty()) "No photos or videos on this phone yet"
                else "used by ${plural(items.size, "photo or video", "photos and videos")}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (items.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { keptCount.toFloat() / items.size },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = LocalKeepColors.current.keep,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (keptCount == 0) "Nothing reviewed yet. Tap Clean everything to start."
                    else "${count(keptCount)} kept so far",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A Google Photos style collection: rounded cover, title and count underneath. */
@Composable
private fun Collection(title: String, caption: String, cover: MediaItem?, keptCount: Int, radius: Dp, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(radius)).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(radius))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (cover != null) AsyncImage(cover.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (keptCount > 0) KeptChip(count(keptCount), Modifier.align(Alignment.BottomStart).padding(8.dp))
        }
        Text(
            title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
        Text(
            caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun KeptChip(label: String, modifier: Modifier) {
    val k = LocalKeepColors.current
    Row(
        modifier.background(k.keepContainer, CircleShape).padding(start = 6.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Check, null, tint = k.onKeepContainer, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("$label kept", style = MaterialTheme.typography.labelSmall, color = k.onKeepContainer)
    }
}

/** Round check badge marking a photo you've already kept. */
@Composable
fun KeptBadge(modifier: Modifier, size: Dp = 22.dp) {
    Box(
        modifier.size(size).background(LocalKeepColors.current.keep, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.Check, "Kept", tint = Color.White, modifier = Modifier.size(size * 0.65f)) }
}

@Composable
fun CleanFab(label: String, enabled: Boolean, onClick: () -> Unit) {
    if (!enabled) return
    ExtendedFloatingActionButton(
        onClick = onClick,
        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = { Icon(Icons.Default.PlayArrow, null) },
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.widthIn(max = 320.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GridScreen(scope: Scope, items: List<MediaItem>, kept: KeptStore, onBack: () -> Unit, onItem: (MediaItem) -> Unit, onClean: () -> Unit) {
    val keptCount = kept.countIn(items)
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Column {
                        Text(scope.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append("${plural(items.size, "item", "items")}, ${formatSize(items.sumOf { it.size })}")
                                if (keptCount > 0) append(", ${count(keptCount)} kept")
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            CleanFab(if (scope == Scope.All) "Clean everything" else "Clean ${scope.title}", items.isNotEmpty(), onClean)
        },
        floatingActionButtonPosition = FabPosition.Center,
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(items, key = { it.id }) { m ->
                Box(Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { onItem(m) }) {
                    AsyncImage(m.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (m.isVideo) Row(Modifier.align(Alignment.TopEnd).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatDuration(m.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    if (kept.contains(m.id)) KeptBadge(Modifier.align(Alignment.BottomStart).padding(6.dp))
                }
            }
        }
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
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Refresh, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Version ${state.update.version} is available", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (state) {
                    is UpdateState.Available -> "Update to get the latest improvements. Your kept photos stay as they are."
                    is UpdateState.Downloading -> "Downloading update, ${(state.progress * 100).toInt()}%"
                    is UpdateState.NeedsPermission -> "Allow Declutter to install updates, then come back to finish."
                    is UpdateState.Failed -> "${state.message}. Check your connection and try again."
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.height(12.dp))
            if (state is UpdateState.Downloading) {
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onLater) { Text("Later") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onUpdate) {
                    Text(
                        when (state) {
                            is UpdateState.NeedsPermission -> "Allow installing"
                            is UpdateState.Failed -> "Try again"
                            else -> "Update"
                        }
                    )
                }
            }
        }
    }
}

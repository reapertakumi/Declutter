package com.swipeclean

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.min

private data class Decision(val item: MediaItem, val delete: Boolean, val skip: Boolean = false)

private val TopSpace = 104.dp
private val BottomSpace = 150.dp
private val ViewerBg = Color(0xFF000000)
private val OnViewer = Color(0xFFE3E3E3)
private val OnViewerDim = Color(0xFF9AA0A6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanScreen(
    title: String,
    queue: List<MediaItem>,
    totalInScope: Int,
    kept: KeptStore,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    onDelete: (List<MediaItem>) -> Unit,
) {
    var index by remember { mutableIntStateOf(0) }
    val decisions = remember { mutableStateListOf<Decision>() }
    var showInfo by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }
    val toDelete = decisions.filter { it.delete }.map { it.item }
    val keepColors = LocalKeepColors.current
    val cs = MaterialTheme.colorScheme

    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize(1, 1)) }

    // Light status bar icons on the black viewer; restore the theme's on exit.
    val view = androidx.compose.ui.platform.LocalView.current
    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    DisposableEffect(Unit) {
        val window = (view.context as android.app.Activity).window
        val ctl = androidx.core.view.WindowCompat.getInsetsController(window, view)
        ctl.isAppearanceLightStatusBars = false
        ctl.isAppearanceLightNavigationBars = false
        onDispose {
            ctl.isAppearanceLightStatusBars = !darkTheme
            ctl.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    fun close() { if (toDelete.isEmpty()) onExit() else showSummary = true }

    BackHandler { if (showSummary) showSummary = false else close() }

    if (queue.isEmpty()) {
        AllDone(title, totalInScope, onRestart, onExit)
        return
    }

    val current = queue.getOrNull(index)
    LaunchedEffect(current) { if (current == null) close() }

    fun decide(delete: Boolean) {
        val item = current ?: return
        decisions += Decision(item, delete)
        if (!delete) kept.add(item.id)
        index++
    }

    fun skip() {
        val item = current ?: return
        decisions += Decision(item, delete = false, skip = true)
        index++
    }

    fun undo() {
        val last = decisions.removeLastOrNull() ?: return
        if (!last.delete && !last.skip) kept.remove(last.item.id)
        index--
        showSummary = false
        scope.launch { dx.snapTo(0f); dy.snapTo(0f) }
    }

    fun flyOut(delete: Boolean) = scope.launch {
        val w = size.width.toFloat()
        dx.animateTo(if (delete) -w * 1.3f else w * 1.3f, tween(200))
        decide(delete)
        dx.snapTo(0f); dy.snapTo(0f)
    }

    fun flyDown() = scope.launch {
        dy.animateTo(size.height.toFloat(), tween(200))
        skip()
        dx.snapTo(0f); dy.snapTo(0f)
    }

    Box(Modifier.fillMaxSize().background(ViewerBg).onSizeChanged { size = it }) {
        val w = size.width.toFloat()
        val p = (dx.value / (w * 0.25f)).coerceIn(-1f, 1f)

        // Edge glow showing which way the swipe is heading.
        if (abs(p) > 0.02f) Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    if (p < 0) listOf(cs.error.copy(alpha = 0.35f * -p), Color.Transparent, Color.Transparent)
                    else listOf(Color.Transparent, Color.Transparent, keepColors.keep.copy(alpha = 0.35f * p))
                )
            )
        )

        // Next item, waiting underneath.
        queue.getOrNull(index + 1)?.let { next ->
            val lift = (abs(dx.value) / (w * 0.4f)).coerceIn(0f, 1f)
            MediaCard(
                next, playVideo = false,
                modifier = Modifier.padding(top = TopSpace, bottom = BottomSpace, start = 12.dp, end = 12.dp)
                    .graphicsLayer { val s = 0.92f + 0.08f * lift; scaleX = s; scaleY = s; alpha = 0.4f + 0.6f * lift },
            )
        }

        if (current != null) key(current.id) {
            Box(
                Modifier.padding(top = TopSpace, bottom = BottomSpace, start = 12.dp, end = 12.dp)
                    .graphicsLayer {
                        translationX = dx.value
                        translationY = dy.value
                        rotationZ = dx.value / w * 10f
                    }
            ) {
                MediaCard(current, playVideo = true, modifier = Modifier)
                if (kept.contains(current.id) && decisions.none { it.item.id == current.id }) {
                    Row(
                        Modifier.align(Alignment.TopStart).padding(12.dp)
                            .background(keepColors.keepContainer, CircleShape)
                            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Check, null, tint = keepColors.onKeepContainer, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kept before", style = MaterialTheme.typography.labelLarge, color = keepColors.onKeepContainer)
                    }
                }
                // Decision badge that grows with the drag.
                if (abs(p) > 0.05f) {
                    val del = p < 0
                    Box(
                        Modifier.align(Alignment.Center).size(96.dp)
                            .graphicsLayer { val s = 0.6f + 0.4f * abs(p); scaleX = s; scaleY = s; alpha = abs(p) }
                            .background(if (del) cs.errorContainer else keepColors.keepContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (del) Icons.Default.Delete else Icons.Default.Check,
                            if (del) "Delete" else "Keep",
                            tint = if (del) cs.onErrorContainer else keepColors.onKeepContainer,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
            }
        }

        // Gesture layer above the media so the video view can't swallow touches.
        Box(
            Modifier.fillMaxSize().padding(top = TopSpace, bottom = BottomSpace).pointerInput(current?.id) {
                if (current == null) return@pointerInput
                detectDragGestures(
                    onDrag = { change, drag ->
                        change.consume()
                        scope.launch { dx.snapTo(dx.value + drag.x); dy.snapTo(dy.value + drag.y) }
                    },
                    onDragEnd = {
                        val h = size.height.toFloat()
                        val x = dx.value; val y = dy.value
                        scope.launch {
                            when {
                                abs(x) > abs(y) && abs(x) > size.width * 0.25f -> flyOut(delete = x < 0)
                                abs(y) > abs(x) && y < -h * 0.1f -> {
                                    showInfo = true
                                    launch { dx.animateTo(0f) }; dy.animateTo(0f)
                                }
                                abs(y) > abs(x) && y > h * 0.14f -> flyDown()
                                else -> { launch { dx.animateTo(0f) }; dy.animateTo(0f) }
                            }
                        }
                    },
                )
            }
        )

        // Top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close", tint = OnViewer) }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    "${count(min(index + 1, queue.size))} of ${count(queue.size)}",
                    style = MaterialTheme.typography.titleMedium, color = OnViewer,
                )
                Text(
                    if (toDelete.isEmpty()) title else "$title, ${count(toDelete.size)} to delete",
                    style = MaterialTheme.typography.bodySmall, color = OnViewerDim, maxLines = 1,
                )
            }
            IconButton(onClick = ::undo, enabled = decisions.isNotEmpty()) {
                Icon(Icons.Default.Refresh, "Undo", tint = if (decisions.isNotEmpty()) OnViewer else OnViewerDim.copy(alpha = 0.4f))
            }
        }
        LinearProgressIndicator(
            progress = { if (queue.isEmpty()) 0f else index.toFloat() / queue.size },
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 64.dp, start = 16.dp, end = 16.dp).height(3.dp),
            color = cs.primary, trackColor = Color(0xFF3C4043),
        )

        // Actions
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionButton(Icons.Default.Delete, "Delete", 64.dp, cs.errorContainer, cs.onErrorContainer) { flyOut(true) }
                ActionButton(Icons.Default.KeyboardArrowDown, "Skip", 48.dp, Color(0xFF303134), OnViewer) { flyDown() }
                ActionButton(Icons.Default.Info, "Details", 48.dp, Color(0xFF303134), OnViewer) { showInfo = true }
                ActionButton(Icons.Default.Check, "Keep", 64.dp, keepColors.keepContainer, keepColors.onKeepContainer) { flyOut(false) }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Swipe left to delete, right to keep, up for details, down to skip",
                style = MaterialTheme.typography.labelSmall, color = OnViewerDim,
            )
        }
    }

    if (showInfo && current != null) {
        ModalBottomSheet(onDismissRequest = { showInfo = false }) { Details(current) }
    }

    if (showSummary) {
        val n = toDelete.size
        val things = if (n == 1) "item" else "items"
        AlertDialog(
            onDismissRequest = { showSummary = false },
            icon = { Icon(Icons.Default.Delete, null) },
            title = { Text("Delete ${count(n)} $things?") },
            text = { Text("This frees ${formatSize(toDelete.sumOf { it.size })}. Android will ask you to confirm once more.") },
            confirmButton = {
                Button(
                    onClick = { showSummary = false; onDelete(toDelete) },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                ) { Text("Delete") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onExit) { Text("Don't delete") }
                    if (current != null) TextButton(onClick = { showSummary = false }) { Text("Keep going") }
                    else TextButton(onClick = ::undo) { Text("Undo") }
                }
            },
        )
    }
}

@Composable
private fun MediaCard(item: MediaItem, playVideo: Boolean, modifier: Modifier) {
    Box(modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(Color(0xFF1E1F20))) {
        if (item.isVideo && playVideo) VideoPlayer(item)
        else AsyncImage(item.uri, item.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp, container: Color, content: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick, modifier = Modifier.size(size),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = content),
        ) { Icon(icon, label, modifier = Modifier.size(size * 0.45f)) }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = OnViewerDim)
    }
}

@Composable
private fun AllDone(title: String, total: Int, onRestart: () -> Unit, onExit: () -> Unit) {
    val k = LocalKeepColors.current
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(96.dp).background(k.keepContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, null, tint = k.onKeepContainer, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("All caught up", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "You've kept all ${count(total)} items in $title. Start again to go through them once more.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        if (total > 0) Button(onClick = onRestart) { Text("Start again") }
        TextButton(onClick = onExit) { Text("Back") }
    }
}

@Composable
private fun VideoPlayer(item: MediaItem) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            VideoView(ctx).apply {
                setOnPreparedListener { mp -> mp.isLooping = true; start() }
                setVideoURI(item.uri)
            }
        },
        onRelease = { it.stopPlayback() },
    )
}

@Composable
private fun Details(m: MediaItem) {
    val rows = buildList {
        add("Size" to formatSize(m.size))
        if (m.width > 0) add("Dimensions" to "${m.width} × ${m.height}")
        if (m.isVideo && m.durationMs > 0) add("Length" to formatDuration(m.durationMs))
        add("Added" to DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(m.date * 1000)))
        add("Album" to m.bucketName)
        if (m.path.isNotEmpty()) add("Folder" to m.path)
        add("Format" to m.mime.ifEmpty { if (m.isVideo) "Video" else "Image" })
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Text(m.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        rows.forEach { (k, v) ->
            ListItem(
                headlineContent = { Text(v) },
                overlineContent = { Text(k) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

package com.swipeclean

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.min

private data class Decision(val item: MediaItem, val delete: Boolean, val skip: Boolean = false)

private val TopSpace = 132.dp
private val BottomSpace = 132.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanScreen(
    title: String,
    queue: List<MediaItem>,
    scopeItems: List<MediaItem>,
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

    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize(1, 1)) }

    fun close() { if (toDelete.isEmpty()) onExit() else showSummary = true }

    BackHandler { if (showSummary) showSummary = false else close() }

    if (queue.isEmpty()) {
        AllDone(title, scopeItems.size, onRestart, onExit)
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
        // Draw the full mark first, then send the photo off.
        dx.animateTo(if (delete) -w * 0.3f else w * 0.3f, tween(140))
        dx.animateTo(if (delete) -w * 1.4f else w * 1.4f, tween(200))
        decide(delete)
        dx.snapTo(0f); dy.snapTo(0f)
    }

    fun flyDown() = scope.launch {
        dy.animateTo(size.height.toFloat(), tween(220))
        skip()
        dx.snapTo(0f); dy.snapTo(0f)
    }

    // Reviewed = kept in this group, plus what's marked for deletion this session.
    val reviewed = min(kept.countIn(scopeItems) + toDelete.size, scopeItems.size)
    val progress = if (scopeItems.isEmpty()) 0f else reviewed.toFloat() / scopeItems.size

    Box(Modifier.fillMaxSize().background(Tone.Night).onSizeChanged { size = it }) {
        val w = size.width.toFloat()

        // The next photo, waiting underneath.
        queue.getOrNull(index + 1)?.let { next ->
            val lift = (abs(dx.value) / (w * 0.4f)).coerceIn(0f, 1f)
            Card(
                next, playVideo = false,
                modifier = Modifier.padding(top = TopSpace, bottom = BottomSpace, start = 16.dp, end = 16.dp)
                    .graphicsLayer { val s = 0.93f + 0.07f * lift; scaleX = s; scaleY = s; alpha = 0.5f + 0.5f * lift },
            )
        }

        if (current != null) key(current.id) {
            val mark = (dx.value / (w * 0.25f)).coerceIn(-1f, 1f)
            Box(
                Modifier.padding(top = TopSpace, bottom = BottomSpace, start = 16.dp, end = 16.dp)
                    .graphicsLayer {
                        translationX = dx.value
                        translationY = dy.value
                        rotationZ = dx.value / w * 12f
                    }
            ) {
                Card(current, playVideo = true, modifier = Modifier)
                // Facts about the photo, bottom left.
                Row(Modifier.align(Alignment.BottomStart).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(current.date * 1000)))
                    Chip(formatSize(current.size))
                    if (current.isVideo && current.durationMs > 0) Chip(formatDuration(current.durationMs))
                }
                if (kept.contains(current.id) && decisions.none { it.item.id == current.id }) Row(
                    Modifier.align(Alignment.TopStart).padding(14.dp)
                        .background(Color(0xB3000000), CircleShape).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KeptBadge(Modifier, 20.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Kept before", style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
                GreasePencil(mark, Modifier.matchParentSize())
            }
        }

        // Gesture layer above the photo so the video view can't swallow touches.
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
                                abs(x) > abs(y) && abs(x) > size.width * 0.25f -> {
                                    val del = x < 0
                                    dx.animateTo(if (del) -size.width * 1.4f else size.width * 1.4f, tween(200))
                                    decide(del)
                                    dx.snapTo(0f); dy.snapTo(0f)
                                }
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

        // Header: where you are and how far along.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close", tint = Tone.Mist) }
                Text(
                    title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (toDelete.isNotEmpty()) Text(
                    "${count(toDelete.size)} to delete", style = MaterialTheme.typography.labelMedium, color = Tone.Grease,
                    modifier = Modifier.clip(CircleShape).clickable { showSummary = true }
                        .background(Tone.Grease.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Column(Modifier.padding(start = 12.dp, top = 10.dp)) {
                Bar(progress, Modifier.fillMaxWidth(), height = 6.dp)
                Spacer(Modifier.height(8.dp))
                Row {
                    Text(
                        "${count(reviewed)} of ${count(scopeItems.size)} reviewed",
                        style = MaterialTheme.typography.labelMedium, color = Tone.Fog, modifier = Modifier.weight(1f),
                    )
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = Tone.Fog)
                }
            }
        }

        // Actions
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundAction(Icons.Default.Close, "Delete", 66.dp, Tone.Grease) { flyOut(true) }
                RoundAction(Icons.Default.Refresh, "Undo", 48.dp, Tone.Fog, enabled = decisions.isNotEmpty()) { undo() }
                RoundAction(Icons.Default.Check, "Keep", 66.dp, Tone.Pick) { flyOut(false) }
            }
            Spacer(Modifier.height(10.dp))
            Text("Swipe up for details, down to skip", style = MaterialTheme.typography.labelMedium, color = Tone.Fog)
        }
    }

    if (showInfo && current != null) {
        ModalBottomSheet(onDismissRequest = { showInfo = false }, containerColor = Tone.Slate) { Details(current) }
    }

    if (showSummary) {
        val n = toDelete.size
        val things = if (n == 1) "item" else "items"
        AlertDialog(
            onDismissRequest = { showSummary = false },
            containerColor = Tone.Slate,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Delete ${count(n)} $things?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "This frees ${formatSize(toDelete.sumOf { it.size })}. Android will ask you to confirm once more.",
                    style = MaterialTheme.typography.bodyLarge, color = Tone.Fog,
                )
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { showSummary = false; onDelete(toDelete) }, shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Tone.Grease, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) { Text("Delete ${count(n)} $things", style = MaterialTheme.typography.labelLarge) }
                    if (current != null) TextButton(onClick = { showSummary = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Keep going", color = Tone.Mist)
                    } else TextButton(onClick = ::undo, modifier = Modifier.fillMaxWidth()) {
                        Text("Undo last swipe", color = Tone.Mist)
                    }
                    TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
                        Text("Leave without deleting", color = Tone.Fog)
                    }
                }
            },
        )
    }
}

@Composable
private fun Card(item: MediaItem, playVideo: Boolean, modifier: Modifier) {
    Box(modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(Tone.Slate)) {
        if (item.isVideo && playVideo) VideoPlayer(item)
        else AsyncImage(item.uri, item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = Color.White,
        modifier = Modifier.background(Color(0xB3000000), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/**
 * Grease-pencil marks drawn as the photo is dragged: a red X for delete (left),
 * a green ring for keep (right). [p] runs from -1 (full X) to 1 (full ring).
 */
@Composable
private fun GreasePencil(p: Float, modifier: Modifier) {
    if (abs(p) < 0.04f) return
    val color = if (p < 0) Tone.Grease else Tone.Pick
    val amount = abs(p)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val r = min(size.width, size.height) * 0.26f
            val c = Offset(size.width / 2, size.height / 2 - r * 0.15f)
            if (p < 0) {
                val a = (amount * 2).coerceAtMost(1f)
                val b = (amount * 2 - 1).coerceIn(0f, 1f)
                val s1 = c + Offset(-r, -r); val e1 = c + Offset(r, r)
                drawLine(color, s1, s1 + (e1 - s1) * a, stroke, StrokeCap.Round)
                if (b > 0) {
                    val s2 = c + Offset(r, -r * 0.92f); val e2 = c + Offset(-r * 0.95f, r)
                    drawLine(color, s2, s2 + (e2 - s2) * b, stroke, StrokeCap.Round)
                }
            } else {
                drawArc(
                    color, startAngle = -110f, sweepAngle = 380f * amount, useCenter = false,
                    topLeft = c - Offset(r * 1.08f, r), size = Size(r * 2.16f, r * 2), style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            if (p < 0) "Delete" else "Keep",
            fontFamily = Marker, fontSize = 38.sp, color = color,
            modifier = Modifier.align(Alignment.Center).offset(y = 130.dp)
                .graphicsLayer { alpha = amount; rotationZ = if (p < 0) 4f else -4f },
        )
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, size: Dp, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Tone.Slate)
            .border(BorderStroke(2.dp, color.copy(alpha = if (enabled) 0.55f else 0.15f)), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = color.copy(alpha = if (enabled) 1f else 0.3f), modifier = Modifier.size(size * 0.44f)) }
}

@Composable
private fun AllDone(title: String, total: Int, onRestart: () -> Unit, onExit: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Tone.Night).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KeptBadge(Modifier, 72.dp)
        Spacer(Modifier.height(24.dp))
        Text("$title is done", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "You've reviewed all ${count(total)} items here. Start again to go through them once more.",
            style = MaterialTheme.typography.bodyLarge, color = Tone.Fog, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        if (total > 0) Button(
            onClick = onRestart, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Tone.Lilac, contentColor = Tone.LilacInk),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Start again", style = MaterialTheme.typography.labelLarge) }
        TextButton(onClick = onExit) { Text("Back", color = Tone.Fog) }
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
        add("Taken" to DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(m.date * 1000)))
        add("Album" to m.bucketName)
        if (m.path.isNotEmpty()) add("Folder" to m.path)
        add("Format" to m.mime.ifEmpty { if (m.isVideo) "Video" else "Image" })
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 36.dp)) {
        Text(m.name, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(14.dp))
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, color = Tone.Fog, modifier = Modifier.width(104.dp))
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

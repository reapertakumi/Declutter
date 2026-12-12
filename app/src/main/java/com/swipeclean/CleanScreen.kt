package com.swipeclean

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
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

private val TopSpace = 112.dp
private val BottomSpace = 116.dp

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

    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize(1, 1)) }

    fun close() { if (toDelete.isEmpty()) onExit() else showSummary = true }

    BackHandler { if (showSummary) showSummary = false else close() }

    if (queue.isEmpty()) {
        Column(
            Modifier.fillMaxSize().background(Ink.Lighttable).systemBarsPadding().padding(28.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text("You've been through all of $title", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Every one of the ${count(totalInScope)} items here was kept. Start again to look at them once more, newest first.",
                style = MaterialTheme.typography.bodyLarge, color = Ink.Graphite,
            )
            Spacer(Modifier.height(28.dp))
            if (totalInScope > 0) Button(
                onClick = onRestart, shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Start again") }
            TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("Back", color = Ink.Graphite) }
        }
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
        dx.animateTo(if (delete) -w * 1.4f else w * 1.4f, tween(220))
        decide(delete)
        dx.snapTo(0f); dy.snapTo(0f)
    }

    Box(Modifier.fillMaxSize().background(Ink.Lighttable).onSizeChanged { size = it }) {
        // The next print, waiting underneath.
        queue.getOrNull(index + 1)?.let { next ->
            val lift = (abs(dx.value) / (size.width * 0.4f)).coerceIn(0f, 1f)
            Print(
                next, playVideo = false,
                modifier = Modifier.padding(top = TopSpace, bottom = BottomSpace, start = 20.dp, end = 20.dp)
                    .graphicsLayer { val s = 0.94f + 0.06f * lift; scaleX = s; scaleY = s; rotationZ = -1.5f * (1 - lift) },
            )
        }

        if (current != null) key(current.id) {
            val w = size.width.toFloat()
            val mark = (dx.value / (w * 0.25f)).coerceIn(-1f, 1f)
            Box(
                Modifier.padding(top = TopSpace, bottom = BottomSpace, start = 20.dp, end = 20.dp)
                    .graphicsLayer {
                        translationX = dx.value
                        translationY = dy.value
                        rotationZ = dx.value / w * 12f
                    }
            ) {
                Print(current, playVideo = true, modifier = Modifier)
                // Opened from a grid onto something already kept: say so in the corner.
                if (kept.contains(current.id) && decisions.none { it.item.id == current.id }) Row(
                    Modifier.align(Alignment.TopEnd).padding(16.dp)
                        .background(Ink.Print, RoundedCornerShape(4.dp)).padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KeptRing(Modifier, 20.dp)
                    Text("Kept before", fontFamily = Marker, fontSize = 16.sp, color = Ink.Pick, modifier = Modifier.padding(start = 4.dp))
                }
                GreasePencil(mark, Modifier.matchParentSize())
            }
        }

        // Gesture layer above the print so the video view can't swallow touches.
        Box(
            Modifier.fillMaxSize().padding(top = TopSpace, bottom = BottomSpace).pointerInput(current?.id) {
                if (current == null) return@pointerInput
                detectDragGestures(
                    onDrag = { change, drag ->
                        change.consume()
                        scope.launch { dx.snapTo(dx.value + drag.x); dy.snapTo(dy.value + drag.y) }
                    },
                    onDragEnd = {
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val x = dx.value; val y = dy.value
                        scope.launch {
                            when {
                                abs(x) > abs(y) && abs(x) > w * 0.25f -> flyOut(delete = x < 0)
                                abs(y) > abs(x) && y < -h * 0.1f -> {
                                    showInfo = true
                                    launch { dx.animateTo(0f) }; dy.animateTo(0f)
                                }
                                abs(y) > abs(x) && y > h * 0.14f -> {
                                    // Skip: no decision, it comes back next time.
                                    dy.animateTo(h, tween(200))
                                    skip()
                                    dx.snapTo(0f); dy.snapTo(0f)
                                }
                                else -> { launch { dx.animateTo(0f) }; dy.animateTo(0f) }
                            }
                        }
                    },
                )
            }
        )

        // Header
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = ::close) { Text("Close", color = Ink.Graphite) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = ::undo, enabled = decisions.isNotEmpty()) {
                    Text("Undo", color = if (decisions.isNotEmpty()) Ink.Ink else Ink.Rule)
                }
            }
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    "${count(min(index + 1, queue.size))} of ${count(queue.size)}",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                )
                if (toDelete.isNotEmpty()) Text(
                    "${count(toDelete.size)} to delete", style = MaterialTheme.typography.bodyMedium, color = Ink.Grease,
                )
            }
        }

        // Footer: tap alternatives to swiping
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MarkButton("Delete", Ink.Grease, Modifier.weight(1f)) { flyOut(true) }
                MarkButton("Keep", Ink.Pick, Modifier.weight(1f)) { flyOut(false) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Swipe up for details, down to skip",
                style = MaterialTheme.typography.labelMedium, color = Ink.Graphite,
            )
        }
    }

    if (showInfo && current != null) {
        ModalBottomSheet(onDismissRequest = { showInfo = false }, containerColor = Ink.Print) { Details(current) }
    }

    if (showSummary) {
        val n = toDelete.size
        val things = if (n == 1) "item" else "items"
        AlertDialog(
            onDismissRequest = { showSummary = false },
            containerColor = Ink.Print,
            shape = RoundedCornerShape(8.dp),
            title = { Text("Delete ${count(n)} $things?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "This frees ${formatSize(toDelete.sumOf { it.size })}. Android will ask you to confirm once more.",
                    style = MaterialTheme.typography.bodyLarge, color = Ink.Graphite,
                )
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { showSummary = false; onDelete(toDelete) },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Ink.Grease, contentColor = Ink.Print),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Delete ${count(n)} $things") }
                    if (current != null) TextButton(onClick = { showSummary = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Keep going", color = Ink.Ink)
                    } else TextButton(onClick = ::undo, modifier = Modifier.fillMaxWidth()) {
                        Text("Undo last swipe", color = Ink.Ink)
                    }
                    TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
                        Text("Leave without deleting", color = Ink.Graphite)
                    }
                }
            },
        )
    }
}

/** A photo as a print on the light table: white border, a soft shadow. */
@Composable
private fun Print(item: MediaItem, playVideo: Boolean, modifier: Modifier) {
    Box(
        modifier.fillMaxSize().shadow(6.dp, RoundedCornerShape(2.dp))
            .background(Ink.Print).padding(8.dp).background(Color(0xFF0F141C)),
    ) {
        if (item.isVideo && playVideo) VideoPlayer(item)
        else AsyncImage(item.uri, item.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/**
 * Grease-pencil marks drawn as the print is dragged: a red X for delete (left),
 * a green ring for keep (right). [p] runs from -1 (full X) to 1 (full ring).
 */
@Composable
private fun GreasePencil(p: Float, modifier: Modifier) {
    if (abs(p) < 0.04f) return
    val color = if (p < 0) Ink.Grease else Ink.Pick
    val amount = abs(p)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val r = min(size.width, size.height) * 0.26f
            val c = Offset(size.width / 2, size.height / 2)
            if (p < 0) {
                // Two strokes, the second following the first.
                val a = (amount * 2).coerceAtMost(1f)
                val b = (amount * 2 - 1).coerceIn(0f, 1f)
                val s1 = c + Offset(-r, -r); val e1 = c + Offset(r, r)
                drawLine(color, s1, s1 + (e1 - s1) * a, stroke, StrokeCap.Round)
                if (b > 0) {
                    val s2 = c + Offset(r, -r * 0.92f); val e2 = c + Offset(-r * 0.95f, r)
                    drawLine(color, s2, s2 + (e2 - s2) * b, stroke, StrokeCap.Round)
                }
            } else {
                // A hand-drawn ring that overshoots its start slightly.
                drawArc(
                    color, startAngle = -110f, sweepAngle = 380f * amount, useCenter = false,
                    topLeft = c - Offset(r * 1.08f, r), size = Size(r * 2.16f, r * 2), style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            if (p < 0) "Delete" else "Keep",
            fontFamily = Marker, fontSize = 34.sp, color = color,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)
                .graphicsLayer { alpha = amount; rotationZ = if (p < 0) 4f else -4f },
        )
    }
}

@Composable
private fun MarkButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(2.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Ink.Print, contentColor = color),
    ) { Text(label, fontWeight = FontWeight.Bold) }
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 36.dp)) {
        Text(m.name, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, color = Ink.Graphite, modifier = Modifier.width(104.dp))
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider(color = Ink.Lighttable)
        }
    }
}

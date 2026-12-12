package com.swipeclean

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

private data class Decision(val item: MediaItem, val delete: Boolean)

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
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }

    fun close() { if (toDelete.isEmpty()) onExit() else showSummary = true }

    BackHandler { if (showSummary) showSummary = false else close() }

    if (queue.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("All caught up ✨", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("You've already reviewed all $totalInScope items in $title.", color = Color.Gray, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            if (totalInScope > 0) Button(onClick = onRestart) { Text("Review again from the start") }
            TextButton(onClick = onExit) { Text("Back") }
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

    fun undo() {
        val last = decisions.removeLastOrNull() ?: return
        kept.remove(last.item.id)
        index--
        showSummary = false
        scope.launch { dx.snapTo(0f); dy.snapTo(0f) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { size = it }) {
        // Next card peeking behind.
        queue.getOrNull(index + 1)?.let { next ->
            val progress = (abs(dx.value) / (size.width * 0.4f)).coerceIn(0f, 1f)
            AsyncImage(
                next.uri, null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(top = 80.dp, bottom = 90.dp)
                    .graphicsLayer { val s = 0.9f + 0.1f * progress; scaleX = s; scaleY = s; alpha = 0.5f + 0.5f * progress },
            )
        }

        if (current != null) key(current.id) {
            Box(
                Modifier.fillMaxSize().padding(top = 80.dp, bottom = 90.dp)
                    .graphicsLayer {
                        translationX = dx.value
                        translationY = dy.value
                        rotationZ = dx.value / size.width * 18f
                    }
                    .clip(RoundedCornerShape(20.dp)).background(Color(0xFF111111))
            ) {
                if (current.isVideo) VideoPlayer(current) else AsyncImage(current.uri, current.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())

                val p = dx.value / (size.width * 0.3f)
                if (p > 0.05f) Stamp("KEEP", KeepGreen, Modifier.align(Alignment.TopStart).graphicsLayer { alpha = p.coerceAtMost(1f); rotationZ = -15f })
                if (p < -0.05f) Stamp("DELETE", DeleteRed, Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = (-p).coerceAtMost(1f); rotationZ = 15f })
            }
        }

        // Transparent gesture layer above everything (so the video view can't swallow touches).
        Box(
            Modifier.fillMaxSize().padding(top = 80.dp, bottom = 90.dp).pointerInput(current?.id) {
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
                                abs(x) > abs(y) && abs(x) > w * 0.25f -> {
                                    val toRight = x > 0
                                    dx.animateTo(if (toRight) w * 1.5f else -w * 1.5f, tween(180))
                                    decide(delete = !toRight)
                                    dx.snapTo(0f); dy.snapTo(0f)
                                }
                                abs(y) > abs(x) && y < -h * 0.12f -> {
                                    showInfo = true
                                    launch { dx.animateTo(0f) }; dy.animateTo(0f)
                                }
                                abs(y) > abs(x) && y > h * 0.15f -> {
                                    dy.animateTo(h, tween(180))
                                    close()
                                    dx.snapTo(0f); dy.snapTo(0f)
                                }
                                else -> { launch { dx.animateTo(0f) }; dy.animateTo(0f) }
                            }
                        }
                    },
                )
            }
        )

        // Top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = ::close) { Text("✕", fontSize = 20.sp, color = Color.White) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontWeight = FontWeight.Bold, color = Color.White)
                Text("${minOf(index + 1, queue.size)} / ${queue.size} · ${toDelete.size} to delete", fontSize = 12.sp, color = Color.Gray)
            }
            TextButton(onClick = ::undo, enabled = decisions.isNotEmpty()) { Text("↶ Undo") }
        }

        // Bottom buttons (tap alternatives to swiping)
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton("🗑", DeleteRed) { decide(true) }
            RoundButton("ⓘ", Color.Gray) { showInfo = true }
            RoundButton("♥", KeepGreen) { decide(false) }
        }
    }

    if (showInfo && current != null) {
        ModalBottomSheet(onDismissRequest = { showInfo = false }) { InfoSheet(current) }
    }

    if (showSummary) {
        val bytes = toDelete.sumOf { it.size }
        AlertDialog(
            onDismissRequest = { showSummary = false },
            title = { Text("Delete ${toDelete.size} item${if (toDelete.size == 1) "" else "s"}?") },
            text = { Text("This frees ${formatSize(bytes)}. Reviewed ${decisions.size} of ${queue.size}. Android will ask you to confirm.") },
            confirmButton = {
                Button(onClick = { showSummary = false; onDelete(toDelete) }, colors = ButtonDefaults.buttonColors(containerColor = DeleteRed)) { Text("Delete") }
            },
            dismissButton = {
                Row {
                    if (current != null) TextButton(onClick = { showSummary = false }) { Text("Keep swiping") }
                    else TextButton(onClick = ::undo) { Text("Undo last") }
                    TextButton(onClick = {
                        decisions.filter { it.delete }.forEach { kept.remove(it.item.id) }
                        onExit()
                    }) { Text("Discard") }
                }
            },
        )
    }
}

@Composable
private fun Stamp(text: String, color: Color, modifier: Modifier) {
    Text(
        text, color = color, fontSize = 34.sp, fontWeight = FontWeight.Black,
        modifier = modifier.padding(24.dp).background(Color(0x66000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun RoundButton(label: String, color: Color, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick, shape = RoundedCornerShape(50), modifier = Modifier.size(64.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF1E1E24), contentColor = color),
    ) { Text(label, fontSize = 24.sp) }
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
private fun InfoSheet(m: MediaItem) {
    val rows = buildList {
        add("Name" to m.name)
        add("Type" to (m.mime.ifEmpty { if (m.isVideo) "video" else "image" }))
        add("Size" to formatSize(m.size))
        if (m.width > 0) add("Resolution" to "${m.width} × ${m.height}")
        if (m.isVideo && m.durationMs > 0) add("Duration" to formatDuration(m.durationMs))
        add("Date" to DateFormat.getDateTimeInstance().format(Date(m.date * 1000)))
        add("Album" to m.bucketName)
        if (m.path.isNotEmpty()) add("Location" to m.path)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
        Text("Details", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(k, color = Color.Gray, modifier = Modifier.width(100.dp))
                Text(v)
            }
        }
    }
}

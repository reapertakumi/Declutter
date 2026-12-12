package com.swipeclean

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

sealed class Screen {
    data object Home : Screen()
    data class Grid(val scope: Scope) : Screen()
    data class Clean(val scope: Scope, val startId: Long?, val back: Screen, val session: Int = 0) : Screen()
}


class MainActivity : ComponentActivity() {

    private var items by mutableStateOf<List<MediaItem>>(emptyList())
    private var loaded by mutableStateOf(false)
    private var hasPermission by mutableStateOf(false)
    private var reloadTick by mutableIntStateOf(0)
    private var afterDelete: (() -> Unit)? = null
    private var update by mutableStateOf<UpdateState?>(null)
    private val prefs by lazy { getSharedPreferences("ui", MODE_PRIVATE) }
    private var byMonth by mutableStateOf(false)
    lateinit var kept: KeptStore

    private val readPermissions: Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        Build.VERSION.SDK_INT >= 30 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshPermission()
    }

    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
        }
        afterDelete?.invoke(); afterDelete = null
        reloadTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        kept = KeptStore(this)
        byMonth = prefs.getBoolean("byMonth", false)
        Coil.setImageLoader(
            ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()) }.crossfade(true).build()
        )
        refreshPermission()

        setContent {
            DeclutterTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!hasPermission) PermissionScreen { permLauncher.launch(readPermissions) }
                    else androidx.compose.runtime.CompositionLocalProvider(LocalKept provides kept) { App() }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Back from the "install unknown apps" setting: finish the update if it was allowed.
        (update as? UpdateState.NeedsPermission)?.let { if (Updater.canInstall(this)) Updater.install(this, it.apk) }
        refreshPermission()
        if (hasPermission) reloadTick++
    }

    private fun refreshPermission() {
        fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
        hasPermission = readPermissions.any(::granted) ||
            (Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
    }

    @Composable
    private fun App() {
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { Updater.check()?.let { update = UpdateState.Available(it) } }
        LaunchedEffect(reloadTick) {
            items = withContext(Dispatchers.IO) { MediaRepo.load(this@MainActivity) }
            loaded = true
        }
        var screen by remember { mutableStateOf<Screen>(Screen.Home) }

        when (val s = screen) {
            Screen.Home -> HomeScreen(
                items = items, loaded = loaded, kept = kept,
                byMonth = byMonth, onByMonth = { byMonth = it; prefs.edit().putBoolean("byMonth", it).apply() },
                updateNote = { update?.let { st -> UpdateNote(st, onUpdate = { startUpdate(st, scope) }, onLater = { update = null }) } },
                onOpen = { screen = Screen.Grid(it) },
                onClean = { screen = Screen.Clean(Scope.All, null, Screen.Home) },
            )
            is Screen.Grid -> {
                BackHandler { screen = Screen.Home }
                GridScreen(
                    scope = s.scope, items = s.scope.filter(items), kept = kept,
                    onBack = { screen = Screen.Home },
                    onItem = { screen = Screen.Clean(s.scope, it.id, s) },
                    onClean = { screen = Screen.Clean(s.scope, null, s) },
                )
            }
            is Screen.Clean -> {
                // Snapshot the queue once so deletions/reloads don't reshuffle it mid-session.
                val queue = remember(s) {
                    val all = s.scope.filter(items)
                    if (s.startId != null) all.dropWhile { it.id != s.startId }.ifEmpty { all }
                    else all.filter { !kept.contains(it.id) }
                }
                val scopeAll = remember(s) { s.scope.filter(items) }
                CleanScreen(
                    title = s.scope.title,
                    queue = queue,
                    scopeItems = scopeAll,
                    kept = kept,
                    onRestart = { kept.removeAll(scopeAll.map { it.id }); screen = s.copy(startId = null, session = s.session + 1) },
                    onExit = { screen = s.back },
                    onDelete = { list -> deleteItems(list) { screen = s.back } },
                )
            }
        }
    }

    private fun startUpdate(st: UpdateState, scope: kotlinx.coroutines.CoroutineScope) {
        if (st is UpdateState.NeedsPermission) { Updater.openInstallPermissionSettings(this); return }
        val u = when (st) {
            is UpdateState.Available -> st.update
            is UpdateState.Failed -> st.update
            else -> return
        }
        scope.launch {
            update = UpdateState.Downloading(u, 0f)
            try {
                val apk = Updater.download(this@MainActivity, u) { p -> update = UpdateState.Downloading(u, p) }
                if (Updater.canInstall(this@MainActivity)) {
                    update = UpdateState.Available(u)
                    Updater.install(this@MainActivity, apk)
                } else {
                    update = UpdateState.NeedsPermission(u, apk)
                    Updater.openInstallPermissionSettings(this@MainActivity)
                }
            } catch (e: Exception) {
                update = UpdateState.Failed(u, "The download didn't finish")
            }
        }
    }

    private fun deleteItems(list: List<MediaItem>, done: () -> Unit) {
        if (list.isEmpty()) { done(); return }
        val uris = list.map { it.uri }
        if (Build.VERSION.SDK_INT >= 30) {
            val pi = MediaStore.createDeleteRequest(contentResolver, uris)
            afterDelete = done
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            var n = 0
            for (u in uris) {
                try { n += contentResolver.delete(u, null, null) } catch (_: Exception) {}
            }
            Toast.makeText(this, "Deleted $n item(s)", Toast.LENGTH_SHORT).show()
            reloadTick++
            done()
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Tone.Night).systemBarsPadding().padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text("Declutter", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text(
            "Go through your photos one at a time. Swipe left to delete, right to keep. Nothing is deleted until you confirm.",
            style = MaterialTheme.typography.bodyLarge, color = Tone.Fog,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onGrant, shape = androidx.compose.foundation.shape.CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Tone.Lilac, contentColor = Tone.LilacInk),
            modifier = Modifier.fillMaxWidth().height(58.dp),
        ) { Text("Allow access to photos and videos", style = MaterialTheme.typography.labelLarge) }
    }
}

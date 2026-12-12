package com.swipeclean

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val name: String,
    val bucketId: String,
    val bucketName: String,
    val date: Long,      // seconds since epoch (when taken, falling back to when added)
    val size: Long,      // bytes
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val mime: String,
    val path: String,
)

/** What a "Clean" applies to. */
sealed class Scope(val title: String) {
    data object All : Scope("Everything")
    data object Pictures : Scope("Pictures")
    data object Videos : Scope("Videos")
    data class Album(val bucketId: String, val name: String) : Scope(name)
    /** [month] is 0-based (Calendar.JANUARY = 0). */
    data class Month(val year: Int, val month: Int) : Scope(monthName(year, month))

    fun filter(items: List<MediaItem>): List<MediaItem> = when (this) {
        All -> items
        Pictures -> items.filter { !it.isVideo }
        Videos -> items.filter { it.isVideo }
        is Album -> items.filter { it.bucketId == bucketId }
        is Month -> items.filter { monthKey(it.date) == year * 12 + month }
    }
}

object MediaRepo {
    private const val TYPE = MediaStore.Files.FileColumns.MEDIA_TYPE

    fun load(context: Context): List<MediaItem> {
        val pathCol = if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH else "_data"
        val base = arrayOf(
            MediaStore.Files.FileColumns._ID, TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            "bucket_id", "bucket_display_name",
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.MIME_TYPE, pathCol,
        )
        val selection = "$TYPE IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        val order = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        val uri = MediaStore.Files.getContentUri("external")
        val resolver = context.contentResolver

        // "duration" is not present in the files table on every Android version; fall back if missing.
        val cursor: Cursor? = try {
            resolver.query(uri, base + "duration" + "datetaken", selection, null, order)
        } catch (e: Exception) {
            resolver.query(uri, base, selection, null, order)
        }
        val out = ArrayList<MediaItem>()
        cursor?.use { c ->
            fun idx(n: String) = c.getColumnIndex(n)
            val iId = idx(MediaStore.Files.FileColumns._ID)
            val iType = idx(TYPE)
            val iName = idx(MediaStore.MediaColumns.DISPLAY_NAME)
            val iBid = idx("bucket_id")
            val iBname = idx("bucket_display_name")
            val iDate = idx(MediaStore.MediaColumns.DATE_ADDED)
            val iSize = idx(MediaStore.MediaColumns.SIZE)
            val iW = idx(MediaStore.MediaColumns.WIDTH)
            val iH = idx(MediaStore.MediaColumns.HEIGHT)
            val iMime = idx(MediaStore.MediaColumns.MIME_TYPE)
            val iPath = idx(pathCol)
            val iDur = idx("duration")
            val iTaken = idx("datetaken")
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val video = c.getInt(iType) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val contentUri = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                out += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(contentUri, id),
                    isVideo = video,
                    name = c.str(iName),
                    bucketId = c.str(iBid),
                    bucketName = c.str(iBname).ifEmpty { "Other" },
                    date = c.lng(iTaken).let { if (it > 0) it / 1000 else c.lng(iDate) },
                    size = c.lng(iSize),
                    width = c.lng(iW).toInt(),
                    height = c.lng(iH).toInt(),
                    durationMs = c.lng(iDur),
                    mime = c.str(iMime),
                    path = c.str(iPath),
                )
            }
        }
        return out.sortedByDescending { it.date }
    }

    private fun Cursor.str(i: Int) = if (i < 0 || isNull(i)) "" else getString(i)
    private fun Cursor.lng(i: Int) = if (i < 0 || isNull(i)) 0L else getLong(i)
}

/** Remembers items the user already chose to keep, so a new Clean continues where they left off. */
class KeptStore(context: Context) {
    private val prefs = context.getSharedPreferences("kept", Context.MODE_PRIVATE)
    private var cache: MutableSet<String> = HashSet(prefs.getStringSet("ids", emptySet()) ?: emptySet())

    /** Bumped on every change so Compose redraws anything that shows kept marks. */
    var version by mutableIntStateOf(0)
        private set

    fun contains(id: Long): Boolean { version; return cache.contains(id.toString()) }
    fun countIn(items: List<MediaItem>): Int { version; return items.count { cache.contains(it.id.toString()) } }
    fun add(id: Long) { cache.add(id.toString()); save() }
    fun remove(id: Long) { cache.remove(id.toString()); save() }
    fun removeAll(ids: Collection<Long>) { ids.forEach { cache.remove(it.toString()) }; save() }
    private fun save() { prefs.edit().putStringSet("ids", HashSet(cache)).apply(); version++ }
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private val cal: java.util.Calendar by lazy { java.util.Calendar.getInstance() }

/** year * 12 + month for a timestamp in seconds. */
fun monthKey(seconds: Long): Int = synchronized(cal) {
    cal.timeInMillis = seconds * 1000
    cal.get(java.util.Calendar.YEAR) * 12 + cal.get(java.util.Calendar.MONTH)
}

fun monthName(year: Int, month: Int): String =
    java.text.DateFormatSymbols.getInstance().months[month] + " " + year

fun shortMonth(month: Int): String = java.text.DateFormatSymbols.getInstance().months[month]

package io.github.pedrubik2000.kumapie.ui

import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.os.Build
import android.provider.MediaStore.Video.Media
import io.github.pedrubik2000.kumapie.data.Settings

internal const val LOCAL_FOLDER = "local_folder"

internal fun videoFolder(settings: Settings) = settings.prefs.getString(LOCAL_FOLDER, null)?.takeIf { it.isNotBlank() }

internal data class TvVideo(val folder: String, val name: String, val uri: String) {
    val title get() = name.substringBeforeLast('.')

    fun query() = mapOf(
        "id" to "local-" + uri.substringAfter("media/").replace('/', '-'),
        "type" to "movie", "lang" to "ja", "url" to uri,
        "file" to name, "show" to title, "title" to title,
    )
}

internal fun videoFolders(videos: List<TvVideo>): List<String> = videos.map { it.folder }.distinct()
    .flatMap { folder -> generateSequence(folder) { it.substringBeforeLast('/', "").takeIf(String::isNotEmpty) } }
    .distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

internal fun videosIn(videos: List<TvVideo>, folder: String) = videos
    .filter { it.folder == folder || it.folder.startsWith("$folder/") }
    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { video: TvVideo -> video.name })

internal fun readVideos(resolver: ContentResolver): List<TvVideo> {
    val paths = if (Build.VERSION.SDK_INT >= 29) listOf(Media.VOLUME_NAME, Media.RELATIVE_PATH) else listOf(Media.DATA)
    val columns = listOf(Media._ID, Media.DISPLAY_NAME) + paths
    return resolver.query(Media.EXTERNAL_CONTENT_URI, columns.toTypedArray(), null, null, null)?.use(::indexedVideos).orEmpty()
}

internal fun indexedVideos(cursor: Cursor): List<TvVideo> = buildList {
    while (cursor.moveToNext()) {
        val name = cursor.getString(1) ?: continue
        if (name.substringAfterLast('.').lowercase() !in VIDEO_TYPES) continue
        val path = cursor.getString(2) ?: continue
        val folder = if (Build.VERSION.SDK_INT >= 29) (path + "/" + cursor.getString(3).orEmpty()).trimEnd('/') else path.substringBeforeLast('/')
        val source = if (Build.VERSION.SDK_INT >= 29) Media.getContentUri(path) else Media.EXTERNAL_CONTENT_URI
        add(TvVideo(folder, name, ContentUris.withAppendedId(source, cursor.getLong(0)).toString()))
    }
}

private val VIDEO_TYPES = setOf("mkv", "mp4", "avi", "webm", "m4v", "mov", "ts")

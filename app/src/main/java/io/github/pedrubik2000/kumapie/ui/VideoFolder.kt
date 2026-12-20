package io.github.pedrubik2000.kumapie.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.pedrubik2000.kumapie.StreamActivity
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun folderLabel(path: String): String =
    if (path.substringBefore('/') == "external_primary") tr("On this device") + path.removePrefix("external_primary") else path

@Composable
internal fun VideoFolderRow(settings: Settings, onChange: () -> Unit = {}) {
    var folder by remember { mutableStateOf(videoFolder(settings)) }
    var open by remember { mutableStateOf(false) }
    SetRow(tr("My folder"), folder?.let(::folderLabel) ?: tr("Videos here and in its subfolders show up in your Library"), hint = RowHint.OPEN, onOk = { open = true }) {
        SetPill(if (folder == null) tr("Choose…") else tr("Change"), it)
    }
    if (open) VideoFolderDialog(folder, choose = {
        settings.prefs.edit().putString(LOCAL_FOLDER, it).apply()
        folder = it
        open = false
        onChange()
    }) { open = false }
}

@Composable
internal fun VideoFolderDialog(folder: String?, choose: ((String?) -> Unit)? = null, close: () -> Unit) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember { mutableStateOf<Boolean?>(null) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) granted = true
        else request.launch(permission)
    }
    var videos by remember { mutableStateOf<List<TvVideo>?>(null) }
    LaunchedEffect(granted) {
        if (granted == true) videos = withContext(Dispatchers.IO) {
            runCatching { readVideos(context.contentResolver) }.getOrDefault(emptyList())
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize()) {
            DialogBand {
                SetPart(if (choose == null) tr("My folder") else tr("Choose your videos folder"))
                CompositionLocalProvider(LocalToGroups provides close) {
                    when {
                        granted == false -> {
                            PermissionRow(close)
                            if (choose != null && folder != null) RemoveFolderRow(folder, choose)
                        }
                        videos == null -> Section(tr("Loading…"))
                        else -> VideoRows(videos.orEmpty(), folder, choose, close)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(close: () -> Unit) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    SetRow(tr("Videos"), tr("Settings"), Modifier.focusRequester(first), onOk = {
        close()
        runCatching { context.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) }
    }) { SetPill(tr("Allow"), it) }
    LaunchedEffect(Unit) { first.focusSoon() }
}

@Composable
private fun RemoveFolderRow(folder: String, choose: (String?) -> Unit) {
    SetRow(tr("Remove"), folderLabel(folder), onOk = { choose(null) }) { }
}

@Composable
internal fun VideoRows(videos: List<TvVideo>, folder: String?, choose: ((String?) -> Unit)?, close: () -> Unit) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    val directories = remember(videos, choose == null) { if (choose != null) videoFolders(videos) else emptyList() }
    val files = remember(videos, folder) { if (folder != null && choose == null) videosIn(videos, folder) else emptyList() }
    LazyColumn(Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (directories.isEmpty() && files.isEmpty()) item {
            SetRow(tr("No files found for this"), folder?.let(::folderLabel).orEmpty(), Modifier.focusRequester(first), onOk = close) { SetPill(tr("Back"), it) }
        }
        if (choose != null) {
            itemsIndexed(directories) { i, path ->
                SetRow(folderLabel(path), "", if (i == 0) Modifier.focusRequester(first) else Modifier, onOk = { choose(path) }) {
                    if (path == folder) SetPill(tr("My folder"), it)
                }
            }
            if (folder != null) item { RemoveFolderRow(folder, choose) }
        }
        itemsIndexed(files) { i, video ->
            SetRow(video.title, folderLabel(video.folder), if (i == 0) Modifier.focusRequester(first) else Modifier, onOk = {
                context.startActivity(StreamActivity.intent(context, video.query(), 0.0))
            }) { SetPill(tr("Play"), it) }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

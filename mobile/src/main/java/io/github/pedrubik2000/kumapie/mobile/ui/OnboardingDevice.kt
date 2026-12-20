package io.github.pedrubik2000.kumapie.mobile.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block

@Composable
private fun AllowRow(title: String, why: String, allowed: Boolean, onAllow: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(block(6)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(why, color = Colors.dim, fontSize = 12.sp)
        }
        if (allowed) Text(tr("✓ Allowed"), color = Colors.text, fontSize = 14.sp) else Pill(tr("Allow"), onAllow, primary = true)
    }

@Composable
internal fun DevicePage(caption: String, menu: @Composable () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    var notify by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    var install by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notify = it }
    LifecycleResumeEffect(Unit) {
        install = context.packageManager.canRequestPackageInstalls()
        onPauseOrDispose {}
    }
    PageHead(caption, tr("On this device"), "")
    menu()
    AllowRow(tr("Notifications"), tr("To show the progress of downloads and syncing while kumapie is in the background."), notify) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    AllowRow(tr("Install updates"), tr("So kumapie can install its own new versions."), install) {
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }
    }
    StepButtons(onFinish, onFinish, label = tr("Start watching"))
}

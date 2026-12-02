package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListAccount
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AniListSection(settings: Settings) {
    val context = LocalContext.current
    val changed by aniListLogins
    var confirm by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf<AniListAccount.Last?>(null) }
    val sync = remember { AniListSync(settings.prefs) }
    LaunchedEffect(confirm) { last = null; if (confirm) last = AniListAccount.sendLast(sync) }
    val loggedIn = changed >= 0 && settings.anilistToken.isNotEmpty()
    Text(AniListAccount.why(), color = Colors.dim, fontSize = 14.sp)
    Text(AniListAccount.summary(settings), fontSize = 17.sp,
        color = if (!loggedIn && settings.anilistLoggedOut) Colors.accent else Colors.text)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (loggedIn) LookButton(onClick = { confirm = true }) { CapsText(tr("Log out")) }
        else LookButton(primary = true, onClick = {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(AniList.loginUrl()))) }
        }) { CapsText(tr("Log in with AniList")) }
    }
    if (confirm) LookSheet({ confirm = false }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Log out of AniList?"), color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(AniListAccount.confirmText(last), color = Colors.dim, fontSize = 14.sp)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(tr("Keep me logged in"), { confirm = false })
                if (last != null) Pill(tr("Yes, log out"), { if (last?.expired != true) settings.logOutAniList(); aniListLogins.intValue++; confirm = false }, primary = true)
            }
        }
    }
}

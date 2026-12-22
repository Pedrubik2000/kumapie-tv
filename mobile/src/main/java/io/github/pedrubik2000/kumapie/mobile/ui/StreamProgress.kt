package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.StreamKeys
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.goingThatExist

@Composable
internal fun streamRevision(prefs: SharedPreferences): Int {
    var revision by remember(prefs) { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == StreamKeys.SAVED || key == StreamKeys.SEEN || key.startsWith(StreamKeys.LAST) ||
                key.startsWith("alone_pos_") || key.startsWith("alone_len_") || key.startsWith("alone_final_")) revision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return revision
}

@Composable
internal fun rememberStreams(discovery: Discovery, settings: Settings, lang: String): List<Pair<Show, Episode>> {
    val context = LocalContext.current
    val revision = streamRevision(settings.prefs)
    val streams by produceState(emptyList<Pair<Show, Episode>>(), discovery, lang, revision) {
        if (lang == "ja") goingThatExist(discovery, context, settings, localFirst = true) { value = it }
        else value = emptyList()
    }
    return streams
}

@Composable
internal fun FollowProgress(page: TitlePage, prefs: SharedPreferences) {
    val revision = streamRevision(prefs)
    LaunchedEffect(page, page.meta, revision) {
        page.refreshProgress(prefs.getStringSet(StreamKeys.SEEN, emptySet()).orEmpty())
    }
}

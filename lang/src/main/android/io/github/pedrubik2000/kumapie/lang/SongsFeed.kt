package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import androidx.media3.common.Player
import io.github.pedrubik2000.kumapie.player.SceneController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

suspend fun findSongs(ctl: SceneController, player: Player, prefs: SharedPreferences) {
    while (player.duration <= 0) delay(500)
    val length = player.duration / 1000.0
    runCatching { io.github.pedrubik2000.kumapie.data.AniList.idOfKitsu(io.github.pedrubik2000.kumapie.data.Addons.titleOf(io.github.pedrubik2000.kumapie.data.StreamedEpisode.addonId(ctl.episode.id)), prefs) }
    ctl.useSongs(withContext(Dispatchers.IO) { SongFinder.find(prefs, ctl.episode, length) })
}

package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.lang.KnownWords

/** A rating and its "Answered: …" line (the card takes its scene in [io.github.pedrubik2000.kumapie.lang.RateFlow.leave]). */
class Rating(val rated: KnownWords.Rated, val label: String)

/** The ratings per form key. */
typealias Ratings = MutableMap<String, Rating>

/** Every word of the player's episode coloured by the index again (cheap: a few hundred words; shared with the TV). */
fun repaintWords(ctl: io.github.pedrubik2000.kumapie.player.SceneController, known: KnownWords) = known.repaint(ctl, pcColours = false)

@Composable
fun ColoursBackOn(library: io.github.pedrubik2000.kumapie.mobile.offline.Library, ctl: io.github.pedrubik2000.kumapie.player.SceneController) {
    var seen by remember { mutableStateOf(ctl.plainWords) }
    LaunchedEffect(ctl.plainWords) {
        if (seen && !ctl.plainWords) {
            library.refreshWordColours()
            repaintWords(ctl, library.languages.of(ctl.lang).known)
        }
        seen = ctl.plainWords
    }
}

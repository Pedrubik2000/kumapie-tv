package io.github.pedrubik2000.kumapie.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Related {
    var media by mutableStateOf<Int?>(null)
    var next by mutableStateOf(emptyList<AniListNext.Poster>())
    var like by mutableStateOf(emptyList<AniListNext.Poster>())
    val any get() = next.isNotEmpty() || like.isNotEmpty()
}

@Composable
fun rememberRelated(settings: Settings, titleId: String?): Related {
    val related = remember(titleId) { Related() }
    LaunchedEffect(titleId) {
        val id = titleId ?: return@LaunchedEffect
        val media = withContext(Dispatchers.IO) { runCatching { AniList.idOfKitsu(id, settings.prefs) }.getOrNull() } ?: return@LaunchedEffect
        related.media = media
        launch { related.next = AniListNext.watchNext(media, settings.anilistToken, settings.prefs) }
        related.like = AniListNext.alsoLike(media, settings.anilistToken, settings.prefs)
    }
    return related
}

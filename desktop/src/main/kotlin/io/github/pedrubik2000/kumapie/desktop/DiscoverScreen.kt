package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.Composable
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings

@Composable
fun DiscoverScreen(api: Api, settings: Settings, mines: List<Mine>, openFound: (Found) -> Unit) {
    Caps("Discover")
}

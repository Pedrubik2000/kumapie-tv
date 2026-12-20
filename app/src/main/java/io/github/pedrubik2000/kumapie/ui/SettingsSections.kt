package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Subtitles
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SKIP_MODES
import io.github.pedrubik2000.kumapie.player.STEP_SECONDS
import io.github.pedrubik2000.kumapie.player.skipLabel
import io.github.pedrubik2000.kumapie.update.Updater

@Composable
internal fun WatchingSection(settings: Settings, first: FocusRequester, colour: FocusRequester, onColouring: () -> Unit) {
    SetPart(tr("Subtitles"))
    var mode by remember { mutableStateOf(settings.subtitles) }
    StepperRow(tr("Subtitle display mode"), "", mode.label(Lang.JAPANESE), Modifier.focusRequester(first)) { by ->
        mode = Subtitles.entries[(mode.ordinal + by).mod(Subtitles.entries.size)]
        settings.subtitles = mode
    }
    var songs by remember { mutableStateOf(settings.songLyrics) }
    ToggleRow(tr("Song lyrics"), tr("Openings and endings, from the subtitles"), songs) { songs = !songs; settings.songLyrics = songs }
    SetPart(tr("Subtitle style"))
    StyleRows(settings)
    SetPart(tr("Player"))
    var step by remember { mutableStateOf(settings.seekStep) }
    StepperRow(tr("← → on the remote"), tr("The line before / after if it's this close, else this far"), "$step s") { by ->
        step = STEP_SECONDS[(STEP_SECONDS.indexOf(step).coerceAtLeast(0) + by).mod(STEP_SECONDS.size)]
        settings.seekStep = step
    }
    var skip by remember { mutableStateOf(settings.skipSongs) }
    StepperRow(tr("Skip songs"), tr("Off, or which songs skip by themselves"), skipLabel(skip)) { by ->
        skip = SKIP_MODES[(SKIP_MODES.indexOf(skip) + by).mod(SKIP_MODES.size)]
        settings.skipSongs = skip
    }
    SetPart(tr("Word colouring"))
    SetRow(tr("Word colouring"), tr("Opens its own screen."), Modifier.focusRequester(colour), RowHint.OPEN, onOk = onColouring) {
        SetValue((if (settings.plainWords) tr("off (lookup only)") else tr("on")) + "  ›", it)
    }
    FrequencyStyleRow(settings)
}

@Composable
private fun StyleRows(settings: Settings) {
    var reset by remember { mutableStateOf(false) }
    subtitleStyleRows(settings, tv = true).forEachIndexed { i, r ->
        StepperRow(r.label, r.note.orEmpty(), r.value) { by -> reset = false; r.step(by, true) }
        if (i == 0) Text(JapaneseFonts.SAMPLE, fontSize = 26.sp, color = Colors.text, fontFamily = JapaneseFonts.family(settings.japaneseFont), maxLines = 1, softWrap = false,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
    ActionRow(tr("Reset subtitle style"), if (reset) tr("Back to default") else "", tr("Reset")) { settings.resetSubtitleStyle(); reset = true }
}

@Composable
internal fun LookupSection(settings: Settings, first: FocusRequester) {
    SetPart(tr("Dictionaries"))
    SetDictionaries(settings, first)
    SetPart(tr("Popup"))
    PopupSize(settings)
    SetPart(tr("Word audio"))
    WordAudioRows(settings)
}

@Composable
internal fun ReviewSection(settings: Settings, first: FocusRequester) {
    SetPart(tr("Cards"))
    CardsToRows(settings, Modifier.focusRequester(first))
    if (!rememberCardsToAnki(settings)) ReviewLimitsRows(settings)
    SetPart(tr("Known words"))
    KnownFileRow(settings)
    AnkiKnownRows(settings)
}

@Composable
internal fun ShowsSection(settings: Settings, first: FocusRequester) {
    SetPart("AniList")
    TvAniList(settings, Modifier.focusRequester(first))
    SetPart(tr("Home"))
    var classic by remember { mutableStateOf(settings.homeClassic) }
    StepperRow(tr("Home style"), tr("How the Home screen looks"), if (classic) tr("Classic") else tr("Netflix")) { classic = !classic; settings.homeClassic = classic }
    var blur by remember { mutableStateOf(settings.blurUnwatched) }
    ToggleRow(tr("Blur episodes I haven't watched"), tr("No spoilers"), blur) { blur = !blur; settings.blurUnwatched = blur }
    if (remember { PickStore(settings.prefs).neverList().isNotEmpty() }) {
        SetPart(tr("Library and Discover"))
        TvNotForMe(settings)
    }
    SetPart(tr("Titles"))
    var series by remember { mutableStateOf(settings.seriesCharacters) }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    ToggleRow(tr("Characters of each series"), tr("Faces and names, made when it first opens"), series) {
        series = !series; settings.seriesCharacters = series; io.github.pedrubik2000.kumapie.lang.SeriesCharacters.pruneSoon(app)
    }
    TmdbRows(settings)
}

@Composable
internal fun SourcesSection(settings: Settings, first: FocusRequester) {
    SetPart(tr("Accounts and addons"))
    SourcesGroup(settings, first)
    SetPart(tr("Subtitle sources"))
    JimakuRows(settings)
    SetPart(tr("Files"))
    VideoFolderRow(settings)
}

@Composable
internal fun DeviceSection(settings: Settings, first: FocusRequester, buttons: FocusRequester, help: MutableState<Boolean>, onButtons: () -> Unit,
                           onUpdate: (Updater.Release) -> Unit) {
    SetPart(tr("Language and look"))
    LanguageGroup(settings, first)
    SetPart(tr("Storage"))
    StorageRows(settings)
    SetPart(tr("TV remote"))
    SetRow(tr("Change buttons"), tr("Choose what each button does"), Modifier.focusRequester(buttons), RowHint.OPEN, onOk = onButtons) {
        SetPill(tr("Open"), it)
    }
    ToggleRow(tr("Help screen and key hints"), tr("Shown on every screen"), help.value) { help.value = !help.value; settings.showHelp = help.value }
    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CheckSetupRow(settings)
        ActionRow(tr("Run setup again"), tr("Walk through the setup steps with your values. Nothing is unpaired or deleted"), tr("Run")) { SetupAgain.pending = true }
        UpdateRow(Modifier, onUpdate)
    }
    ExportRows()
    SetHeading(tr("Ideas and bugs"))
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        val code = remember { qr(ISSUES, 320) }
        Image(code.asImageBitmap(), null, Modifier.size(140.dp).background(androidx.compose.ui.graphics.Color.White).padding(6.dp))
        Column {
            Text(tr("Report a bug or share an idea: scan this with your phone, or open"), color = Colors.text)
            Text(ISSUES, color = Colors.accent)
        }
    }
    Text(io.github.pedrubik2000.kumapie.lang.TitleDifficulty.credit(), color = Colors.dim, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

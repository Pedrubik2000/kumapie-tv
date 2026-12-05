package io.github.pedrubik2000.kumapie.player

import android.view.KeyEvent
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr

/** Where a button press counts: while watching, or inside the word picker (each has its own buttons). */
enum class KeyContext(val label: String) { WATCH("While watching"), PICKER("In the word picker") }

/** Everything a button can do in the player. */
enum class Action(val label: String, val context: KeyContext = KeyContext.WATCH) {
    PLAY_PAUSE("Play / pause"),
    NEXT_SCENE("Next line"),
    PREVIOUS_SCENE("Previous line"),
    REPLAY_LINE("Replay line"),
    REPLAY_SCENE("Replay line and play on"), // REPLAY_LINE pauses after it
    CYCLE_SUBTITLES("Subtitles: hidden → blurred → both blurred → %s → both"),
    TOGGLE_GERMAN("%s subtitles"),   // the episode's language (the name stays: saved button maps use it)
    TOGGLE_ENGLISH("%s subtitles"),  // the translation's
    SLOW("Speed 0.75x"),
    PAUSE_AT_SCENE_END("Pause after each line / play on"),
    OPTIONS("Options"),
    HELP("Help (this list of buttons)"),
    WORD_PICKER("Pick a word"),
    // inside the word picker
    PICK_LEFT("Previous word", KeyContext.PICKER),
    PICK_RIGHT("Next word", KeyContext.PICKER),
    PICK_LEFT_COLOURED("Previous coloured word", KeyContext.PICKER),
    PICK_RIGHT_COLOURED("Next coloured word", KeyContext.PICKER),
    PICK_UP("Line above / into the definition", KeyContext.PICKER),
    PICK_DOWN("Line below / out of the definition", KeyContext.PICKER),
    PICK_AUDIO("Show the meaning; then a due word: rate it; another: hear it (twice: the definition)", KeyContext.PICKER),
    PICK_HEAR("Hear the word", KeyContext.PICKER),
    PICK_REPLAY_LINE("Replay the word's line", KeyContext.PICKER),
    PICK_READING("Replay the word's line", KeyContext.PICKER),
    PICK_MARK_KNOWN("Mark known / undo", KeyContext.PICKER),
    PICK_MINE("Add the word to Anki", KeyContext.PICKER),
    PICK_UNDO("Undo the last rating", KeyContext.PICKER),
    PICK_CLOSE("Close the picker", KeyContext.PICKER);

    /** The label in the menu language, with the episode's language names ([lang]; none: "the episode's language"). */
    fun text(lang: Lang? = null): String = when (this) {
        CYCLE_SUBTITLES, TOGGLE_GERMAN -> tr(label, lang?.displayName ?: tr("the episode's language"))
        TOGGLE_ENGLISH -> tr(label, lang?.translationDisplayName ?: tr("the translation"))
        else -> tr(label)
    }
}

enum class CardMove { LINE, OPEN, SCROLL_DOWN, SCROLL_UP, WALK_DOWN, WALK_UP }

fun cardMove(action: Action, shown: Boolean, open: Boolean, more: Boolean, stops: Int = 0, at: Int = -1): CardMove = when {
    !shown -> CardMove.LINE
    open -> if (action == Action.PICK_DOWN) CardMove.SCROLL_DOWN else CardMove.SCROLL_UP
    stops > 0 && action == Action.PICK_DOWN -> if (at < stops - 1) CardMove.WALK_DOWN else CardMove.LINE
    stops > 0 && action == Action.PICK_UP && at >= 0 -> CardMove.WALK_UP
    else -> if (action == Action.PICK_DOWN && more) CardMove.OPEN else CardMove.LINE
}

fun ratingOf(action: Action): Int? = when (action) {
    Action.PICK_LEFT, Action.PICK_LEFT_COLOURED -> 1
    Action.PICK_DOWN -> 2
    Action.PICK_RIGHT, Action.PICK_RIGHT_COLOURED -> 3
    Action.PICK_UP -> 4
    else -> null
}

/** The context's title in the menu language. */
val KeyContext.text: String get() = tr(label)

/**
 * Which key does what. A key with a long-press action acts when it is released (short) or held (long);
 * other keys act at once. Back is left to the system: it closes the player. Remote and gamepad (back
 * 2026-11-09): what has no key of its own (speed, pause at scene end, help) is in the Options menu.
 */
class KeyMap(
    val short: Map<Int, Action> = DEFAULT_SHORT,
    val long: Map<Int, Action> = DEFAULT_LONG,
) {
    companion object {
        val DEFAULT_SHORT = mapOf(
            KeyEvent.KEYCODE_DPAD_CENTER to Action.PLAY_PAUSE,
            KeyEvent.KEYCODE_ENTER to Action.PLAY_PAUSE,
            KeyEvent.KEYCODE_DPAD_RIGHT to Action.NEXT_SCENE,
            KeyEvent.KEYCODE_DPAD_LEFT to Action.PREVIOUS_SCENE,
            KeyEvent.KEYCODE_DPAD_UP to Action.REPLAY_LINE,
            KeyEvent.KEYCODE_DPAD_DOWN to Action.WORD_PICKER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to Action.PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY to Action.PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PAUSE to Action.PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to Action.NEXT_SCENE,
            KeyEvent.KEYCODE_MEDIA_NEXT to Action.NEXT_SCENE,
            KeyEvent.KEYCODE_MEDIA_REWIND to Action.PREVIOUS_SCENE,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS to Action.PREVIOUS_SCENE,
            KeyEvent.KEYCODE_MENU to Action.OPTIONS,
            // gamepad (8BitDo Ultimate 2C; its D-pad and stick arrive as the arrows, B as Back)
            KeyEvent.KEYCODE_BUTTON_A to Action.PLAY_PAUSE,
            KeyEvent.KEYCODE_BUTTON_X to Action.REPLAY_LINE,
            KeyEvent.KEYCODE_BUTTON_Y to Action.REPLAY_SCENE,
            KeyEvent.KEYCODE_BUTTON_L1 to Action.CYCLE_SUBTITLES,
            KeyEvent.KEYCODE_BUTTON_R1 to Action.CYCLE_SUBTITLES,
            KeyEvent.KEYCODE_BUTTON_SELECT to Action.WORD_PICKER,
            KeyEvent.KEYCODE_BUTTON_START to Action.OPTIONS,
        )
        val DEFAULT_LONG = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to Action.WORD_PICKER,
            KeyEvent.KEYCODE_DPAD_LEFT to Action.REPLAY_SCENE,
            KeyEvent.KEYCODE_DPAD_DOWN to Action.OPTIONS,
        )

        /** While the word picker is open. Back closes it (handled here so it doesn't close the player). */
        val PICKER = KeyMap(
            short = mapOf(
                KeyEvent.KEYCODE_DPAD_LEFT to Action.PICK_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT to Action.PICK_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP to Action.PICK_UP,
                KeyEvent.KEYCODE_DPAD_DOWN to Action.PICK_DOWN,
                KeyEvent.KEYCODE_DPAD_CENTER to Action.PICK_AUDIO,
                KeyEvent.KEYCODE_ENTER to Action.PICK_AUDIO,
                KeyEvent.KEYCODE_BACK to Action.PICK_CLOSE,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to Action.PICK_REPLAY_LINE,
                KeyEvent.KEYCODE_BUTTON_A to Action.PICK_AUDIO,
                KeyEvent.KEYCODE_BUTTON_X to Action.PICK_REPLAY_LINE,
                KeyEvent.KEYCODE_BUTTON_Y to Action.PICK_MINE,
                KeyEvent.KEYCODE_BUTTON_SELECT to Action.PICK_MARK_KNOWN,
                KeyEvent.KEYCODE_BUTTON_R2 to Action.PICK_HEAR, // on a due word A rates
                KeyEvent.KEYCODE_BUTTON_START to Action.PICK_UNDO,
            ),
            long = mapOf(
                KeyEvent.KEYCODE_DPAD_CENTER to Action.PICK_READING,
                KeyEvent.KEYCODE_ENTER to Action.PICK_READING,
                KeyEvent.KEYCODE_DPAD_DOWN to Action.PICK_MARK_KNOWN,
                KeyEvent.KEYCODE_DPAD_UP to Action.PICK_MINE,
                KeyEvent.KEYCODE_DPAD_LEFT to Action.PICK_LEFT_COLOURED,
                KeyEvent.KEYCODE_DPAD_RIGHT to Action.PICK_RIGHT_COLOURED,
            ),
        )
    }
}

/** Turns raw key events into actions, with long presses. Returns true when the event was used. */
class KeyHandler(private val keyMap: () -> KeyMap, private val onAction: (Action) -> Unit) {
    private val longFired = mutableSetOf<Int>()
    // Keys whose press was ours: their release is ours too, even if the map changed in between
    // (Back closes the picker on press; its release must not then close the player).
    private val pressed = mutableSetOf<Int>()

    fun handle(event: KeyEvent): Boolean {
        val keys = keyMap()
        val code = event.keyCode
        val short = keys.short[code]
        val long = keys.long[code]
        if (short == null && long == null) {
            if (event.action == KeyEvent.ACTION_UP && pressed.remove(code)) return true
            return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                pressed += code
                if (long == null) {
                    if (event.repeatCount == 0) onAction(short!!)
                } else if (event.repeatCount == 0) {
                    longFired -= code
                } else if (code !in longFired && (event.isLongPress || event.repeatCount >= 1)) {
                    longFired += code
                    onAction(long)
                }
            }
            KeyEvent.ACTION_UP -> {
                if (long != null && code !in longFired && code in pressed) short?.let(onAction)
                longFired -= code
                pressed -= code
            }
        }
        return true
    }
}

// ------------------------------------------------------------ remappable buttons (Settings > Change buttons)

/** One button: its key code, pressed briefly or held. */
data class Binding(val code: Int, val long: Boolean) {
    val label: String get() = if (long) tr("hold %s", keyLabel(code)) else keyLabel(code)
}

/** "OK, Play/Pause, hold ←": the buttons' names, each once (OK and Enter are both "OK"), short ones first. */
fun keyNames(bindings: Collection<Binding>): String =
    bindings.sortedBy { it.long }.map { it.label }.distinct().joinToString(", ")

/** The default buttons of a context, as bindings. */
fun defaultBindings(context: KeyContext): Map<Binding, Action> {
    val map = if (context == KeyContext.WATCH) KeyMap() else KeyMap.PICKER
    return (map.short.mapKeys { Binding(it.key, false) } + map.long.mapKeys { Binding(it.key, true) })
        .filterKeys { !isReservedKey(it.code) }
}

/** Bindings -> a KeyMap. Back always closes the picker (it can't be remapped, so there's always a way out). */
fun keyMapOf(context: KeyContext, bindings: Map<Binding, Action>): KeyMap {
    val short = bindings.filterKeys { !it.long }.mapKeys { it.key.code }.toMutableMap()
    val long = bindings.filterKeys { it.long }.mapKeys { it.key.code }
    if (context == KeyContext.PICKER) short[KeyEvent.KEYCODE_BACK] = Action.PICK_CLOSE
    return KeyMap(short, long)
}

/** Keys that can't be given to an action: Back and Home belong to the system. */
fun isReservedKey(code: Int): Boolean = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_HOME

/** A short, readable name for a key: "OK", "→", "Play/Pause". */
fun keyLabel(code: Int): String = when (code) {
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> "OK"
    KeyEvent.KEYCODE_DPAD_UP -> "↑"
    KeyEvent.KEYCODE_DPAD_DOWN -> "↓"
    KeyEvent.KEYCODE_DPAD_LEFT -> "←"
    KeyEvent.KEYCODE_DPAD_RIGHT -> "→"
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> tr("Play/Pause")
    KeyEvent.KEYCODE_MEDIA_PLAY -> tr("Play")
    KeyEvent.KEYCODE_MEDIA_PAUSE -> tr("Pause")
    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> tr("Fast-forward")
    KeyEvent.KEYCODE_MEDIA_REWIND -> tr("Rewind")
    KeyEvent.KEYCODE_MEDIA_NEXT -> tr("Next")
    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> tr("Previous")
    KeyEvent.KEYCODE_MENU -> tr("Menu")
    // a gamepad's buttons by their PS5 names (Android's: A is the bottom one, Y the top one)
    KeyEvent.KEYCODE_BUTTON_A -> "✕"
    KeyEvent.KEYCODE_BUTTON_B -> "○"
    KeyEvent.KEYCODE_BUTTON_X -> "□"
    KeyEvent.KEYCODE_BUTTON_Y -> "△"
    KeyEvent.KEYCODE_BUTTON_START -> "Options"
    KeyEvent.KEYCODE_BUTTON_SELECT -> "Create"
    KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
    KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
    KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 ->
        KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_BUTTON_")
    else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").lowercase().replace('_', ' ')
}

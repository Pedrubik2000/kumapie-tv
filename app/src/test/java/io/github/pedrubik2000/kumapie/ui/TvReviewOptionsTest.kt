package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
@OptIn(ExperimentalTestApi::class)
class TvReviewOptionsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun remoteChangesOrderAndIntervalAndSyncedSettingsRefresh() {
        val settings = Settings(RuntimeEnvironment.getApplication())
        settings.ankiKnownDays = 30
        rule.setContent { Column { ReviewLimitsRows(settings); AnkiKnownRows(settings) } }
        rule.onNodeWithText("New cards order").requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNodeWithText("Anki on your other devices").requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
        rule.runOnIdle {
            assertEquals("harmonic", settings.prefs.getString(SettingsSync.NEW_ORDER, null))
            assertEquals(1, settings.ankiKnownDays)
            settings.setAnkiDecks(Lang.JAPANESE, listOf("Core, 2k", "Japanese"))
            settings.prefs.edit().putInt(SettingsSync.NEW_PER_DAY, 17).putInt(SettingsSync.MAX_PER_DAY, 234).apply()
        }
        rule.onNodeWithText("Core, 2k").assertExists()
        rule.onNodeWithText("Japanese").assertExists()
        rule.onNodeWithText("17").assertExists()
        rule.onNodeWithText("234").assertExists()
    }

    private fun upload(name: String, text: String) = knownFileWords(
        "--abc\r\nContent-Disposition: form-data; name=\"words\"; filename=\"$name\"\r\n\r\n$text\r\n--abc--\r\n".toByteArray(),
        "multipart/form-data; boundary=abc"
    )

    @Test fun readsJitenAndPlainWordsLikeDesktop() {
        assertEquals(setOf("犬", "猫"), upload("words.CSV", "Word,Rank\r\n\"犬\",123\r\n猫\t7\r\n犬,1"))
        assertEquals(setOf("犬", "猫"), upload("words.txt", "\uFEFF犬\n# ignored\n 猫 \n"))
    }

    @Test fun invalidUploadsSupplyNoReplacement() {
        assertTrue(upload("words.zip", "犬").isEmpty())
        assertTrue(upload("words.txt", "\u0000犬").isEmpty())
        assertTrue(upload("words.csv", "Word,Rank\n").isEmpty())
    }

    @Test fun listsSupportedAudioAcrossAndWithinGroups() {
        val audio = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).build()
        val first = Tracks.Group(TrackGroup("a", audio, audio, audio), false,
            intArrayOf(C.FORMAT_HANDLED, C.FORMAT_UNSUPPORTED_TYPE, C.FORMAT_HANDLED), booleanArrayOf(true, false, false))
        val second = Tracks.Group(TrackGroup("b", audio), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(false))
        val video = Tracks.Group(TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()),
            false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
        assertEquals(listOf(first to 0, first to 2, second to 0), Tracks(listOf(video, first, second)).audioChoices())
    }
}

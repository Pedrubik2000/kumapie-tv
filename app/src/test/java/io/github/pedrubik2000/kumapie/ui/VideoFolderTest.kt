package io.github.pedrubik2000.kumapie.ui

import android.database.MatrixCursor
import android.provider.MediaStore.Video.Media
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class VideoFolderTest {
    @get:Rule val rule = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val clip = TvVideo("abcd-1234/Movies/Series", "Episode 01.MKV", "content://media/abcd-1234/video/media/7")

    @Test fun loggedOutWithOnlyLocalVideosStartsOnMyFolder() {
        val settings = Settings(app)
        settings.prefs.edit().putString(LOCAL_FOLDER, "external_primary/Movies").apply()
        val api = ShowsFake { """{"shows":[]}""" }
        rule.setContent { LibraryScreen(api, settings, {}, {}, {}, {}, {}) }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("My folder") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun volumeAndSubfoldersStaySeparate() {
        val videos = listOf(clip, clip.copy(folder = "abcd-1234/Movies2"), clip.copy(folder = "external_primary/Movies"))
        assertEquals(listOf(clip), videosIn(videos, "abcd-1234/Movies"))
        assertEquals(listOf(clip), videosIn(videos, clip.folder))
        assertEquals(emptyList<TvVideo>(), videosIn(videos, "unplugged"))
        assertNull(SettingsSync.name(LOCAL_FOLDER))
    }

    @Test fun mediaIndexUsesTheUsbVolumeAndSkipsOtherFormats() {
        val cursor = MatrixCursor(arrayOf(Media._ID, Media.DISPLAY_NAME, Media.VOLUME_NAME, Media.RELATIVE_PATH))
        cursor.addRow(arrayOf<Any>(7, clip.name, "abcd-1234", "Movies/Series/"))
        cursor.addRow(arrayOf<Any>(8, "clip.xyz", "abcd-1234", "Movies/"))
        assertEquals(listOf(clip), cursor.use(::indexedVideos))
    }

    @Test fun downAndOkPickTheParentFolder() {
        var selected: String? = null
        rule.setContent { VideoRows(listOf(clip), null, { selected = it }) {} }
        rule.onNodeWithText("abcd-1234").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertEquals("abcd-1234/Movies", selected)
    }

    @Test fun unpluggedFolderCanStillBeRemoved() {
        var selected: String? = clip.folder
        rule.setContent { VideoRows(emptyList(), clip.folder, { selected = it }) {} }
        rule.onNodeWithText("No files found for this").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertNull(selected)
    }

    @Test fun okOpensTheSelectedVideoInTheTvPlayer() {
        rule.setContent { VideoRows(listOf(clip), "abcd-1234/Movies", null) {} }
        rule.onNodeWithText("Episode 01").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("StreamActivity", intent.component?.shortClassName?.substringAfterLast('.'))
        assertEquals(clip.uri, intent.data?.getQueryParameter("url"))
        assertEquals(clip.name, intent.data?.getQueryParameter("file"))
    }
}

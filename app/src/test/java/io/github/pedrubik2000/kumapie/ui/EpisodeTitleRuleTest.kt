package io.github.pedrubik2000.kumapie.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeTitleRuleTest {
    @Test fun withBlurOnlyAWatchedEpisodeShowsItsTitle() {
        assertFalse(showsEpisodeTitle(blur = true, watched = false))
        assertTrue(showsEpisodeTitle(blur = true, watched = true))
    }

    @Test fun withoutBlurEveryTitleShows() {
        assertTrue(showsEpisodeTitle(blur = false, watched = false))
        assertTrue(showsEpisodeTitle(blur = false, watched = true))
    }
}

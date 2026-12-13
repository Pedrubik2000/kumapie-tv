package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Mine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextAiredTest {
    private fun mine(progress: Int, episodes: Int?, nextEp: Int = 0, format: String = "TV") =
        Mine(1, "1", "", "", "", "", format, episodes, "CURRENT", progress, 0.0, 0, emptyList(), 2020, nextEp = nextEp)

    @Test fun theEpisodeAfterTheLastWatched() = assertEquals(6, nextAired(mine(5, 12)))

    @Test fun aFinishedShowHasNone() = assertNull(nextAired(mine(12, 12)))

    @Test fun anAiringShowStopsAtTheLastAiredEpisode() {
        assertNull(nextAired(mine(5, 12, nextEp = 6)))
        assertEquals(5, nextAired(mine(4, 12, nextEp = 6)))
        assertEquals(6, nextAired(mine(5, 12, nextEp = 6).copy(nextAt = 100), nowSeconds = 200))
    }

    @Test fun anUnknownCountStillPlaysOn() = assertEquals(3, nextAired(mine(2, null)))

    @Test fun aMovieHasNoEpisodes() = assertNull(nextAired(mine(0, 1, format = "MOVIE")))
}

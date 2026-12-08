package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.ui.fitPicture
import org.junit.Assert.assertEquals
import org.junit.Test

class FitPictureTest {
    @Test
    fun postersAndCardsGetTheSmallestSizeThatCoversTheBox() {
        val anilist = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-abc.png"
        assertEquals(anilist.replace("/cover/large/", "/cover/medium/"), fitPicture(anilist, 220, 330))
        assertEquals(anilist, fitPicture(anilist, 1920, 780))
        val cover = "https://media.kitsu.app/anime/cover_images/7442/original.jpg?1597604210"
        assertEquals("https://media.kitsu.app/anime/cover_images/7442/small.jpg?1597604210", fitPicture(cover, 440, 248))
        assertEquals("https://media.kitsu.app/anime/cover_images/7442/large.jpg?1597604210", fitPicture(cover, 1920, 780))
        assertEquals("https://media.kitsu.app/anime/poster_images/7442/small.jpg", fitPicture("https://media.kitsu.app/anime/poster_images/7442/large.jpg", 220, 330))
        assertEquals("https://image.tmdb.org/t/p/w500/x.jpg", fitPicture("https://image.tmdb.org/t/p/original/x.jpg", 440, 248))
        assertEquals("https://example.com/a.jpg", fitPicture("https://example.com/a.jpg", 220, 330))
        assertEquals("https://image.tmdb.org/t/p/w1280/x.jpg", fitPicture("https://image.tmdb.org/t/p/w1280/x.jpg", 1920, 780))
        val small = anilist.replace("/cover/large/", "/cover/small/")
        assertEquals(small, fitPicture(small, 1920, 780))
    }
}

package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.EpisodeDiscussion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeDiscussionTest {
    private val episode = requireNotNull(EpisodeDiscussion.of("Nippon Sangoku", "alone:kitsu:123:12"))
    private val title = "Nippon Sangoku: The Three Nations of the Crimson Sun • Nippon Sangoku - Episode 12 discussion - FINAL"

    private fun post(name: String = title, id: String = "1ubod00") =
        """{"data":{"id":"$id","title":"$name","author":"AutoLovepon","subreddit":"anime"}}"""

    private fun results(vararg posts: String) = posts.joinToString(",", """{"data":{"children":[""", "]}}")

    @Test fun romanizedAliasAndFinal() {
        val link = episode.resolve { results(post(), post(title.replace("12", "123"))) }
        assertEquals("https://www.reddit.com/r/anime/comments/1ubod00/", link)
    }

    @Test fun noGuessing() {
        for (response in listOf(
            results(post(title.replace("12", "1"))),
            results(post(title.replace("Sangoku", "Sangoku Season 2"))),
            results(post(), post(id = "other")),
            results(post(id = "../other")),
            results(post().replace("AutoLovepon", "viewer")),
            results(), "<html>blocked</html>"
        )) assertEquals(episode.search, episode.resolve { response })
        assertEquals(episode.search, episode.resolve { error("offline") })
    }

    @Test fun recentEpisodeWhenRedditBlocksSearch() {
        val page = """<tr><img alt="Nippon Sangoku" class="anime-img"><span class="episode">Episode 12</span>
            <a href="https://www.reddit.com/r/anime/comments/1ubod00/thread/"></a></tr>"""
        fun open(html: String) = episode.resolve { if (it.contains("reddit.com")) error("403") else html }
        assertEquals("https://www.reddit.com/r/anime/comments/1ubod00/", open(page))
        assertEquals(episode.search, open(page.replace("Episode 12", "Episode 1")))
        assertEquals(episode.search, open(page.replace("www.reddit.com", "other.example")))
        assertEquals(episode.search, open(page + page.replace("1ubod00", "other")))
    }

    @Test fun seasonAndNumber() {
        assertNull(EpisodeDiscussion.of("Movie", "alone:kitsu:123"))
        assertNull(EpisodeDiscussion.of("Movie", "alone:tt123"))
        assertNull(EpisodeDiscussion.of("Series", "tt123:2:0"))
        assertNull(EpisodeDiscussion.of("Series", "tt123:0:1"))
        val sequel = EpisodeDiscussion("K-On!!", 3)
        assertEquals(sequel.search, sequel.resolve { results(post("K-On! - Episode 3 discussion")) })
        val second = requireNotNull(EpisodeDiscussion.of("A & B", "alone:tt123:2:3"))
        assertTrue(second.search.contains("A+%26+B+Season+2+%22Episode+3+discussion%22"))
        assertEquals(second.search, second.resolve { results(post("A & B - Episode 3 discussion")) })
    }
}

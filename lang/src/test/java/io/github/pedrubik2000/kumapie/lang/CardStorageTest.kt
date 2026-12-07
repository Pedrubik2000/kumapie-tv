package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class CardStorageTest {
    @Test fun namesFindsEveryAudioAndPicture() = assertEquals(setOf("a_1-2.ogg", "clip.mp4", "a_1.webp"),
        CardStorage.names("""{"Video":"[audio:a_1-2.ogg][audio:clip.mp4]","Image":"<img src=\"a_1.webp\">"}"""))

    @Test fun withoutMediaKeepsTheText() = assertEquals(setOf("Reading"),
        org.json.JSONObject(CardStorage.withoutMedia("""{"Video":"[audio:a.ogg]","Image":"<img src=\"a.webp\">","Sentence Audio":"[audio:b.ogg]","Reading":"よみ"}""")).keys().asSequence().toSet())

    @Test fun aRemovedWordKeepsItsColour() {
        val f = java.io.File.createTempFile("removed", ".txt").apply { delete() }
        CardIndex("ja", f).apply { build(emptyList(), emptyList(), emptyMap()) }.remember(mapOf("師匠" to "k", "言葉" to "b"))
        val again = CardIndex("ja", f).apply { build(emptyList(), emptyList(), emptyMap()) }
        assertEquals("k", again.colour("師匠"))
        assertEquals("b", again.colour("言葉"))
        assertEquals("u", again.colour("ほか"))
        assertEquals("u", again.state("師匠"))
        f.delete()
    }
}

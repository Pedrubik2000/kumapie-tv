package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class CardMediaTest {
    @Test fun audioAndPicture() = assertEquals("space_dandy_1200-3400.ogg" to "space_dandy_1200.webp",
        CardMedia.names(listOf("[audio:space_dandy_1200-3400.ogg]", "<img src=\"space_dandy_1200.webp\">", "銀河")))

    @Test fun textOnlyCard() = assertEquals(null to null, CardMedia.names(listOf("銀河", "galaxy")))

    @Test fun sizes() {
        assertEquals(480, CardMedia.WIDTH)
        assertEquals(16_000, CardMedia.AUDIO_BITRATE)
    }
}

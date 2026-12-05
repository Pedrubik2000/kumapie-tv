package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Backdrops.Choice
import org.junit.Assert.assertEquals
import org.junit.Test

class ChangePictureTest {
    private val found = listOf(Choice("kitsu", "http://k"), Choice("backdrop", "http://b"), Choice("episode", "http://e1", 1))

    @Test fun automaticShowsTheBackdropFirstThenKitsu() {
        assertEquals("http://b", withAutomatic(found)[0].url)
        assertEquals("http://k", withAutomatic(found.filter { it.kind != "backdrop" })[0].url)
        assertEquals("", withAutomatic(emptyList())[0].url)
    }

    @Test fun inUseIsThePickedPictureElseAutomatic() {
        val all = withAutomatic(found)
        assertEquals(0, inUse(all, null))
        assertEquals(2, inUse(all, "http://b"))
        assertEquals(1, inUse(all, "http://k"))
        assertEquals(0, inUse(all, "http://gone"))
    }
}

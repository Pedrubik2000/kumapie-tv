package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.data.AniListAccount
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSectionsTest {
    @Test fun theSevenSectionsInOrder() = assertEquals(
        listOf("Watching", "Looking up words", "Review", "Shows", "Video sources", "Sync", "On this device"),
        SECTIONS.map { it.second })

    @Test fun theStateLine() {
        assertEquals("Logged in as pedro", AniListAccount.summary("t", "pedro", false))
        assertEquals("Not logged in", AniListAccount.summary("", "pedro", false))
        assertEquals("Login expired: log in again", AniListAccount.summary("", "pedro", true))
    }
}

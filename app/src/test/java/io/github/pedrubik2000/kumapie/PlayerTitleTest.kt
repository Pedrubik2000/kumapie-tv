package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.ui.barTitle
import org.junit.Assert.assertEquals
import org.junit.Test

/** The player's top line read "ベイビーステップ2 1" on his bedroom TV (2026-12-05): the episode number glued to the show. */
class PlayerTitleTest {
    @Test fun bareNumberIsTheEpisode() = assertEquals("ベイビーステップ2 · Ep 1", barTitle("ベイビーステップ2", "ベイビーステップ2 1"))

    @Test fun ownEpisodeTitleIsKept() = assertEquals("フリーレン · 冒険の終わり", barTitle("フリーレン", "冒険の終わり"))

    @Test fun titleThatStartsWithTheShowStaysWhole() = assertEquals("フリーレン 2期 第3話", barTitle("フリーレン", "フリーレン 2期 第3話"))
}

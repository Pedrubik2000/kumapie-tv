package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.player.LiveLines
import org.junit.Assert.assertEquals
import org.junit.Test

/** Sung lines of a Jimaku file ([Jimaku.cues] `songs`), as the phone's jimaku.py keeps them: "♪ " + text, kana only. */
class JimakuSongsTest {
    private val ass = "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
        "Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,おはよう\n" +
        "Dialogue: 0,0:00:10.00,0:00:14.00,OP,,0,0,0,,{\\i1}君の名前を\\N呼んでいた\n" +
        "Dialogue: 0,0:00:14.00,0:00:18.00,OP,,0,0,0,,{\\k20}き{\\k30}み{\\k40}の\n" +
        "Dialogue: 0,0:00:10.00,0:00:14.00,OP-Romaji,,0,0,0,,Kimi no namae wo\n" +
        "Dialogue: 0,0:00:20.00,0:00:21.00,Default,,0,0,0,,元気？\n"

    @Test fun anAssKeepsWholeSungLinesOnlyWhenAsked() {
        assertEquals(listOf("おはよう", "元気？"), Jimaku.cues("x.ass", ass.toByteArray()).map { it.text })
        assertEquals(listOf("おはよう", "♪ 君の名前を 呼んでいた", "元気？"), Jimaku.cues("x.ass", ass.toByteArray(), songs = true).map { it.text })
    }

    @Test fun anSrtKeepsSungLinesWithKanaOnly() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n♪ ひかりの中へ\n\n2\n00:00:03,000 --> 00:00:04,000\n♪～\n\n3\n00:00:05,000 --> 00:00:06,000\n♪ Hikari no naka e\n\n4\n00:00:07,000 --> 00:00:08,000\nはい\n"
        assertEquals(listOf("はい"), Jimaku.cues("x.srt", srt.toByteArray()).map { it.text })
        assertEquals(listOf("♪ ひかりの中へ", "はい"), Jimaku.cues("x.srt", srt.toByteArray(), songs = true).map { it.text })
    }

    @Test fun theFitHearsSaidLinesOnly() = assertEquals(listOf(1.0, 20.0),
        LiveLines.said(Jimaku.cues("x.ass", ass.toByteArray(), songs = true).map { Triple(it.start, it.end, it.text) }))
}

package io.github.pedrubik2000.kumapie.mobile.offline

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.data.JimakuRelease
import org.junit.Assert.assertEquals
import org.junit.Test

class JimakuTest {
    private val files = listOf(
        "[Erai-raws] Sousou no Frieren - 07 [1080p][Multiple Subtitle].ja.ass",
        "Sousou.no.Frieren.S01E07.WEBRip.Netflix.ja[cc].srt",
        "Sousou.no.Frieren.S01E08.WEBRip.Netflix.ja[cc].srt",
        "Frieren BD 1-28.zip",
        "Frieren.S01E07.7z").map { it to "" }

    @Test fun theEpisodesOwnFileOfTheSameReleaseFirst() = assertEquals(listOf(files[1].first, files[0].first, "Frieren BD 1-28.zip"),
        Jimaku.rank(files, 7, "Sousou.no.Frieren.S01E07.1080p.NF.WEB-DL.mkv").map { it.first })

    @Test fun aReleaseThatFittedBeforeComesFirst() = assertEquals(listOf("[gg]_Higashi_no_Eden_-_02_[5A2E6B7C].ass", "[Coalgirls]_Eden_of_the_East_02_(1920x1080_Blu-Ray_FLAC)_[2C4E5B11].ass"),
        Jimaku.rank(listOf("[Coalgirls]_Eden_of_the_East_02_(1920x1080_Blu-Ray_FLAC)_[2C4E5B11].ass", "[gg]_Higashi_no_Eden_-_02_[5A2E6B7C].ass").map { it to "" },
            2, "[bonkai77] Eden of the East - 02 [1080p] [DUAL-AUDIO] [x265] [HEVC].mkv", "[gg]_Higashi_no_Eden_-_01_[1F3D9A20].ass").map { it.first })

    @Test fun aWebVideoTakesTheWebFileBeforeTheBroadcastOne() = assertEquals(listOf("Baby Steps.S01E01.WEBRip.Netflix.ja.srt", "Baby Steps - E01 - [TV].srt"),
        Jimaku.rank(listOf("Baby Steps - E01 - [TV].srt", "Baby Steps.S01E01.WEBRip.Netflix.ja.srt").map { it to "" }, 1, "[HorribleSubs] Baby Steps - 01 [1080p].mkv").map { it.first })

    @Test fun theShowsOwnTitleIsNoLikeness() = assertEquals("[SubsPlease] Frieren - 07.ass",
        Jimaku.rank(listOf("[Other] Sousou no Frieren - 07.ass", "[SubsPlease] Frieren - 07.ass").map { it to "" }, 7,
            "[SubsPlease] Sousou no Frieren - 07 (1080p).mkv", show = "Sousou no Frieren").first().first)

    @Test fun dvdIsItsOwnCut() {
        val files = listOf("Show - 01 [BD].ass", "Show - 01 [DVD].ass").map { it to "" }
        assertEquals("Show - 01 [DVD].ass", Jimaku.rank(files, 1, "[X] Show - 01 [DVDRip].mkv").first().first)
        assertEquals("Show - 01 [BD].ass", Jimaku.rank(files.reversed(), 1, "[X] Show - 01 [BDRemux].mkv").first().first)
        assertEquals(".ass · DVD", JimakuRelease.format("Show - 01 [DVD].ass"))
    }

    @Test fun alwaysThisReleaseWinsUnlessItLacksTheEpisode() {
        val files = listOf("[Other] Show - 03.srt", "[Fav] Show - 02.ass", "[Fav] Show - 03.ass").map { it to "" }
        assertEquals("[Fav] Show - 03.ass", Jimaku.rank(files, 3, "[Other] Show - 03.mkv", "[Other] Show - 01.srt", "Show", "fav").first().first)
        assertEquals("[Other] Show - 03.srt", Jimaku.rank(files.take(2), 3, "[Other] Show - 03.mkv", "", "Show", "Fav").first().first)
    }

    @Test fun eachEpisodeKeepsItsOwnFileInUse() {
        val was = Jimaku.cache
        Jimaku.cache = java.nio.file.Files.createTempDirectory("jimaku").toFile()
        try { sameEpisodeNames() } finally { Jimaku.cache?.deleteRecursively(); Jimaku.cache = was }
    }

    private fun sameEpisodeNames() {
        val line = listOf(Jimaku.Line(1.0, 2.0, "はい"))
        Jimaku.use("Frieren", null, 7, "frieren07.mkv", true, "[A] Frieren - 07.ass")
        Jimaku.keep("Frieren", null, 7, "frieren07.mkv", line, songs = true)
        Jimaku.use("Dandadan", null, 2, "dandadan02.mkv", true, "[B] Dandadan - 02.srt")
        Jimaku.keep("Dandadan", null, 2, "dandadan02.mkv", line, songs = true)
        assertEquals("[A] Frieren - 07.ass", Jimaku.inUse("Frieren", null, 7, "frieren07.mkv", true))
        assertEquals("[B] Dandadan - 02.srt", Jimaku.inUse("Dandadan", null, 2, "dandadan02.mkv", true))
        assertEquals("", Jimaku.inUse("Frieren", null, 8, "frieren08.mkv", true))
        assertEquals(setOf("[A] Frieren - 07.ass", "[B] Dandadan - 02.srt"),
            java.io.File(Jimaku.cache, "jimaku").listFiles { f -> f.name.endsWith(".name") }!!.map { it.readText() }.toSet())
    }

    @Test fun releaseAndCoverage() {
        assertEquals(JimakuRelease.releaseOf("Show.S01E03.WEBRip.Netflix.ja.srt"), JimakuRelease.releaseOf("Show.S01E04.WEBRip.Netflix.ja.srt"))
        assertEquals(2 to 3, JimakuRelease.covers(listOf("[Fav] Show - 01.ass", "[Fav] Show - 02.ass", "[Other] Show - 01.srt", "[Other] Show - 02.srt", "[Other] Show - 03.srt", "Show 1-3.zip"), "Fav"))
    }

    @Test fun episodeNumbers() = assertEquals(listOf(1 to 7, null to 7, null to 12, null to null),
        listOf("Show.S01E07.mkv", "[Group] Show - 07 [1080p].ass", "Show EP12.srt", "Show.srt").map(Jimaku::numbers))

    @Test fun aBilingualAssKeepsWhatIsSaidInJapanese() {
        val ass = "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.00,0:00:02.00,MainCN,,0,0,0,,这个时间点\n" +
            "Dialogue: 0,0:00:01.00,0:00:02.00,MainJP,,0,0,0,,このタイミングで\n" +
            "Dialogue: 0,0:00:07.00,0:00:08.00,Signs,,0,0,0,,{\\pos(10,10)}看板\n" +
            "Dialogue: 0,0:00:05.00,0:00:06.50,Default,,0,0,0,,{\\i1}大丈夫\\Nだよ（笑い）\n"
        assertEquals(listOf(Jimaku.Line(1.0, 2.0, "このタイミングで"), Jimaku.Line(5.0, 6.5, "大丈夫 だよ")), Jimaku.cues("x.ass", ass.toByteArray()))
    }

    @Test fun srtWithoutMusicAndReadings() {
        val srt = "1\n00:00:01,000 --> 00:00:02,500\n後藤(ごとう)さん\n\n2\n00:00:03,000 --> 00:00:04,000\n♪～\n\n3\n00:01:03,250 --> 00:01:04,000\n<i>はい</i>\nそうです\n"
        assertEquals(listOf(Jimaku.Line(1.0, 2.5, "後藤さん"), Jimaku.Line(63.25, 64.0, "はい そうです")), Jimaku.cues("x.srt", srt.toByteArray()))
    }

    @Test fun netflixCaptionsKeepOnlyWhatIsSaid() = assertEquals(listOf("", "ちょっ てめっ", "絶滅したわ そんな男", "ああ ヤダヤダ", ""),
        listOf("（男子生徒の話し声）", "（彼氏）ちょっ てめっ", "（ミーコ･ムーコ）絶滅したわ そんな男", "（モモ）ああ ヤダヤダ", "♪～").map(Jimaku::spoken))

    @Test fun linesSavedTwiceOverAreTurnedBack() = assertEquals(
        "♪ Defects… ♪\nCafé “ok”\n日本語 â stays\nplain",
        Jimaku.unmangle("â™ª Defectsâ€¦ â™ª\nCafÃ© â€œokâ€\u009D\n日本語 â stays\nplain"))

    @Test fun anAddonsAddressAsPasted() = assertEquals(List(4) { "https://a.example/cfg=1" }, listOf(
        "https://a.example/cfg=1/manifest.json", "stremio://a.example/cfg=1/manifest.json", " a.example/cfg=1/ ", "https://a.example/cfg=1").map(Addons::base))
}

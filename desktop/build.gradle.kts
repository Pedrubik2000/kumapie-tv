plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    sourceSets.main {
        kotlin.srcDir("../core/src/main/java")
        resources.srcDir("../core/src/main/res")
        resources.include("font/**")
        kotlin.exclude("io/github/pedrubik2000/kumapie/update/**")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/LiveLines.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentLine.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentStatus.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentStream.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/data/SetupCheck.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/ui/CardPicture.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/ui/Fonts.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/ui/Phrases.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/Players.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/ScreenFrame.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/AudioAwake.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/PlayedAudio.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/DecodeRetry.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/player/AudioJump.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentDataSource.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentRouting.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentEngine.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/ui/LogoTitle.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/ui/PicturePick.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/data/Playable.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/data/Onboarding.kt")
        kotlin.exclude("io/github/pedrubik2000/kumapie/data/Startup.kt")
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.json:json:20260814")
    implementation("uk.co.caprica:vlcj:4.12.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
}

compose.desktop {
    application {
        mainClass = "io.github.pedrubik2000.kumapie.desktop.MainKt"
        System.getenv("KUMAPIE_VLC")?.takeIf { it.isNotBlank() }?.let { jvmArgs += "-Dkumapie.vlc=" + it.replace('\\', '/') }
        nativeDistributions {
            packageName = "kumapie"
            modules("jdk.unsupported")
        }
    }
}

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    sourceSets.main {
        kotlin.srcDir("../core/src/main/java")
        kotlin.srcDir("../lang/src/main/java")
        resources.srcDir("../core/src/main/res")
        resources.include("font/**")
        kotlin.exclude("io/github/pedrubik2000/kumapie/update/**")
        kotlin.exclude { e -> !e.isDirectory && e.file.invariantSeparatorsPath.let { p -> "/lang/src/main/java/" in p && p.substringAfterLast("/") !in setOf("Progress.kt", "ReadPlaceLine.kt", "Noise.kt", "ReplaceText.kt", "DeviceCache.kt", "SettingsSync.kt", "StreamsMerge.kt", "Model.kt", "JapaneseModel.kt", "JapaneseDownload.kt", "JitenSplitter.kt", "SplitterManifest.kt", "EpisodeBuilder.kt", "Fitter.kt", "MkvIndex.kt", "MkvAhead.kt", "Hoshidicts.kt", "DictList.kt", "DictFetch.kt", "Recommended.kt", "Redirects.kt", "PersonalDictionary.kt", "JapaneseLookup.kt", "GlossaryHtml.kt", "WordChoices.kt", "SensePick.kt", "DictEntry.kt", "CardDefinition.kt", "DictionaryEngine.kt", "SeriesCharacterIds.kt") } }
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
    implementation(project(":kumahub"))
    implementation("org.xerial:sqlite-jdbc:3.46.1.3")
    implementation("com.worksap.nlp:sudachi:0.8.2")
    implementation("uk.co.caprica:vlcj:4.12.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
}

compose.desktop {
    application {
        mainClass = "io.github.pedrubik2000.kumapie.desktop.MainKt"
        jvmArgs += listOf("-Xmx1g", "-XX:+ExplicitGCInvokesConcurrent")
        jvmArgs += "-Djava.library.path=${"$"}APPDIR/resources"
        System.getenv("KUMAPIE_VLC")?.takeIf { it.isNotBlank() }?.let { jvmArgs += "-Dkumapie.vlc=" + it.replace('\\', '/') }
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi)
            packageName = "kumapie"
            packageVersion = "1.0.16"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appResources"))
            vendor = "kumapie"
            modules("jdk.unsupported", "java.sql")
            windows {
                perUserInstall = true
                menu = true
                shortcut = true
                dirChooser = false
                upgradeUuid = "6f1c2b9e-4a7d-4e3a-9c55-0d8b2f6e7a11"
            }
        }
    }
}

tasks.withType<JavaExec>().configureEach { jvmArgs("-Djava.library.path=" + file("appResources/windows").path) }

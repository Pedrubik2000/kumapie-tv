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
        kotlin.exclude("io/github/pedrubik2000/kumapie/torrent/TorrentLine.kt")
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
    implementation(project(":hachidori-pc"))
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
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi)
            packageName = "kumapie"
            packageVersion = "1.0.63"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appResources"))
            vendor = "kumapie"
            modules("jdk.unsupported", "java.sql", "jdk.httpserver")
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

val hdBuild = layout.buildDirectory.dir("hachidori-android")

val hdAndroid by tasks.registering(Exec::class) {
    val hd = rootProject.file("hachidori")
    inputs.dir(File(hd, "extension"))
    inputs.files(File(hd, "android/popup.html"), File(hd, "android/popup.js"))
    outputs.dir(hdBuild)
    commandLine(System.getenv("KUMAPIE_PYTHON") ?: "python", File(hd, "scripts/build-android.py").path, "--output-dir", hdBuild.get().asFile.path)
}

val hdExt by tasks.registering(Sync::class) {
    val ext = System.getenv("KUMAPIE_HDEXT")?.takeIf { it.isNotBlank() }
    if (ext == null) dependsOn(hdAndroid)
    from(ext ?: hdBuild) { exclude("android/lib/**", "android/pc/**") }
    into(layout.projectDirectory.dir("appResources/windows/hachidori-ext"))
}

val vlcLib by tasks.registering(Sync::class) {
    val vlc = System.getenv("KUMAPIE_VLC")?.takeIf { it.isNotBlank() }
    onlyIf { vlc != null }
    vlc?.let {
        from(it) {
            include("libvlc.dll", "libvlccore.dll", "COPYING.txt", "plugins/**")
            exclude("plugins/gui/**", "plugins/lua/**",
                "plugins/visualization/**", "plugins/video_splitter/**", "plugins/services_discovery/**", "plugins/plugins.dat")
        }
    }
    into(layout.projectDirectory.dir("appResources/windows/vlc"))
}

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(hdExt, vlcLib) }

val scratchAppData = System.getenv("KUMAPIE_TEST_APPDATA")?.takeIf { it.isNotBlank() } ?: layout.buildDirectory.dir("appdata").get().asFile.path

tasks.withType<JavaExec>().configureEach {
    jvmArgs("-Djava.library.path=" + file("appResources/windows").path)
    System.getenv("KUMAPIE_HDEXT")?.takeIf { it.isNotBlank() }?.let { jvmArgs("-Dkumapie.hdext=$it") }
    environment("APPDATA", scratchAppData)
    environment("KUMAPIE_TEST_APPDATA", scratchAppData)
}

dependencies { testImplementation(kotlin("test")) }

tasks.test {
    useJUnitPlatform()
    jvmArgs("-Djava.awt.headless=false", "-Djava.library.path=" + file("appResources/windows").path)
    System.getenv("KUMAPIE_HDEXT")?.takeIf { it.isNotBlank() }?.let { jvmArgs("-Dkumapie.hdext=$it") }
    environment("APPDATA", scratchAppData)
    environment("KUMAPIE_TORRENT_LOCAL", "1")
    dependsOn(vlcLib)
    environment.remove("KUMAPIE_VLC")
    systemProperty("compose.application.resources.dir", file("appResources/windows").path)
    testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    sourceSets.main {
        kotlin.srcDir("../core/src/main/java")
        kotlin.exclude("io/github/pedrubik2000/kumapie/update/**")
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

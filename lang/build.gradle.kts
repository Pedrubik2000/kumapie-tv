plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.pedrubik2000.kumapie.lang"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

extensions.configure<com.android.build.api.dsl.LibraryExtension> { sourceSets.getByName("main").kotlin.directories.add("src/main/android") }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.46.1.3")
    api(project(":core"))
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.media3:media3-transformer:1.11.1")
    implementation("androidx.media3:media3-effect:1.11.1")
    implementation("androidx.media3:media3-muxer:1.11.1")
    api(project(":kumahub"))
    implementation(project(":settings-persistence"))
    testImplementation(testFixtures(project(":settings-persistence")))
    implementation("com.worksap.nlp:sudachi:0.8.2")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
}

tasks.register<JavaExec>("jitenSplit") {
    val test = tasks.named<Test>("testDebugUnitTest")
    classpath = files(test.map { it.classpath })
    mainClass.set("io.github.pedrubik2000.kumapie.lang.JitenSplitCli")
    standardInput = System.`in`
    maxHeapSize = "1g"
}

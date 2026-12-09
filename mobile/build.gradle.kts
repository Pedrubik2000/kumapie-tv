
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

val appVersion = (findProperty("versionName") as String?) ?: "0.0.0"
val appVersionCode = appVersion.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    .let { (it.getOrElse(0) { 0 } * 10000 + it.getOrElse(1) { 0 } * 100 + it.getOrElse(2) { 0 }).coerceAtLeast(1) }

android {
    namespace = "io.github.pedrubik2000.kumapie.mobile"
    compileSdk = 37
    testOptions.unitTests.isIncludeAndroidResources = true

    defaultConfig {
        applicationId = "io.github.pedrubik2000.kumapie.mobile"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion
        buildConfigField("String", "UPDATE_REPO", "\"Pedrubik2000/kumapie-tv\"")
        ndk { abiFilters += "arm64-v8a" }
        manifestPlaceholders["prepareScheme"] = "kumapie"
    }

    val keystore = System.getenv("KUMAPIE_KEYSTORE")
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("KUMAPIE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KUMAPIE_KEY_ALIAS")
                keyPassword = System.getenv("KUMAPIE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["prepareScheme"] = "kumapie-debug"
        }
        create("dev") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging { jniLibs { useLegacyPackaging = true; pickFirsts += "lib/**/libc++_shared.so" } }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

val localBuildPython: String? = rootProject.file("local.properties").takeIf { it.exists() }
    ?.readLines()?.firstOrNull { it.startsWith("chaquopy.buildPython=") }?.substringAfter("=")?.trim()
chaquopy {
    defaultConfig {
        version = "3.10"
        localBuildPython?.let { buildPython(it) }
        pip {
            install("requests")
            install("yt-dlp")
            install("yt-dlp-ejs")
        }
    }
}

val sherpaVersion = "1.13.8"
val sherpaAar = layout.buildDirectory.file("libs/sherpa-onnx-$sherpaVersion.aar").get().asFile
if (!sherpaAar.exists()) {
    sherpaAar.parentFile.mkdirs()
    val url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaVersion/sherpa-onnx-$sherpaVersion.aar").toURL()
    sherpaAar.writeBytes(url.readBytes())
}

val vvVersion = "0.17.1"
val vvOrtVersion = "1.23.2"
val vvAar = layout.buildDirectory.file("libs/voicevoxcore-android-$vvVersion.aar").get().asFile
val vvOrt = layout.buildDirectory.dir("vvort").get().asFile
if (!vvAar.exists() || !File(vvOrt, "arm64-v8a/libvoicevox_onnxruntime.so").exists()) {
    val tmp = layout.buildDirectory.dir("tmp/vv").get().asFile.apply { mkdirs() }
    val zip = File(tmp, "java_packages.zip").apply {
        writeBytes(uri("https://github.com/VOICEVOX/voicevox_core/releases/download/$vvVersion/java_packages.zip").toURL().readBytes())
    }
    copy { from(zipTree(zip)); include("**/voicevoxcore-android-$vvVersion.aar"); eachFile { path = name }; into(vvAar.parentFile) }
    val tgz = File(tmp, "ort.tgz").apply {
        writeBytes(uri("https://github.com/VOICEVOX/onnxruntime-builder/releases/download/voicevox_onnxruntime-$vvOrtVersion/" +
            "voicevox_onnxruntime-android-arm64-$vvOrtVersion.tgz").toURL().readBytes())
    }
    copy { from(tarTree(resources.gzip(tgz))); include("**/libvoicevox_onnxruntime.so"); eachFile { path = "arm64-v8a/$name" }; into(vvOrt) }
}
android.sourceSets.getByName("main").jniLibs.srcDir(vvOrt)

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation(files(vvAar))
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("jakarta.annotation:jakarta.annotation-api:2.1.1")
    implementation("jakarta.validation:jakarta.validation-api:3.0.2")
    implementation(project(":core"))
    implementation(project(":lang"))
    implementation(project(":hachidori-android"))
    implementation(files(sherpaAar))
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media3:media3-transformer:1.11.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("dev.chrisbanes.haze:haze-blur:2.1.0")
}

tasks.configureEach { if (name.startsWith("lintVital") && name.endsWith("Dev")) enabled = false }

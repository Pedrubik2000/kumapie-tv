plugins {
    kotlin("jvm")
    `java-test-fixtures`
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":kumahub"))
    compileOnly("org.json:json:20240303")
    testFixturesCompileOnly("org.json:json:20240303")
}

plugins {
    kotlin("jvm") version "2.1.10"
    kotlin("plugin.serialization") version "2.1.10"
    application
    alias(libs.plugins.detekt)
}

group = "com.rustor.server"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

val ktorVersion = "3.1.1"

application {
    mainClass.set("com.rustor.server.MainKt")
}

dependencies {
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-netty:$ktorVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-java:$ktorVersion")
    testImplementation("io.ktor:ktor-client-mock:$ktorVersion")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:$ktorVersion")

    detektPlugins(libs.detekt.ktlint)
}

detekt {
    config.setFrom(rootProject.file("../config/detekt/detekt.yml"))
    buildUponDefaultConfig.set(true)
    autoCorrect.set(!providers.environmentVariable("CI").isPresent)
}

tasks.test {
    useJUnitPlatform()
}
kotlin {
    jvmToolchain(17)
}

tasks.register<JavaExec>("verifyFdroidIndex") {
    group = "application"
    description = "Downloads and verifies the official F-Droid repository index"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.rustor.server.fdroid.VerifyFdroidIndexKt")
}

tasks.register<JavaExec>("importCatalog") {
    group = "application"
    description = "Imports the verified F-Droid index and publishes the RusTor catalog"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.rustor.server.fdroid.VerifyFdroidIndexKt")
    workingDir(projectDir)
    args("--publish")
}
// The server: Ktor on Postgres, db/migrations applied at startup, the pages
// built by Vite served as static files (see ../CLAUDE.md).
plugins {
    kotlin("jvm") version "2.4.20"
    kotlin("plugin.serialization") version "2.4.20"
    id("io.ktor.plugin") version "3.6.0"
}

group = "chibeve"

application {
    mainClass.set("chibeve.app.MainKt")
}

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("io.ktor:ktor-server-core")
    implementation("io.ktor:ktor-server-netty")
    implementation("io.ktor:ktor-server-content-negotiation")
    // the lobby's snapshots arrive by themselves
    implementation("io.ktor:ktor-server-websockets")
    implementation("io.ktor:ktor-server-status-pages")
    implementation("io.ktor:ktor-serialization-kotlinx-json")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    // scrypt for new hashes, Argon2 to verify (and then replace) the hashes
    // written before the move from Spring's encoder
    implementation("org.bouncycastle:bcprov-jdk18on:1.86")
    // Ktor and Hikari log through SLF4J; the app has its own logger
    // (platform/logging/Log.kt) and their chatter would only duplicate it
    implementation("org.slf4j:slf4j-nop:2.0.17")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host")
}

tasks.test {
    useJUnitPlatform()
}

// --- the version -----------------------------------------------------------------
//
// One number for the whole app, in ../VERSION, raised by every merge into
// main (scripts/bump-version.sh, checked by the CI). It reaches the server as
// a resource, chibeve/version.txt, read by AppVersion — so the jar knows what
// it is without git, which a Docker build on Render does not have.
val appVersion = rootProject.file("../VERSION").takeIf { it.exists() }?.readText()?.trim() ?: "0.0"
version = appVersion

val writeVersion by tasks.registering {
    val out = layout.buildDirectory.dir("generated/version")
    inputs.property("version", appVersion)
    outputs.dir(out)
    doLast {
        val file = out.get().file("chibeve/version.txt").asFile
        file.parentFile.mkdirs()
        file.writeText(appVersion)
    }
}
sourceSets.main.get().resources.srcDir(writeVersion)

// --- the API suite -------------------------------------------------------------
//
// A source set of its own, and a task of its own, because it needs what `test`
// must never need: Docker (a throwaway Postgres, via Testcontainers). `./gradlew
// test` stays runnable on a bare checkout; `./gradlew apiTest` is the contract:
// the real server, started by the same code main() runs, driven over HTTP.
sourceSets {
    create("apiTest") {
        compileClasspath += sourceSets.main.get().output
        runtimeClasspath += sourceSets.main.get().output
    }
}

val apiTestImplementation: Configuration by configurations.getting {
    extendsFrom(configurations.implementation.get())
}
configurations["apiTestRuntimeOnly"].extendsFrom(configurations.runtimeOnly.get())

dependencies {
    apiTestImplementation(kotlin("test-junit5"))
    apiTestImplementation("org.testcontainers:testcontainers-postgresql:2.0.5")
}

val apiTest by tasks.registering(Test::class) {
    description = "The API suite: the real server against a throwaway Postgres, over HTTP."
    group = "verification"
    testClassesDirs = sourceSets["apiTest"].output.classesDirs
    classpath = sourceSets["apiTest"].runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter(tasks.test)
    // where the migrations are: the repository root
    systemProperty("chibeve.root", rootDir.parentFile.absolutePath)
    environment("LOG_LEVEL", "warn")
}

ktor {
    fatJar {
        archiveFileName.set("chibeve.jar")
    }
}

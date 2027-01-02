package chibeve.platform.version

/**
 * What version this server is: ../VERSION at build time, packed into the jar
 * as chibeve/version.txt (see build.gradle.kts). "sviluppo" when it is not
 * there — a server started from an IDE without building is not a release.
 */
object AppVersion {
    val current: String by lazy {
        AppVersion::class.java
            .getResourceAsStream("/chibeve/version.txt")
            ?.bufferedReader()
            ?.use { it.readText().trim() }
            ?.takeIf { it.isNotEmpty() } ?: "sviluppo"
    }
}

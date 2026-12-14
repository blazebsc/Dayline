import java.io.File
import java.util.zip.GZIPInputStream
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// --- CEF natives (desktop portal login browser) -------------------------------
// The friwi natives arrive as one tar.gz inside a per-OS jar (~133 MB). They
// are extracted at packaging time into the distributable's lib/cef, and the
// launcher gets -Djava.library.path=$APPDIR/lib/cef, because System.loadLibrary
// searches the path snapshot taken at JVM start (runtime mutation is futile
// on JDK 21, verified the hard way). The natives jar itself is not shipped.
val jcefVersion = "jcef-1770317+cef-132.3.1+g144febe+chromium-132.0.6834.83"
val jcefPlatform = when {
    System.getProperty("os.name").contains("Mac") ->
        if (System.getProperty("os.arch").contains("aarch64")) "macosx-arm64" else "macosx-amd64"
    System.getProperty("os.name").contains("Windows") ->
        if (System.getProperty("os.arch").contains("aarch64")) "windows-arm64" else "windows-amd64"
    System.getProperty("os.arch").contains("aarch64") -> "linux-arm64"
    else -> "linux-amd64"
}
val cefNativesDir = layout.buildDirectory.dir("cef-natives")
val cefUnzipDir = layout.buildDirectory.dir("cef-unzip")
val nativesJar = configurations.detachedConfiguration(
    dependencies.create("me.friwi:jcef-natives-$jcefPlatform:$jcefVersion"),
).singleFile

val unzipCefNativesJar by tasks.registering(Copy::class) {
    from(zipTree(nativesJar))
    include("*.tar.gz")
    into(cefUnzipDir)
}

val extractCefNatives by tasks.registering {
    notCompatibleWithConfigurationCache("Tar extraction captures build-script refs")
    dependsOn(unzipCefNativesJar)
    doLast {
        // Minimal ustar reader (the bundle is plain files/dirs): Gradle 9's Tar
        // accessor typing and Kotlin-DSL Ant both fight this, this just works.
        val tarFile = cefUnzipDir.get().asFile.resolve("jcef-natives-$jcefPlatform-$jcefVersion.tar.gz")
        val dest = cefNativesDir.get().asFile
        dest.mkdirs()
        GZIPInputStream(tarFile.inputStream()).use { gz ->
            val header = ByteArray(512)
            fun readFully(buf: ByteArray): Int {
                var total = 0
                while (total < buf.size) {
                    val n = gz.read(buf, total, buf.size - total)
                    if (n < 0) break
                    total += n
                }
                return total
            }
            while (readFully(header) == 512) {
                val name = String(header, 0, 100, Charsets.UTF_8).trimEnd('\u0000')
                if (name.isEmpty()) break
                val size = String(header, 124, 12, Charsets.UTF_8).trim().trimEnd('\u0000').toLongOrNull(8) ?: 0L
                val type = header[156].toInt().toChar()
                val outFile = File(dest, name)
                if (type == '5') {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out ->
                        var remaining = size
                        val chunk = ByteArray(8192)
                        while (remaining > 0) {
                            val n = gz.read(chunk, 0, minOf(chunk.size.toLong(), remaining).toInt())
                            if (n < 0) break
                            out.write(chunk, 0, n)
                            remaining -= n
                        }
                    }
                    outFile.setExecutable(true)
                }
                var padLeft = ((512 - (size % 512)) % 512)
                val scratch = ByteArray(512)
                while (padLeft > 0) {
                    val n = gz.read(scratch, 0, minOf(scratch.size.toLong(), padLeft).toInt())
                    if (n < 0) break
                    padLeft -= n
                }
            }
        }
    }
}

val embedCefNatives by tasks.registering(Copy::class) {
    dependsOn(extractCefNatives)
    dependsOn("createReleaseDistributable")
    from(cefNativesDir)
    // lib/app is where $APPDIR points for the launcher config (verified from
    // the UnsatisfiedLinkError path), so natives live under it as cef/.
    into(layout.buildDirectory.dir("compose/binaries/main-release/app/Dayline/lib/app/cef"))
}

tasks.configureEach {
    if (name.startsWith("packageRelease") && !name.contains("UberJar")) {
        dependsOn(embedCefNatives)
    }
}

// Dev-run mirror of the distributable java.library.path below. The packaged
// launcher's -Djava.library.path=$APPDIR/cef leaks into the run task (Compose
// shares nativeDistributions jvmArgs with run), where $APPDIR never expands
// and CEF dies with UnsatisfiedLinkError. Swap it at execution time.
tasks.withType<JavaExec>().configureEach {
    if (name == "run") {
        dependsOn(extractCefNatives)
        doFirst {
            val exec = this as JavaExec
            exec.jvmArgs = exec.jvmArgs.filter { !it.contains("\$APPDIR") } +
                "-Djava.library.path=${cefNativesDir.get().asFile.absolutePath}"
        }
    }
}

kotlin {
    jvm()
    sourceSets {
        val jvmMain by getting
        jvmMain.dependencies {
            implementation(project(":app:shared"))
            implementation(compose.desktop.currentOs)
            // JCEF (incl. natives handling) see PortalLogin.jvm in :app:shared.
        }
    }
}

compose.desktop {
    application {
        mainClass = "org.eu.blake7.dayline.MainKt"
        nativeDistributions {
            buildTypes {
                release {
                    // No shrinking: ProGuard strips the ServiceLoader-loaded Ktor
                    // Java engine (unreachable statically), which crashes the app
                    // at launch. Desktop app size is not worth that fragility.
                    proguard {
                        isEnabled.set(false)
                    }
                }
            }
            // Each format only builds on its own OS (jpackage constraint):
            // Windows runners make Exe+Msi, macOS makes Dmg, Linux makes
            // Deb+Rpm+AppImage. Declaring all here is fine; CI invokes per-OS tasks.
            targetFormats(TargetFormat.Dmg, TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "Dayline"
            // The Ktor Java engine needs java.net.http in the packaged runtime image.
            modules("java.net.http")
            // CEF natives ship extracted under lib/cef (embedCefNatives above).
            jvmArgs += listOf("-Djava.library.path=\$APPDIR/cef")
            // CI passes -PversionName from the git tag (semver, jpackage-safe).
            // macOS jpackage additionally rejects a leading zero version
            // component ("0.3.1"), so bump it to 1.x on macOS builds only.
            val rawVersion = (project.findProperty("versionName") as String?) ?: "0.1.0"
            packageVersion = if (System.getProperty("os.name").contains("Mac")) {
                val parts = rawVersion.split(".")
                (if (parts.firstOrNull() == "0") "1" else parts.firstOrNull() ?: "1") +
                    parts.drop(1).joinToString(".", prefix = if (parts.size > 1) "." else "")
            } else {
                rawVersion
            }
            description = "Dayline - an independent frontend for school portals"
            copyright = "Copyright (c) 2026 blazebsc"
            vendor = "blazebsc"
            linux {
                iconFile = file("icons/icon.png")
            }
            windows {
                iconFile = file("../../dayline.ico")
                // .exe and .msi both: exe is the simple installer, msi suits managed fleets.
            }
            macOS {
                // No custom .icns yet (needs iconutil): jpackage default icon for v1.
                bundleID = "org.eu.blake7.dayline.desktop"
            }
        }
    }
}

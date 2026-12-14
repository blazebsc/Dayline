import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm()
    sourceSets {
        val jvmMain by getting
        jvmMain.dependencies {
            implementation(project(":app:shared"))
            implementation(compose.desktop.currentOs)
            // JavaFX WebView deps live in :app:shared jvmMain (PortalLogin actual).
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
            // Deb+AppImage. Declaring all here is fine; CI invokes per-OS tasks.
            targetFormats(TargetFormat.Dmg, TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "Dayline"
            // The Ktor Java engine needs java.net.http in the packaged runtime image.
            modules("java.net.http")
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

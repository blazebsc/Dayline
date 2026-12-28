import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    // JVM target exists for host-side unit tests.
    jvm()
    iosArm64()
    iosSimulatorArm64()
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }
    android {
        namespace = "org.eu.blake7.dayline.core"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutinesCore)
            api(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serializationJson)
            api(libs.ktor.clientCore)
            api(libs.ktor.http)
        }
        androidMain.dependencies {
            implementation(libs.ktor.clientAndroid)
        }
        iosMain.dependencies {
            implementation(libs.ktor.clientDarwin)
            implementation(libs.multiplatform.settings)
        }
        jvmMain.dependencies {
            // Desktop/tests engine: without it HttpClient{} finds no engine and
            // crashes at AppModel init (found by launching the desktop build).
            // Release packaging keeps it only with desktop ProGuard shrinking
            // disabled (see app/desktopApp/build.gradle.kts).
            implementation(libs.ktor.clientJava)
            // Swing Main dispatcher: without it Dispatchers.Main is missing on
            // JVM and every AppModel launch (first: probeSchool) crashes.
            implementation(libs.kotlinx.coroutinesSwing)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutinesTest)
            implementation(libs.ktor.clientCore)
            implementation(libs.ktor.clientMock)
        }
    }
}

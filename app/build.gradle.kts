// [v1.1.0-r9] build(app): configure SDK 36, NDK r30 (30.0.16248370), CMake 4.4.0 (C++23), Kotlin 2.4.21 compilerOptions, signingConfigs, and dynamic SemVer
// SPDX-License-Identifier: GPL-3.0-only

import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.isFile) {
        versionPropsFile.inputStream().use { load(it) }
    }
}

val semverMajor = versionProps.getProperty("VERSION_MAJOR", "1").toInt()
val semverMinor = versionProps.getProperty("VERSION_MINOR", "1").toInt()
val semverPatch = versionProps.getProperty("VERSION_PATCH", "0").toInt()
val buildRevision = versionProps.getProperty("VERSION_REVISION", "9").toInt()
val semverFull = versionProps.getProperty("VERSION_NAME", "v${semverMajor}.${semverMinor}.${semverPatch}-r${buildRevision}")

android {
    namespace = "dsp.hazy.fx"
    compileSdk = 36
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "dsp.hazy.fx"
        minSdk = 31
        targetSdk = 36
        versionCode = buildRevision
        versionName = semverFull

        buildConfigField("String", "SEMVER_FULL", "\"$semverFull\"")
        buildConfigField("int", "SEMVER_MAJOR", "$semverMajor")
        buildConfigField("int", "SEMVER_MINOR", "$semverMinor")
        buildConfigField("int", "SEMVER_PATCH", "$semverPatch")
        buildConfigField("int", "BUILD_REVISION", "$buildRevision")

        externalNativeBuild {
            cmake {
                cppFlags("-std=c++23 -O3 -ffast-math -Wall -Wextra")
                arguments(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                    "-DHAZYFX_VERSION_STRING=\"$semverFull\"",
                    "-DHAZYFX_REVISION=$buildRevision"
                )
            }
        }

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        getByName("debug") {
            val debugKeystore = file("debug.keystore")
            if (debugKeystore.exists()) {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            val releaseKeystore = file("release.keystore")
            val debugKeystore = file("debug.keystore")
            if (releaseKeystore.exists()) {
                storeFile = releaseKeystore
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "android"
            } else if (debugKeystore.exists()) {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    sourceSets {
        getByName("main") {
            kotlin.srcDirs("src/main/kotlin")
        }
        getByName("test") {
            kotlin.srcDirs("src/test/kotlin")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        aidl = false
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.4.0"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.rikka.shizuku.api)
    implementation(libs.rikka.shizuku.provider)
    testImplementation(libs.junit)
}

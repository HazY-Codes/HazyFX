// [v1.3.0-r19] build(app): configure dsp.hazy.fx with SDK 36, JDK 21 LTS, NDK r30, CMake 4.4.5, and aidl=false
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
    if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
    }
}
val hazyVersionName = versionProps.getProperty("VERSION_NAME", "v1.3.0-r19")
val hazyVersionCode = versionProps.getProperty("VERSION_CODE", "19").toIntOrNull() ?: 19
val hazyRevision = versionProps.getProperty("VERSION_REVISION", "19").toIntOrNull() ?: 19

android {
    namespace = "dsp.hazy.fx"
    compileSdk = libs.versions.compileSdk.get().toInt()
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        applicationId = "dsp.hazy.fx"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = hazyVersionCode
        versionName = hazyVersionName

        buildConfigField("String", "HAZYFX_SEMVER", "\"$hazyVersionName\"")
        buildConfigField("int", "HAZYFX_REVISION", "$hazyRevision")

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                    "-DCMAKE_EXPORT_COMPILE_COMMANDS=ON",
                    "-DHAZYFX_REVISION=$hazyRevision"
                )
            }
        }

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        getByName("debug") {
            val ks = file("debug.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            // A release APK must never be signed with the debug keystore. The keystore and its
            // env credentials are only demanded when a release task is actually requested, so
            // debug/test/lint builds keep working without them.
            val buildRelease = gradle.startParameter.taskNames.any { it.contains("elease") }
            if (buildRelease) {
                val relKs = file("release.keystore")
                storeFile = relKs
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                    ?: error("KEYSTORE_PASSWORD is required to sign the release build (app/release.keystore)")
                keyAlias = System.getenv("KEY_ALIAS")
                    ?: error("KEY_ALIAS is required to sign the release build (app/release.keystore)")
                keyPassword = System.getenv("KEY_PASSWORD")
                    ?: error("KEY_PASSWORD is required to sign the release build (app/release.keystore)")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        aidl = false
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add("src/main/kotlin")
        }
        getByName("test") {
            kotlin.directories.add("src/test/kotlin")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = libs.versions.cmake.get()
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain((project.findProperty("hazyfx.jdk") as String? ?: libs.versions.jdk.get()).toInt())
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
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
    implementation(libs.androidx.lifecycle.runtime.compose)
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

// [v1.0.0-r7] build(app): add debug/release keystore signingConfigs, buildTypes, and lint CI resilience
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

fun resolveGitRevisionCount(): Int = try {
    val process = ProcessBuilder("git", "rev-list", "--count", "HEAD")
        .directory(rootProject.projectDir)
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().readText().trim()
    process.waitFor()
    output.toIntOrNull() ?: 0
} catch (_: Throwable) {
    0
}

val semverMajor: Int = versionProps.getProperty("majorVersion", "1").toIntOrNull() ?: 1
val semverMinor: Int = versionProps.getProperty("minorVersion", "0").toIntOrNull() ?: 0
val semverPatch: Int = versionProps.getProperty("patchVersion", "0").toIntOrNull() ?: 0
val propBaseRevision: Int = versionProps.getProperty("baseRevision", "5").toIntOrNull() ?: 5
val gitRevisionCount: Int = resolveGitRevisionCount()
val effectiveBaseRevision: Int = maxOf(propBaseRevision, gitRevisionCount)

val appVersionCode: Int = when {
    project.hasProperty("versionCode") -> project.property("versionCode").toString().toIntOrNull() ?: effectiveBaseRevision
    System.getenv("REVISION") != null -> System.getenv("REVISION").toIntOrNull() ?: effectiveBaseRevision
    else -> effectiveBaseRevision
}

val actualSemVer: String = when {
    project.hasProperty("actualVersion") -> project.property("actualVersion").toString().removePrefix("v")
    System.getenv("ACTUAL_VERSION") != null -> System.getenv("ACTUAL_VERSION").removePrefix("v")
    else -> "$semverMajor.$semverMinor.$semverPatch"
}

val appVersionName: String = when {
    project.hasProperty("versionName") -> project.property("versionName").toString()
    System.getenv("VERSION_NAME") != null -> System.getenv("VERSION_NAME")
    else -> "v$actualSemVer-r$appVersionCode"
}

android {
    namespace = "dsp.hazy.fx"
    compileSdk = 36
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "dsp.hazy.fx"
        minSdk = 31
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "SEMVER_FULL", "\"$appVersionName\"")
        buildConfigField("int", "SEMVER_MAJOR", "$semverMajor")
        buildConfigField("int", "SEMVER_MINOR", "$semverMinor")
        buildConfigField("int", "SEMVER_PATCH", "$semverPatch")
        buildConfigField("int", "BUILD_REVISION", "$appVersionCode")

        externalNativeBuild {
            cmake {
                cppFlags("-std=c++23 -O3 -ffast-math -Wall -Wextra")
                arguments(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                    "-DHAZYFX_VERSION_STRING=$appVersionName",
                    "-DHAZYFX_REVISION=$appVersionCode"
                )
            }
        }

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        getByName("debug") {
            val ksFile = rootProject.file("app/debug.keystore")
            if (!ksFile.exists() || ksFile.length() == 0L) {
                try {
                    ksFile.parentFile?.mkdirs()
                    val p = ProcessBuilder(
                        "keytool", "-genkeypair", "-v", "-keystore", ksFile.absolutePath,
                        "-alias", "androiddebugkey", "-keyalg", "RSA", "-keysize", "2048",
                        "-validity", "10000", "-storepass", "android", "-keypass", "android",
                        "-dname", "CN=Android Debug,O=Android,C=US"
                    ).start()
                    p.waitFor()
                } catch (_: Exception) {
                }
            }
            if (ksFile.exists() && ksFile.length() > 0L) {
                storeFile = ksFile
            }
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "android"
            keyAlias = System.getenv("KEY_ALIAS") ?: "androiddebugkey"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "android"
        }
        create("release") {
            val relKsFile = rootProject.file("app/release.keystore")
            val dbgKsFile = rootProject.file("app/debug.keystore")
            storeFile = when {
                relKsFile.exists() && relKsFile.length() > 0L -> relKsFile
                dbgKsFile.exists() && dbgKsFile.length() > 0L -> dbgKsFile
                else -> null
            }
            storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                ?: System.getenv("KEYSTORE_PASSWORD")
                ?: "android"
            keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                ?: System.getenv("KEY_ALIAS")
                ?: "androiddebugkey"
            keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                ?: System.getenv("KEY_PASSWORD")
                ?: "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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

    sourceSets {
        getByName("main") {
            java.directories.clear()
            java.directories.add("src/main/kotlin")
        }
        getByName("test") {
            java.directories.clear()
            java.directories.add("src/test/kotlin")
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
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

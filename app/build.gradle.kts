// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Application Module Build Script [v1.1.0-r12]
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
val hazyVersionName = versionProps.getProperty("VERSION_NAME", "v1.1.0-r12")
val hazyVersionCode = versionProps.getProperty("VERSION_CODE", "12").toIntOrNull() ?: 12
val hazyRevision = versionProps.getProperty("VERSION_REVISION", "12").toIntOrNull() ?: 12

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

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                    "-DCMAKE_EXPORT_COMPILE_COMMANDS=ON",
                    "-DHAZYFX_VERSION_STRING=\"$hazyVersionName\"",
                    "-DHAZYFX_REVISION=$hazyRevision"
                )
            }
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
            val relKs = file("release.keystore")
            val dbgKs = file("debug.keystore")
            storeFile = if (relKs.exists()) relKs else dbgKs
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "android"
            keyAlias = System.getenv("KEY_ALIAS") ?: "androiddebugkey"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "android"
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

    compileOptions {
        val bytecodeVersion = JavaVersion.toVersion(libs.versions.jvmTarget.get())
        sourceCompatibility = bytecodeVersion
        targetCompatibility = bytecodeVersion
    }

    kotlin {
        jvmToolchain(libs.versions.jdk.get().toInt())
        compilerOptions {
            jvmTarget.set(JvmTarget.fromTarget(libs.versions.jvmTarget.get()))
            freeCompilerArgs.add("-Xjdk-release=${libs.versions.jvmTarget.get()}")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = false
    }

    sourceSets {
        getByName("main") {
            kotlin.srcDirs("src/main/kotlin")
            assets.srcDirs("src/main/assets")
        }
        getByName("test") {
            kotlin.srcDirs("src/test/kotlin")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = libs.versions.cmake.get()
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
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
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    testImplementation(libs.junit)
}

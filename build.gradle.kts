// [v1.1.0-r9] build(root): configure top-level Gradle 9.8.2 / AGP 9.5.0 / Kotlin 2.4.21 plugins for HazyFX (dsp.hazy.fx)
// SPDX-License-Identifier: GPL-3.0-only

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

// [v1.3.0-r19] build(root): configure top-level Gradle plugins for HazyFX (dsp.hazy.fx)
// SPDX-License-Identifier: GPL-3.0-only

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

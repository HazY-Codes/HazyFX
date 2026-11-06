// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Root Build Configuration [v1.1.0-r12]
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

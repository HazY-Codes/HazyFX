# SPDX-License-Identifier: GPL-3.0-only
# HazyFX (dsp.hazy.fx) R8 & ProGuard Rules [v1.1.0-r12]
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class dsp.hazy.fx.dsp.NativeBiquadBridge { *; }
-keep class dsp.hazy.fx.model.** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

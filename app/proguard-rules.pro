# [v1.1.0-r9] build(proguard): keep JNI NativeBiquadBridge symbols and Shizuku binder classes
# SPDX-License-Identifier: GPL-3.0-only
-keepclasseswithmembernames class dsp.hazy.fx.dsp.NativeBiquadBridge {
    native <methods>;
}
-keep class rikka.shizuku.** { *; }

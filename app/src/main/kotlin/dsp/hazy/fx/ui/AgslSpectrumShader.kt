// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) AGSL Hardware-Accelerated OLED Visualizer Shader & Asset Uniform Loader [v1.2.0-r14]
package dsp.hazy.fx.ui

import android.content.Context
import android.os.Build

object AgslSpectrumShader {
    const val SHADER_UNIFORMS_ASSET_PATH = "agents/02_Prompts/agsl_visualizer_shader_uniforms.json"

    const val AGSL_SOURCE = """
        uniform float2 uResolution;
        uniform float uPreampDb;
        uniform float uLimiterReductionDb;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            float horizonDist = abs(uv.y - 0.5);
            float cyanGlow = exp(-horizonDist * 18.0) * 0.22;
            float violetAura = exp(-abs(uv.y - 0.65) * 8.0) * 0.16;
            float limiterAmber = clamp(uLimiterReductionDb / 12.0, 0.0, 1.0) * exp(-uv.y * 10.0) * 0.35;

            half3 col = half3(0.0);
            col += half3(0.0, 0.898, 1.0) * half(cyanGlow);
            col += half3(0.702, 0.533, 1.0) * half(violetAura);
            col += half3(1.0, 0.792, 0.157) * half(limiterAmber);
            return half4(col, 1.0);
        }
    """

    fun isAgslSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun readShaderUniformsAssetJson(context: Context): String =
        runCatching {
            context.assets.open(SHADER_UNIFORMS_ASSET_PATH).bufferedReader().use { it.readText() }
        }.getOrDefault("{}")
}

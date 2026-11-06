// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) BroadcastReceiver for AudioEffect Session Lifecycle [v1.2.0-r15]
package dsp.hazy.fx.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.core.content.ContextCompat

class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
        val pkgName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME).orEmpty()

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                if (sessionId >= 0) {
                    val serviceIntent = Intent(context, HazyFxForegroundService::class.java).apply {
                        this.action = HazyFxForegroundService.ACTION_ATTACH_SESSION
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, pkgName)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                if (sessionId >= 0) {
                    val serviceIntent = Intent(context, HazyFxForegroundService::class.java).apply {
                        this.action = HazyFxForegroundService.ACTION_DETACH_SESSION
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    }
                    context.startService(serviceIntent)
                }
            }
        }
    }
}

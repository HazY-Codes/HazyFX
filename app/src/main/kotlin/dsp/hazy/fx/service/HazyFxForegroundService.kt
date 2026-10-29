// [v1.1.0-r9] feat(service): wire SpectrumTelemetryEngine session capture into HazyFxForegroundService
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Binder
import android.os.IBinder
import dsp.hazy.fx.dsp.EngineTelemetryResult
import dsp.hazy.fx.dsp.HazyFxDspEngine
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.dsp.Tier1DynamicsProcessingEngine
import dsp.hazy.fx.dsp.Tier2ShizukuCaptureEngine
import dsp.hazy.fx.dsp.Tier3RootSoundFxEngine
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.SpectrumTelemetryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class HazyFxForegroundService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): HazyFxForegroundService = this@HazyFxForegroundService
    }

    private val binder = LocalBinder()
    private val tier1Engine = Tier1DynamicsProcessingEngine()
    private val tier2Engine = Tier2ShizukuCaptureEngine(tier1Engine)
    private val tier3Engine = Tier3RootSoundFxEngine(tier1Engine)

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private val _spectrumTelemetry = MutableStateFlow(
        SpectrumTelemetryEngine.synthesizeAnalyticalSpectrum(_state.value)
    )
    val spectrumTelemetry: StateFlow<SpectrumTelemetryState> = _spectrumTelemetry.asStateFlow()

    private val spectrumEngine = SpectrumTelemetryEngine { updatedTelemetry ->
        _spectrumTelemetry.value = updatedTelemetry
    }

    companion object {
        private const val CHANNEL_ID = "hazyfx_dsp_engine_channel"
        private const val NOTIFICATION_ID = 31401
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildForegroundNotification(_state.value))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val sessionId = intent?.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) ?: -1
        val packageName = intent?.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "System Media Output"

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                if (sessionId > 0) {
                    _state.update { current ->
                        current.copy(
                            activeSessions = current.activeSessions + sessionId,
                            lastActivePackage = packageName
                        )
                    }
                    resolveEngine(_state.value.activeTier).attachSession(sessionId, packageName, _state.value)
                    spectrumEngine.attachToSession(sessionId, _state.value)
                }
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                if (sessionId > 0) {
                    resolveEngine(_state.value.activeTier).detachSession(sessionId)
                    _state.update { current ->
                        current.copy(activeSessions = current.activeSessions - sessionId)
                    }
                    val remainingSession = _state.value.activeSessions.firstOrNull() ?: -1
                    spectrumEngine.attachToSession(remainingSession, _state.value)
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    fun updateEqualizerState(newState: EqualizerState): EngineTelemetryResult {
        _state.value = newState
        spectrumEngine.onStateChanged(newState)
        return resolveEngine(newState.activeTier).applyState(newState)
    }

    override fun onDestroy() {
        spectrumEngine.releaseVisualizer()
        tier1Engine.releaseAll()
        tier2Engine.releaseAll()
        tier3Engine.releaseAll()
        super.onDestroy()
    }

    private fun resolveEngine(tier: DspProcessingTier): HazyFxDspEngine = when (tier) {
        DspProcessingTier.TIER_1_DYNAMICS_PROCESSING -> tier1Engine
        DspProcessingTier.TIER_2_SHIZUKU_CAPTURE -> tier2Engine
        DspProcessingTier.TIER_3_ROOT_SOUNDFX -> tier3Engine
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "HazyFX Audio DSP Engine",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Maintains active system-wide equalizer & DynamicsProcessing hooks"
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(currentState: EqualizerState): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("HazyFX ${currentState.semanticVersion} (${currentState.activeTier.title})")
            .setContentText("Preset: ${currentState.activePresetName} • Sessions: ${currentState.activeSessions.size}")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .build()
}

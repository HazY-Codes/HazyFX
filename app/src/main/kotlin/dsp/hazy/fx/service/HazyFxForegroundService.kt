// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Foreground Audio DSP & Per-Device Output Routing Service [v1.1.0-r12]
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
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.dsp.Tier1DynamicsProcessingEngine
import dsp.hazy.fx.dsp.Tier2ShizukuCaptureEngine
import dsp.hazy.fx.dsp.Tier3RootSoundFxEngine
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState

class HazyFxForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "hazyfx_dsp_session_channel"
        const val NOTIFICATION_ID = 3140
        const val ACTION_ATTACH_SESSION = "dsp.hazy.fx.action.ATTACH_SESSION"
        const val ACTION_DETACH_SESSION = "dsp.hazy.fx.action.DETACH_SESSION"
    }

    inner class LocalBinder : Binder() {
        fun getService(): HazyFxForegroundService = this@HazyFxForegroundService
    }

    private val binder = LocalBinder()
    private val tier1Engine = Tier1DynamicsProcessingEngine()
    private val tier2Engine = Tier2ShizukuCaptureEngine(tier1Engine)
    private val tier3Engine = Tier3RootSoundFxEngine(tier1Engine)
    val spectrumEngine = SpectrumTelemetryEngine()
    private var outputRouter: AudioOutputDeviceRouter? = null
    private var routeListener: ((ResolvedOutputRoute) -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("HazyFX DSP Engine Ready [v1.1.0-r12]"))
        outputRouter = AudioOutputDeviceRouter(this) { resolvedRoute ->
            routeListener?.invoke(resolvedRoute)
        }.also { it.start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val sessionId = intent?.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) ?: -1
        when (intent?.action) {
            ACTION_ATTACH_SESSION -> if (sessionId >= 0) tier1Engine.attachSession(sessionId)
            ACTION_DETACH_SESSION -> if (sessionId >= 0) tier1Engine.detachSession(sessionId)
        }
        return START_STICKY
    }

    fun setOnOutputRouteChangedListener(listener: (ResolvedOutputRoute) -> Unit) {
        routeListener = listener
        outputRouter?.refreshActiveRoute()
    }

    fun syncDspState(state: EqualizerState): EngineTelemetryResult {
        val engine = when (state.activeTier) {
            DspProcessingTier.TIER_1_DYNAMICS_PROCESSING -> tier1Engine
            DspProcessingTier.TIER_2_SHIZUKU_CAPTURE -> tier2Engine
            DspProcessingTier.TIER_3_ROOT_SOUNDFX -> tier3Engine
        }
        return engine.applyState(state)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        outputRouter?.stop()
        spectrumEngine.release()
        tier1Engine.releaseAll()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "HazyFX Audio DSP Session",
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(contentText: String): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("HazyFX Equalizer & MBC")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .build()
}

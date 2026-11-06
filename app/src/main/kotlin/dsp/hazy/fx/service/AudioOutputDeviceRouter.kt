// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Event-Driven AudioDeviceCallback Hardware Output Router [v1.2.0-r15]
package dsp.hazy.fx.service

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import dsp.hazy.fx.model.AudioOutputRouteType

data class ResolvedOutputRoute(
    val routeType: AudioOutputRouteType,
    val deviceName: String
)

class AudioOutputDeviceRouter(
    context: Context,
    private val onRouteChanged: (ResolvedOutputRoute) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var registered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveRoute()
        }
    }

    fun start() {
        if (registered) return
        audioManager?.registerAudioDeviceCallback(deviceCallback, mainHandler)
        registered = true
        refreshActiveRoute()
    }

    fun stop() {
        if (!registered) return
        audioManager?.unregisterAudioDeviceCallback(deviceCallback)
        registered = false
    }

    fun refreshActiveRoute() {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
        val candidates = devices.map { info ->
            ResolvedOutputRoute(
                routeType = classifyDeviceType(info.type),
                deviceName = info.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: classifyDeviceType(info.type).displayName
            )
        }
        onRouteChanged(selectHighestPriorityRoute(candidates))
    }

    companion object {
        fun classifyDeviceType(androidDeviceType: Int): AudioOutputRouteType = when (androidDeviceType) {
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> AudioOutputRouteType.USB_DAC

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> AudioOutputRouteType.WIRED_HEADSET

            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputRouteType.BLE_AUDIO

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> AudioOutputRouteType.BLUETOOTH_A2DP

            else -> AudioOutputRouteType.BUILTIN_SPEAKER
        }

        fun selectHighestPriorityRoute(routes: List<ResolvedOutputRoute>): ResolvedOutputRoute =
            routes.maxByOrNull { it.routeType.priority }
                ?: ResolvedOutputRoute(AudioOutputRouteType.BUILTIN_SPEAKER, "Built-In Stereo Speaker")
    }
}

// [v1.1.0-r11] feat(service): add AudioOutputDeviceRouter with AudioDeviceCallback per-route profile switching
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.service

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import dsp.hazy.fx.model.AudioOutputDeviceState
import dsp.hazy.fx.model.AudioOutputRouteType
import dsp.hazy.fx.model.AutoEqPresetRepository
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.MbcConfig
import dsp.hazy.fx.model.RouteProfileBinding

class AudioOutputDeviceRouter(
    private val context: Context,
    private val onActiveDeviceChanged: (AudioOutputDeviceState) -> Unit
) {

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveOutputDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveOutputDevice()
        }
    }

    fun startRoutingMonitor() {
        val manager = audioManager ?: return
        if (!isRegistered) {
            manager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            isRegistered = true
        }
        refreshActiveOutputDevice()
    }

    fun stopRoutingMonitor() {
        val manager = audioManager ?: return
        if (isRegistered) {
            try {
                manager.unregisterAudioDeviceCallback(deviceCallback)
            } catch (_: Throwable) {
                // Safe no-op if already unregistered
            }
            isRegistered = false
        }
    }

    fun refreshActiveOutputDevice() {
        val manager = audioManager ?: return
        val outputDevices = try {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } catch (_: Throwable) {
            emptyArray()
        }

        val mappedCandidates = outputDevices.mapNotNull { info ->
            val route = classifyAndroidDeviceType(info.type) ?: return@mapNotNull null
            val rawName = info.productName?.toString()?.trim().orEmpty()
            AudioOutputDeviceState(
                routeType = route,
                productName = if (rawName.isNotEmpty()) rawName else route.displayTitle,
                androidDeviceType = info.type,
                isExternalSink = route != AudioOutputRouteType.BUILTIN_SPEAKER
            )
        }

        val resolved = selectPrimaryOutputDevice(mappedCandidates)
        onActiveDeviceChanged(resolved)
    }

    companion object {
        // Standard Android AudioDeviceInfo integer constants for deterministic host JVM testing
        const val TYPE_BUILTIN_SPEAKER = 2
        const val TYPE_WIRED_HEADSET = 3
        const val TYPE_WIRED_HEADPHONES = 4
        const val TYPE_LINE_ANALOG = 5
        const val TYPE_LINE_DIGITAL = 6
        const val TYPE_BLUETOOTH_A2DP = 8
        const val TYPE_USB_DEVICE = 11
        const val TYPE_USB_ACCESSORY = 12
        const val TYPE_USB_HEADSET = 22
        const val TYPE_HEARING_AID = 23
        const val TYPE_BLE_HEADSET = 26
        const val TYPE_BLE_SPEAKER = 27
        const val TYPE_BLE_BROADCAST = 30

        /**
         * Pure-function mapping from Android [AudioDeviceInfo] integer type to [AudioOutputRouteType].
         * Returns `null` for non-media telephony/telephony-only sinks so they never hijack media EQ routing.
         */
        fun classifyAndroidDeviceType(androidDeviceType: Int): AudioOutputRouteType? =
            when (androidDeviceType) {
                TYPE_USB_HEADSET, TYPE_USB_DEVICE, TYPE_USB_ACCESSORY ->
                    AudioOutputRouteType.USB_DAC
                TYPE_WIRED_HEADSET, TYPE_WIRED_HEADPHONES, TYPE_LINE_ANALOG, TYPE_LINE_DIGITAL ->
                    AudioOutputRouteType.WIRED_HEADSET
                TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER, TYPE_BLE_BROADCAST, TYPE_HEARING_AID ->
                    AudioOutputRouteType.BLE_AUDIO
                TYPE_BLUETOOTH_A2DP ->
                    AudioOutputRouteType.BLUETOOTH_A2DP
                TYPE_BUILTIN_SPEAKER ->
                    AudioOutputRouteType.BUILTIN_SPEAKER
                else -> null
            }

        /**
         * Selects the highest-priority active output route (`USB_DAC` > `WIRED_HEADSET` > `BLE_AUDIO` > `BLUETOOTH_A2DP` > `BUILTIN_SPEAKER`).
         */
        fun selectPrimaryOutputDevice(candidates: List<AudioOutputDeviceState>): AudioOutputDeviceState {
            if (candidates.isEmpty()) {
                return AudioOutputDeviceState(
                    routeType = AudioOutputRouteType.BUILTIN_SPEAKER,
                    productName = "System Stereo Speaker",
                    androidDeviceType = TYPE_BUILTIN_SPEAKER,
                    isExternalSink = false
                )
            }
            return candidates.maxByOrNull { it.routeType.priority }!!
        }

        /**
         * Applies the bound [RouteProfileBinding] for [newDevice] onto [currentState] when
         * `autoRouteSwitchingEnabled == true`, or updates `activeOutputDevice` metadata only when disabled.
         */
        fun applyDeviceRouteTransition(
            currentState: EqualizerState,
            newDevice: AudioOutputDeviceState
        ): EqualizerState {
            val activeBindings = currentState.routeBindings.ifEmpty {
                AutoEqPresetRepository.buildDefaultRouteBindings()
            }
            if (!currentState.autoRouteSwitchingEnabled) {
                return currentState.copy(
                    activeOutputDevice = newDevice,
                    routeBindings = activeBindings
                )
            }

            val binding = activeBindings[newDevice.routeType]
                ?: AutoEqPresetRepository.buildDefaultRouteBindings().getValue(newDevice.routeType)
            val mbcPreset = MbcConfig.BUILTIN_MBC_PRESETS.firstOrNull {
                it.id == binding.mbcPresetId
            } ?: MbcConfig.BUILTIN_MBC_PRESETS.first()

            return currentState.copy(
                activeOutputDevice = newDevice,
                routeBindings = activeBindings,
                preampDb = binding.preampDb,
                bands = binding.bands,
                activePresetName = binding.presetName,
                activeAutoEqProfileId = binding.autoEqProfileId,
                mbc = currentState.mbc.copy(
                    unityBypass = mbcPreset.unityBypass,
                    activeMbcPresetName = mbcPreset.name,
                    bands = mbcPreset.bands
                )
            )
        }
    }
}

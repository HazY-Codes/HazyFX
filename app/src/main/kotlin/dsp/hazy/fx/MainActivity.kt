// [v1.1.0-r9] feat(app): bind live SpectrumTelemetryState and visualizer toggle in MainActivity
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.service.HazyFxForegroundService
import dsp.hazy.fx.ui.EqualizerScreen
import dsp.hazy.fx.ui.EqualizerViewModel
import dsp.hazy.fx.ui.HazyFxTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: EqualizerViewModel by viewModels()
    private var dspService: HazyFxForegroundService? = null
    private var serviceBound = false
    private var telemetryCollectionJob: Job? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? HazyFxForegroundService.LocalBinder ?: return
            val boundService = binder.getService()
            dspService = boundService
            serviceBound = true
            boundService.updateEqualizerState(viewModel.uiState.value)

            telemetryCollectionJob?.cancel()
            telemetryCollectionJob = lifecycleScope.launch {
                boundService.spectrumTelemetry.collect { telemetry ->
                    viewModel.onServiceSpectrumTelemetry(telemetry)
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            telemetryCollectionJob?.cancel()
            telemetryCollectionJob = null
            dspService = null
            serviceBound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val serviceIntent = Intent(this, HazyFxForegroundService::class.java)
        startForegroundService(serviceIntent)
        bindService(serviceIntent, connection, Context.BIND_AUTO_CREATE)

        setContent {
            HazyFxTheme {
                val state by viewModel.uiState.collectAsState()
                val curve by viewModel.magnitudeCurveDb.collectAsState()
                val spectrum by viewModel.spectrumTelemetry.collectAsState()

                EqualizerScreen(
                    state = state,
                    magnitudeCurveDb = curve,
                    spectrumTelemetry = spectrum,
                    onToggleMaster = { enabled ->
                        viewModel.setMasterEnabled(enabled)
                        syncToService()
                    },
                    onToggleVisualizer = { enabled ->
                        viewModel.setVisualizerEnabled(enabled)
                        syncToService()
                    },
                    onSelectTier = { tier ->
                        viewModel.selectProcessingTier(tier)
                        syncToService()
                    },
                    onPreampChanged = { preamp ->
                        viewModel.updatePreampDb(preamp)
                        syncToService()
                    },
                    onBandGainChanged = { idx, gain ->
                        viewModel.updateBandGain(idx, gain)
                        syncToService()
                    },
                    onLimiterToggled = { enabled ->
                        viewModel.updateLimiterEnabled(enabled)
                        syncToService()
                    },
                    onSelectPresetIndex = { presetIdx ->
                        EqualizerState.BUILTIN_PRESETS.getOrNull(presetIdx)?.let { preset ->
                            viewModel.applyPreset(preset)
                            syncToService()
                        }
                    }
                )
            }
        }
    }

    private fun syncToService() {
        dspService?.updateEqualizerState(viewModel.uiState.value)
    }

    override fun onDestroy() {
        telemetryCollectionJob?.cancel()
        if (serviceBound) {
            unbindService(connection)
            serviceBound = false
        }
        super.onDestroy()
    }
}

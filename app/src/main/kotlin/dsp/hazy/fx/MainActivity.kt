// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Main Activity Hosting OLED Equalizer UI & Foreground Service Binding [v1.3.0-r19]
package dsp.hazy.fx

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dsp.hazy.fx.service.HazyFxForegroundService
import dsp.hazy.fx.ui.EqualizerScreen
import dsp.hazy.fx.ui.EqualizerViewModel
import dsp.hazy.fx.ui.HazyFxTheme

class MainActivity : ComponentActivity() {

    private val viewModel: EqualizerViewModel by viewModels()
    private var dspService: HazyFxForegroundService? = null
    private var serviceBound: Boolean = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? HazyFxForegroundService.LocalBinder ?: return
            val s = binder.getService()
            dspService = s
            serviceBound = true
            s.setOnOutputRouteChangedListener { resolvedRoute ->
                viewModel.onHardwareOutputRouteChanged(resolvedRoute)
            }
            s.syncDspState(viewModel.state.value)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            dspService = null
            serviceBound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val serviceIntent = Intent(this, HazyFxForegroundService::class.java)
        bindService(serviceIntent, connection, Context.BIND_AUTO_CREATE)

        setContent {
            HazyFxTheme {
                val uiState by viewModel.state.collectAsStateWithLifecycle()

                LaunchedEffect(uiState) {
                    dspService?.syncDspState(uiState)
                }

                DisposableEffect(Unit) {
                    onDispose {
                        dspService?.spectrumEngine?.release()
                    }
                }

                EqualizerScreen(
                    state = uiState,
                    onToggleMaster = viewModel::setMasterEnabled,
                    onSelectTier = viewModel::selectProcessingTier,
                    onPreampChanged = viewModel::setPreampDb,
                    onBandGainChanged = viewModel::updateBandGain,
                    onToggleMbcEnabled = viewModel::setMbcEnabled,
                    onToggleMbcUnityBypass = viewModel::setMbcUnityBypass,
                    onSelectMbcPreset = viewModel::selectMbcPreset,
                    onUpdateMbcBand = viewModel::updateMbcBand,
                    onToggleAutoRoute = viewModel::setAutoRouteEnabled,
                    onSelectOutputRoute = viewModel::onHardwareOutputRouteChanged,
                    onSearchAutoEq = viewModel::updateAutoEqSearch,
                    onApplyPreset = viewModel::applyPreset,
                    onToggleBs2b = viewModel::setBs2bEnabled,
                    onSelectBs2bProfile = viewModel::selectBs2bProfile,
                    onToggleConvolver = viewModel::setConvolverEnabled,
                    onSelectConvolverIr = viewModel::selectConvolverIrPreset,
                    onConvolverWetMixChanged = viewModel::setConvolverWetMix,
                    onToggleDynamicBass = viewModel::setDynamicBassEnabled,
                    onSelectDynamicBassMode = viewModel::selectDynamicBassMode,
                    onDynamicBassGainChanged = viewModel::setDynamicBassGainDb,
                    onToggleClarity = viewModel::setClarityEnabled,
                    onSelectClarityMode = viewModel::selectClarityMode,
                    onClarityGainChanged = viewModel::setClarityGainDb
                )
            }
        }
    }

    override fun onDestroy() {
        if (serviceBound) {
            unbindService(connection)
            serviceBound = false
        }
        super.onDestroy()
    }
}

package com.tomasrepcik.sensorbox.recording.active

import android.hardware.Sensor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.tomasrepcik.sensorbox.R
import com.tomasrepcik.sensorbox.navigation.FullScreen
import com.tomasrepcik.sensorbox.navigation.MainRoute
import com.tomasrepcik.sensorbox.recording.session.RecordingSessionState
import com.tomasrepcik.sensorbox.recording.station.StationScreen

@Composable
fun ActiveRecordingRoot(onNavigate: (NavKey) -> Unit, viewModel: ActiveRecordingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ActiveRecordingEffect.RecordingStopped -> onNavigate(MainRoute.RECORD)
            }
        }
    }
    val session = state.session as? RecordingSessionState.Running
    val canShowStation = session?.sensorIds?.contains(Sensor.TYPE_ACCELEROMETER) == true
    var station by rememberSaveable(session?.sessionId) { mutableStateOf(canShowStation) }
    FullScreen { modifier ->
        if (station && canShowStation) {
            StationScreen(state, viewModel::accept, onExit = { station = false }, modifier = modifier)
        } else {
            ActiveRecordingScreen(state, viewModel::accept, modifier) {
                if (canShowStation) {
                    TextButton(onClick = { station = true }) { Text(stringResource(R.string.seismic_station_enter)) }
                }
            }
        }
    }
}

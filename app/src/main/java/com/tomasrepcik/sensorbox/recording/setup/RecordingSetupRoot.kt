package com.tomasrepcik.sensorbox.recording.setup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tomasrepcik.sensorbox.navigation.FullScreen
import com.tomasrepcik.sensorbox.platform.rememberPermissionRequest
import com.tomasrepcik.sensorbox.platform.rememberRecordingArchivePicker
import com.tomasrepcik.sensorbox.recording.RecordingDraft
import com.tomasrepcik.sensorbox.recording.setup.seismic.SeismicAudioPicker
import com.tomasrepcik.sensorbox.recording.setup.seismic.rememberSeismicAudioPicker

@Composable
fun RecordingSetupRoot(
    draft: RecordingDraft,
    onBack: () -> Unit,
    viewModel: RecordingSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    val alarmAudio = remember(context) { SeismicAudioPicker(context, viewModel::accept, viewModel::reportFailure) }
    val chooseSeismicAudio = rememberSeismicAudioPicker(alarmAudio)
    val pickRecordingArchive = rememberRecordingArchivePicker(
        onResult = viewModel::handleRecordingArchiveResult,
        onFailure = viewModel::reportFailure,
    )
    val requestPermissions = rememberPermissionRequest(
        onResult = viewModel::handlePermissionResult,
        onFailure = viewModel::reportFailure,
    )
    LaunchedEffect(viewModel, draft) {
        viewModel.accept(RecordingSetupIntent.LoadDraft(draft))
        alarmAudio.refresh()
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                RecordingSetupEffect.PickRecordingArchive -> pickRecordingArchive()
                RecordingSetupEffect.PickSeismicAudio -> chooseSeismicAudio()
                RecordingSetupEffect.UseSystemSeismicAudio -> alarmAudio.useSystemAudio()
                is RecordingSetupEffect.RequestPermissions -> requestPermissions(effect.permissions)
            }
        }
    }
    FullScreen { modifier ->
        RecordingSetupScreen(
            state = state,
            onIntent = viewModel::accept,
            modifier = modifier,
            onBack = onBack,
        )
    }
}

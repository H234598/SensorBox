package com.tomasrepcik.sensorbox.recording.setup.seismic

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.tomasrepcik.sensorbox.core.failure.AppError
import com.tomasrepcik.sensorbox.core.failure.AppErrorCode
import com.tomasrepcik.sensorbox.core.failure.appResult
import com.tomasrepcik.sensorbox.recording.setup.RecordingSetupIntent
import com.tomasrepcik.sensorbox.recordinghost.sources.sensor.SeismicAlarmAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun rememberSeismicAudioPicker(picker: SeismicAudioPicker): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { picker.importAudio(uri) }
    }
    return {
        appResult(AppErrorCode.EXTERNAL_ACTION, "Open alarm audio picker") {
            launcher.launch(arrayOf("audio/*"))
        }.onFailure(picker.onFailure)
    }
}

internal class SeismicAudioPicker(
    context: Context,
    private val onIntent: (RecordingSetupIntent) -> Unit,
    val onFailure: (AppError) -> Unit,
) {
    private val audio = SeismicAlarmAudio(context)

    fun refresh() = onIntent(RecordingSetupIntent.SetSeismicAudioState(audio.hasCustomAudio()))

    suspend fun importAudio(uri: Uri) = update("Import playable alarm audio up to 25 MiB") { audio.importAudio(uri) }

    suspend fun useSystemAudio() = update("Restore system alarm audio") { audio.useSystemAlarm() }

    private suspend fun update(operation: String, change: () -> Unit) {
        onIntent(RecordingSetupIntent.SetSeismicAudioState(audio.hasCustomAudio(), updating = true))
        try {
            withContext(Dispatchers.IO) { appResult(AppErrorCode.STORAGE, operation, change) }.onFailure(onFailure)
        } finally {
            refresh()
        }
    }
}

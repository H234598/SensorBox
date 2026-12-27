package com.tomasrepcik.sensorbox.recording.station

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tomasrepcik.sensorbox.R
import com.tomasrepcik.sensorbox.recording.RecordingState
import com.tomasrepcik.sensorbox.recording.active.ActiveRecordingIntent
import com.tomasrepcik.sensorbox.recording.session.RecordingSessionState
import com.tomasrepcik.sensorbox.recordinghost.station.SeismicEventKind

@Composable
internal fun StationScreen(
    state: RecordingState,
    onIntent: (ActiveRecordingIntent) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    logViewModel: SeismicLogViewModel = hiltViewModel(),
) {
    val session = state.session as? RecordingSessionState.Running ?: return
    val log by logViewModel.state.collectAsStateWithLifecycle()
    val lastMark = log.events.firstOrNull { it.kind == SeismicEventKind.MARKED && it.sessionId == session.sessionId }
    KeepStationDisplayActive()
    Column(
        modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onExit) { Text(stringResource(R.string.seismic_station_leave)) }
            SeismicLogButton()
        }
        Button(
            onClick = { onIntent(ActiveRecordingIntent.MarkSeismicEvent) },
            enabled = state.elapsedSeconds >= 3,
            modifier = Modifier.fillMaxWidth().weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
            Text(stringResource(R.string.seismic_station_mark), style = MaterialTheme.typography.headlineMedium)
        }
        if (lastMark != null) {
            Text(stringResource(R.string.seismic_last_mark, lastMark.strength))
        }
        TextButton(onClick = { onIntent(ActiveRecordingIntent.StopRecording) }) {
            Text(stringResource(R.string.stop_and_save))
        }
    }
}

@Composable
private fun KeepStationDisplayActive() {
    val view = LocalView.current
    DisposableEffect(view) {
        val activity = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()
        val insets = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        val previousBehavior = insets?.systemBarsBehavior
        val wasKeptOn = view.keepScreenOn
        view.keepScreenOn = true
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = wasKeptOn
            insets?.show(WindowInsetsCompat.Type.systemBars())
            if (previousBehavior != null) insets.systemBarsBehavior = previousBehavior
        }
    }
}

package com.tomasrepcik.sensorbox.recording.station

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tomasrepcik.sensorbox.R
import com.tomasrepcik.sensorbox.recordinghost.station.SeismicEvent
import com.tomasrepcik.sensorbox.recordinghost.station.SeismicEventKind
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SeismicLogButton(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) {
        Text(stringResource(R.string.seismic_log_title))
    }
    if (open) SeismicLogDialogRoot(onDismiss = { open = false })
}

@Composable
private fun SeismicLogDialogRoot(onDismiss: () -> Unit, viewModel: SeismicLogViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.accept(SeismicLogIntent.Export(it)) }
    }
    SeismicLogDialog(state, onDismiss, viewModel::accept) { export.launch("SensorBox-Erschuetterungen.csv") }
}

@Composable
private fun SeismicLogDialog(
    state: SeismicLogState,
    onDismiss: () -> Unit,
    onIntent: (SeismicLogIntent) -> Unit,
    onExport: () -> Unit,
) {
    val events = state.events.filter { !state.markedOnly || it.kind == SeismicEventKind.MARKED }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.seismic_log_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.markedOnly,
                        onClick = { onIntent(SeismicLogIntent.SetMarkedOnly(true)) },
                        label = { Text(stringResource(R.string.seismic_log_marked)) },
                    )
                    FilterChip(
                        selected = !state.markedOnly,
                        onClick = { onIntent(SeismicLogIntent.SetMarkedOnly(false)) },
                        label = { Text(stringResource(R.string.seismic_log_all)) },
                    )
                }
                if (events.isEmpty()) Text(stringResource(R.string.seismic_log_empty))
                LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(events, key = { it.id }) { event -> SeismicLogRow(event) }
                }
                if (state.exportFailed) Text(stringResource(R.string.seismic_log_export_failed))
            }
        },
        confirmButton = {
            TextButton(onClick = onExport, enabled = state.events.isNotEmpty()) {
                Text(stringResource(R.string.seismic_log_export))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun SeismicLogRow(event: SeismicEvent) {
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM) }
    val kind = if (event.kind == SeismicEventKind.MARKED) {
        R.string.seismic_log_marked_one
    } else {
        R.string.seismic_log_threshold
    }
    Text(stringResource(kind, event.strength), style = MaterialTheme.typography.titleSmall)
    Text(format.format(Date(event.utcMs)), style = MaterialTheme.typography.bodyMedium)
}

package com.tomasrepcik.sensorbox.settings.sql

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tomasrepcik.sensorbox.R
import com.tomasrepcik.sensorbox.settings.SettingsControlRow

@Composable
internal fun SqlStationSettingRoot(viewModel: SqlStationViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SqlStationSetting(state, viewModel::accept)
}

@Composable
private fun SqlStationSetting(state: SqlStationState, onIntent: (SqlStationIntent) -> Unit) {
    val summary = when (val lastStatus = state.status.lastUploadStatus) {
        null -> stringResource(R.string.sql_station_waiting)
        204 -> stringResource(R.string.sql_station_delivered)
        0 -> stringResource(R.string.sql_station_connection_error)
        else -> stringResource(R.string.sql_station_http_error, lastStatus)
    }.takeIf { state.status.enabled } ?: stringResource(R.string.sql_station_disabled)
    SettingsControlRow(stringResource(R.string.sql_station_title), summary, showChevron = true) {
        onIntent(SqlStationIntent.Edit)
    }
    if (state.editing) SqlStationDialog(state, onIntent)
}

@Composable
private fun SqlStationDialog(state: SqlStationState, onIntent: (SqlStationIntent) -> Unit) {
    var endpoint by remember { mutableStateOf(state.status.endpoint) }
    var station by remember { mutableStateOf(state.status.station) }
    var token by remember { mutableStateOf("") }
    val onDismiss = { onIntent(SqlStationIntent.Dismiss) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sql_station_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.sql_station_description))
                OutlinedTextField(
                    endpoint,
                    { endpoint = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.sql_station_endpoint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    station,
                    { station = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.sql_station_id)) },
                )
                OutlinedTextField(
                    token,
                    { token = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.sql_station_token)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (state.invalid) Text(stringResource(R.string.sql_station_invalid))
                if (state.status.enabled) {
                    TextButton(onClick = { onIntent(SqlStationIntent.Pause) }) {
                        Text(stringResource(R.string.sql_station_pause))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onIntent(SqlStationIntent.Enable(endpoint, station, token))
            }) { Text(stringResource(R.string.sql_station_enable)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

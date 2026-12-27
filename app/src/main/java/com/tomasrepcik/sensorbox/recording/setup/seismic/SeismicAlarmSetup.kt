package com.tomasrepcik.sensorbox.recording.setup.seismic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tomasrepcik.sensorbox.R
import com.tomasrepcik.sensorbox.design.SensorBoxSettingsDivider
import com.tomasrepcik.sensorbox.recording.RecordingState
import com.tomasrepcik.sensorbox.recording.setup.RecordingSetupIntent

@Composable
internal fun SeismicAlarmSetup(state: RecordingState, onIntent: (RecordingSetupIntent) -> Unit) {
    val editable = !state.isStarting && !state.isUpdatingSeismicAudio
    val supportingMessage = if (state.hasInvalidSeismicThreshold) {
        R.string.seismic_alarm_invalid_threshold
    } else {
        R.string.seismic_alarm_description
    }
    val alarmSource = if (state.hasCustomSeismicAudio) R.string.seismic_alarm_custom else R.string.seismic_alarm_system
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = state.seismicThresholdInput,
            onValueChange = { onIntent(RecordingSetupIntent.SetSeismicThreshold(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = editable,
            label = { Text(stringResource(R.string.seismic_alarm_threshold)) },
            supportingText = { Text(stringResource(supportingMessage)) },
            isError = state.hasInvalidSeismicThreshold,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
        )
        Text(
            stringResource(alarmSource),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = { onIntent(RecordingSetupIntent.ChooseSeismicAudio) }, enabled = editable) {
            Text(stringResource(R.string.seismic_alarm_choose_file))
        }
        if (state.hasCustomSeismicAudio) {
            TextButton(onClick = { onIntent(RecordingSetupIntent.UseSystemSeismicAudio) }, enabled = editable) {
                Text(stringResource(R.string.seismic_alarm_reset_file))
            }
        }
    }
    SensorBoxSettingsDivider()
}

package com.tomasrepcik.sensorbox.recording.station

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tomasrepcik.sensorbox.bootstrap.IoDispatcher
import com.tomasrepcik.sensorbox.recordinghost.station.SeismicEvent
import com.tomasrepcik.sensorbox.recordinghost.station.SeismicEventLog
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeismicLogState(
    val events: List<SeismicEvent> = emptyList(),
    val markedOnly: Boolean = true,
    val exportFailed: Boolean = false,
)

sealed interface SeismicLogIntent {
    data class SetMarkedOnly(val markedOnly: Boolean) : SeismicLogIntent
    data class Export(val uri: Uri) : SeismicLogIntent
}

@HiltViewModel
class SeismicLogViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val log: SeismicEventLog,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SeismicLogState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            log.observe().flowOn(io).collect { events -> mutableState.update { it.copy(events = events) } }
        }
    }

    fun accept(intent: SeismicLogIntent) {
        when (intent) {
            is SeismicLogIntent.SetMarkedOnly -> mutableState.update { it.copy(markedOnly = intent.markedOnly) }
            is SeismicLogIntent.Export -> export(intent.uri)
        }
    }

    private fun export(uri: Uri) {
        viewModelScope.launch(io) {
            val result = runCatching {
                checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use {
                    it.write(log.exportCsv())
                }
            }
            mutableState.update { it.copy(exportFailed = result.isFailure) }
        }
    }
}

package com.tomasrepcik.sensorbox.settings.sql

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlStationSettingsRepository
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlStationStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SqlStationState(
    val status: SqlStationStatus = SqlStationStatus(),
    val editing: Boolean = false,
    val invalid: Boolean = false,
)

sealed interface SqlStationIntent {
    data object Edit : SqlStationIntent
    data object Dismiss : SqlStationIntent
    data object Pause : SqlStationIntent
    class Enable(val endpoint: String, val station: String, val token: String) : SqlStationIntent
}

@HiltViewModel
class SqlStationViewModel @Inject constructor(private val settings: SqlStationSettingsRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(SqlStationState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.status.collect { status -> mutableState.update { it.copy(status = status) } }
        }
    }

    fun accept(intent: SqlStationIntent) {
        when (intent) {
            SqlStationIntent.Edit -> mutableState.update { it.copy(editing = true, invalid = false) }

            SqlStationIntent.Dismiss -> mutableState.update { it.copy(editing = false) }

            SqlStationIntent.Pause -> {
                settings.pause()
                mutableState.update { it.copy(editing = false) }
            }

            is SqlStationIntent.Enable -> {
                val saved = settings.save(intent.endpoint.trim(), intent.station.trim(), intent.token.trim())
                mutableState.update { it.copy(editing = !saved, invalid = !saved) }
            }
        }
    }
}

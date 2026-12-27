package com.tomasrepcik.sensorbox.settings.sql

import com.tomasrepcik.sensorbox.recordinghost.sql.SqlStationSettingsRepository
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlStationStatus
import com.tomasrepcik.sensorbox.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SqlStationViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun `Given invalid SQL settings When enabling Then the dialog stays open`() = runTest {
        // Given
        val viewModel = SqlStationViewModel(FakeStationSettings(acceptConfiguration = false))
        viewModel.accept(SqlStationIntent.Edit)

        // When
        viewModel.accept(SqlStationIntent.Enable("invalid", "station", "fixture"))
        advanceUntilIdle()

        // Then
        assertTrue(viewModel.state.value.editing)
        assertTrue(viewModel.state.value.invalid)
        assertFalse(viewModel.state.value.status.enabled)
    }

    @Test
    fun `Given valid SQL settings When enabling and pausing Then the status follows the repository`() = runTest {
        // Given
        val viewModel = SqlStationViewModel(FakeStationSettings())
        viewModel.accept(SqlStationIntent.Edit)

        // When
        viewModel.accept(SqlStationIntent.Enable(" https://station.example/ingest.php ", " station ", "fixture"))
        advanceUntilIdle()

        // Then
        assertEquals("https://station.example/ingest.php", viewModel.state.value.status.endpoint)
        assertEquals("station", viewModel.state.value.status.station)
        assertTrue(viewModel.state.value.status.enabled)
        assertFalse(viewModel.state.value.editing)

        viewModel.accept(SqlStationIntent.Pause)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.status.enabled)
    }

    private class FakeStationSettings(private val acceptConfiguration: Boolean = true) : SqlStationSettingsRepository {
        override val status = MutableStateFlow(SqlStationStatus())

        override fun save(endpoint: String, station: String, newToken: String): Boolean {
            if (acceptConfiguration) status.value = SqlStationStatus(endpoint, station, true)
            return acceptConfiguration
        }

        override fun pause() {
            status.value = status.value.copy(enabled = false)
        }
    }
}

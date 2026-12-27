package com.tomasrepcik.sensorbox.recordinghost.station

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StationThresholdEpisodesTest {
    @Test
    fun `Given a threshold When vibration settles between separate bursts Then both crossings are recorded`() {
        val episodes = StationThresholdEpisodes(0.1)
        assertTrue(episodes.crossed(0.12))
        assertFalse(episodes.crossed(0.2))
        assertFalse(episodes.crossed(0.09))
        assertFalse(episodes.crossed(0.06))
        assertTrue(episodes.crossed(0.11))
    }

    @Test
    fun `Given the alarm disabled When vibration rises Then no threshold episode is created`() {
        assertFalse(StationThresholdEpisodes(null).crossed(1.0))
    }
}

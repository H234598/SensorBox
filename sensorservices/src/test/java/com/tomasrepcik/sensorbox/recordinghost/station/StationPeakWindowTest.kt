package com.tomasrepcik.sensorbox.recordinghost.station

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationPeakWindowTest {
    @Test
    fun `Given several recent samples When marked Then the largest sample is selected`() {
        val window = StationPeakWindow(windowNs = 30)
        val strongest = StationPeak(7, 107, 0.4)
        window.record(StationPeak(1, 101, 0.2))
        window.record(strongest)
        window.record(StationPeak(24, 124, 0.15))

        assertEquals(strongest, window.strongest(25))
    }

    @Test
    fun `Given an older peak When it expires Then the window retains a smaller recent sample`() {
        val window = StationPeakWindow(windowNs = 30)
        val recent = StationPeak(26, 126, 0.2)
        window.record(StationPeak(1, 101, 0.9))
        window.record(recent)

        assertEquals(recent, window.strongest(32))
        assertNull(window.strongest(60))
    }
}

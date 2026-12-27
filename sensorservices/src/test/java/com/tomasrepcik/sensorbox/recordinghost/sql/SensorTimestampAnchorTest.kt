package com.tomasrepcik.sensorbox.recordinghost.sql

import org.junit.Assert.assertEquals
import org.junit.Test

class SensorTimestampAnchorTest {
    private val clock = SensorTimestampAnchor(elapsedNs = 318_025_074_988_560, utcMs = 1_798_388_393_449)

    @Test
    fun `Given an elapsed realtime timestamp When converted Then the clock anchor maps it to UTC`() {
        assertEquals(1_798_388_393_620, clock.toUtcMillis(318_025_246_614_560))
    }

    @Test
    fun `Given the Galaxy S3 sample timestamp When converted Then it remains UTC`() {
        assertEquals(1_798_388_393_610, clock.toUtcMillis(1_798_388_393_610_976_000))
    }
}

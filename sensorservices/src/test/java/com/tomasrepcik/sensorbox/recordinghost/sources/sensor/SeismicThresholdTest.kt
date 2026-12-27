package com.tomasrepcik.sensorbox.recordinghost.sources.sensor

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeismicThresholdTest {
    @Test
    fun `Given gravity and small vibration When sampled Then it stays below the alarm threshold`() {
        val signal = Signal(SeismicThreshold(0.1))

        assertTrue(signal.sample(6, amplitude = 0.02).isEmpty())
    }

    @Test
    fun `Given vibration above threshold When it continues Then it triggers once`() {
        val signal = Signal(SeismicThreshold(0.1))
        signal.sample(3)

        val alarms = signal.sample(45, amplitude = 0.35)

        assertEquals(1, alarms.size)
        assertTrue(alarms.single() in 3_000_000_000L..4_000_000_000L)
    }

    @Test
    fun `Given a return to quiet When vibration recurs after cooldown Then it triggers again`() {
        val signal = Signal(SeismicThreshold(0.1))
        signal.sample(3)
        assertEquals(1, signal.sample(2, amplitude = 0.35).size)
        signal.sample(2)
        assertTrue(signal.sample(2, amplitude = 0.35).isEmpty())
        signal.sample(30)

        assertEquals(1, signal.sample(2, amplitude = 0.35).size)
    }

    @Test
    fun `Given a sensor gap When gravity has shifted Then settling starts again without an alarm`() {
        val signal = Signal(SeismicThreshold(0.1))
        signal.sample(4)
        signal.timestamp += 1_000_000_000L

        assertTrue(signal.sample(3, gravity = 8.5f).isEmpty())
    }

    private class Signal(private val detector: SeismicThreshold) {
        var timestamp = 0L

        fun sample(seconds: Int, amplitude: Double = 0.0, gravity: Float = 9.81f): List<Long> = buildList {
            repeat(seconds * 50) { index ->
                val z = sin(2 * PI * 4 * index / 50) * amplitude
                if (detector.crossed(timestamp, floatArrayOf(0.1f, 0.2f, gravity + z.toFloat()))) add(timestamp)
                timestamp += 20_000_000L
            }
        }
    }
}

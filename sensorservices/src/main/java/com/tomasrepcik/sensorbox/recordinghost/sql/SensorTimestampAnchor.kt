package com.tomasrepcik.sensorbox.recordinghost.sql

import kotlin.math.abs

internal class SensorTimestampAnchor(private val elapsedNs: Long, private val utcMs: Long) {
    fun usesEpochTime(sensorNs: Long): Boolean {
        val sensorMs = sensorNs / NANOS_PER_MILLISECOND
        val elapsedMs = elapsedNs / NANOS_PER_MILLISECOND
        // Some older sensor drivers report UTC nanoseconds instead of Android's elapsed realtime.
        return abs(sensorMs - utcMs) < abs(sensorMs - elapsedMs)
    }

    fun toUtcMillis(sensorNs: Long): Long = if (usesEpochTime(sensorNs)) {
        sensorNs / NANOS_PER_MILLISECOND
    } else {
        utcMs + (sensorNs - elapsedNs) / NANOS_PER_MILLISECOND
    }

    private companion object {
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}

package com.tomasrepcik.sensorbox.recordinghost.sources.sensor

import kotlin.math.PI
import kotlin.math.expm1
import kotlin.math.sqrt

/** Applies a local vibration threshold to three raw accelerometer axes in m/s². */
internal class SeismicThreshold(threshold: Double?) {
    private val triggerPower = threshold?.let { it * it }
    private val baseline = DoubleArray(3)
    private val filtered = DoubleArray(3)
    private var lastTimestamp: Long? = null
    private var initializedAt = 0L
    private var lastTrigger: Long? = null
    private var armed = true
    private var power = 0.0
    var strength: Double? = null
        private set
    var startedNewSegment = false
        private set

    fun crossed(timestamp: Long, values: FloatArray): Boolean {
        strength = null
        startedNewSegment = false
        if (values.size < 3 || !(0..2).all { values[it].isFinite() }) return false
        val previous = lastTimestamp
        if (previous != null && timestamp <= previous) return false
        lastTimestamp = timestamp
        return if (previous == null || timestamp - previous > GAP_NANOS) {
            startedNewSegment = true
            reinitialize(timestamp, values)
            false
        } else {
            filter(values, (timestamp - previous) / 1e9)
            if (timestamp - initializedAt < WARMUP_NANOS) {
                false
            } else {
                strength = sqrt(power.coerceAtLeast(0.0))
                triggerIfReady(timestamp)
            }
        }
    }

    private fun reinitialize(timestamp: Long, values: FloatArray) {
        for (axis in baseline.indices) baseline[axis] = values[axis].toDouble()
        filtered.fill(0.0)
        power = 0.0
        initializedAt = timestamp
        armed = true
    }

    private fun filter(values: FloatArray, dt: Double) {
        val baselineWeight = weight(dt, 0.3)
        val signalWeight = weight(dt, 10.0)
        var instantaneousPower = 0.0
        for (axis in baseline.indices) {
            val difference = values[axis] - baseline[axis]
            baseline[axis] += baselineWeight * difference
            filtered[axis] += signalWeight * (values[axis] - baseline[axis] - filtered[axis])
            instantaneousPower += filtered[axis] * filtered[axis]
        }
        power += -expm1(-dt / 0.25) * (instantaneousPower - power)
    }

    private fun triggerIfReady(timestamp: Long): Boolean {
        val target = triggerPower ?: return false
        if (power < target * 0.49) armed = true
        val coolingDown = lastTrigger?.let { timestamp - it < COOLDOWN_NANOS } ?: false
        if (!armed || coolingDown || power < target) return false

        armed = false
        lastTrigger = timestamp
        return true
    }

    private fun weight(dt: Double, cutoffHz: Double): Double = -expm1(-2 * PI * cutoffHz * dt)

    private companion object {
        const val GAP_NANOS = 500_000_000L
        const val WARMUP_NANOS = 2_000_000_000L
        const val COOLDOWN_NANOS = 30_000_000_000L
    }
}

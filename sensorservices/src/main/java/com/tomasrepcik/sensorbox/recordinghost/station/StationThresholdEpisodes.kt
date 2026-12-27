package com.tomasrepcik.sensorbox.recordinghost.station

internal class StationThresholdEpisodes(private val threshold: Double?) {
    private var above = false

    fun reset() {
        above = false
    }

    fun crossed(strength: Double): Boolean {
        val limit = threshold ?: return false
        if (strength < limit * 0.7) reset()
        if (above || strength < limit) return false
        above = true
        return true
    }
}

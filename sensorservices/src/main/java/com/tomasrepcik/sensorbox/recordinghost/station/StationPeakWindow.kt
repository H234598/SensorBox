package com.tomasrepcik.sensorbox.recordinghost.station

internal data class StationPeak(val elapsedNs: Long, val sensorNs: Long, val strength: Double)

internal class StationPeakWindow(private val windowNs: Long = 30_000_000_000L) {
    private val peaks = ArrayDeque<StationPeak>()

    fun record(peak: StationPeak) {
        expire(peak.elapsedNs)
        while (peaks.lastOrNull()?.let { it.strength <= peak.strength } == true) {
            peaks.removeLast()
        }
        peaks.addLast(peak)
    }

    fun strongest(nowNs: Long): StationPeak? {
        expire(nowNs)
        return peaks.firstOrNull()
    }

    private fun expire(nowNs: Long) {
        while (peaks.firstOrNull()?.let { nowNs - it.elapsedNs > windowNs } == true) {
            peaks.removeFirst()
        }
    }
}

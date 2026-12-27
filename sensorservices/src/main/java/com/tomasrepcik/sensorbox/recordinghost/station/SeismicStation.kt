package com.tomasrepcik.sensorbox.recordinghost.station

import android.content.Context
import android.os.SystemClock
import com.tomasrepcik.sensorbox.core.failure.AppError
import com.tomasrepcik.sensorbox.core.failure.AppErrorCode
import com.tomasrepcik.sensorbox.core.failure.DiagnosticLogger
import com.tomasrepcik.sensorbox.core.failure.toDiagnosticEvent
import com.tomasrepcik.sensorbox.core.time.EpochClock
import com.tomasrepcik.sensorbox.recordinghost.sources.sensor.SeismicThreshold
import com.tomasrepcik.sensorbox.recordinghost.sources.sensor.SensorSample
import com.tomasrepcik.sensorbox.recordinghost.sql.SensorTimestampAnchor
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlStationSettings
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlUploadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.util.UUID

internal class SeismicStation(
    private val context: Context,
    sessionId: String,
    private val threshold: Double?,
    private val clock: EpochClock,
    private val diagnosticLogger: DiagnosticLogger,
    private val playAlarm: (Long) -> Unit,
) {
    private val session = runCatching { UUID.fromString(sessionId) }.getOrElse { UUID.randomUUID() }.toString()
    private val times = SensorTimestampAnchor(SystemClock.elapsedRealtimeNanos(), clock.nowMillis())
    private val destination = SqlStationSettings(context).activeDestination()
    private val detector = SeismicThreshold(threshold)
    private val thresholdEpisodes = StationThresholdEpisodes(threshold)
    private val peaks = StationPeakWindow()
    private val log = SeismicEventLog(context)
    private val pending = Channel<SeismicEvent>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastMarkedSensorNs: Long? = null
    private val writer = scope.launch {
        for (event in pending) {
            runCatching {
                log.insert(event, destination)
                if (destination != null) SqlUploadWorker.schedule(context)
            }.onFailure { error ->
                diagnosticLogger.record(
                    AppError.from(AppErrorCode.STORAGE, "Save seismic event", error).toDiagnosticEvent(),
                )
            }
        }
    }

    fun onSample(sample: SensorSample) {
        val play = detector.crossed(sample.sensorTimestampNanos, sample.values)
        if (detector.startedNewSegment) thresholdEpisodes.reset()
        val strength = detector.strength ?: return
        val peak = StationPeak(SystemClock.elapsedRealtimeNanos(), sample.sensorTimestampNanos, strength)
        peaks.record(peak)
        if (thresholdEpisodes.crossed(strength)) save(SeismicEventKind.THRESHOLD, peak)
        if (play) playAlarm(sample.sensorTimestampNanos)
    }

    fun mark() {
        val peak = peaks.strongest(SystemClock.elapsedRealtimeNanos()) ?: return
        if (peak.sensorNs == lastMarkedSensorNs) return
        lastMarkedSensorNs = peak.sensorNs
        save(SeismicEventKind.MARKED, peak)
    }

    private fun save(kind: SeismicEventKind, peak: StationPeak) {
        pending.trySend(
            SeismicEvent(
                id = UUID.randomUUID().toString(),
                sessionId = session,
                kind = kind,
                sensorNs = peak.sensorNs,
                utcMs = times.toUtcMillis(peak.sensorNs),
                loggedUtcMs = clock.nowMillis(),
                strength = peak.strength,
                threshold = threshold,
            ),
        )
    }

    suspend fun stop() {
        pending.close()
        writer.join()
        scope.cancel()
    }
}

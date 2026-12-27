package com.tomasrepcik.sensorbox.recordinghost.sql

import android.content.Context
import android.os.SystemClock
import com.tomasrepcik.sensorbox.core.failure.AppError
import com.tomasrepcik.sensorbox.core.failure.AppErrorCode
import com.tomasrepcik.sensorbox.core.failure.DiagnosticLogger
import com.tomasrepcik.sensorbox.core.failure.toDiagnosticEvent
import com.tomasrepcik.sensorbox.core.time.EpochClock
import com.tomasrepcik.sensorbox.recordinghost.sources.sensor.SensorSample
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class SqlSampleSink private constructor(
    private val context: Context,
    private val destination: SqlDestination,
    private val diagnosticLogger: DiagnosticLogger,
    clock: EpochClock,
    recordingSessionId: String,
) {
    private val session = runCatching { UUID.fromString(recordingSessionId) }
        .getOrElse { UUID.randomUUID() }
        .toString()
    private val beforeWallClock = SystemClock.elapsedRealtimeNanos()
    private val anchorUtcMs = clock.nowMillis()
    private val anchorSensorNs = beforeWallClock + (SystemClock.elapsedRealtimeNanos() - beforeWallClock) / 2
    private val clockAnchor = SensorTimestampAnchor(anchorSensorNs, anchorUtcMs)
    private var rows = JSONArray()
    private var firstSampleNs = 0L
    private var queueFailureReported = false
    private var uploadActivated = false

    fun add(sample: SensorSample) {
        if (sample.values.size != 3 || sample.values.any { !it.isFinite() }) return
        if (rows.length() == 0) firstSampleNs = sample.sensorTimestampNanos
        val row = JSONArray().apply {
            put(sample.sensorTimestampNanos)
            put(clockAnchor.toUtcMillis(sample.sensorTimestampNanos))
            sample.values.forEach { put(it.toDouble()) }
            put(sample.accuracy)
        }
        rows.put(row)
        if (rows.length() >= MAX_BATCH_SIZE || sample.sensorTimestampNanos - firstSampleNs >= BATCH_NANOS) flush()
    }

    fun flush() {
        if (rows.length() == 0) return
        val payload = JSONObject().put("station", destination.station).put("session", session).put("rows", rows)
        rows = JSONArray()
        try {
            SqlOutbox.get(context).add(destination, payload.toString())
            if (uploadActivated) {
                SqlUploadWorker.schedule(context)
            } else {
                SqlUploadWorker.activate(context)
                uploadActivated = true
            }
            queueFailureReported = false
        } catch (_: RuntimeException) {
            if (queueFailureReported) return
            queueFailureReported = true
            diagnosticLogger.record(
                AppError(AppErrorCode.STORAGE, "Queue accelerometer batch for SQL upload").toDiagnosticEvent(),
            )
        }
    }

    companion object {
        private const val MAX_BATCH_SIZE = 250
        private const val BATCH_NANOS = 5_000_000_000L

        fun create(
            context: Context,
            diagnosticLogger: DiagnosticLogger,
            clock: EpochClock,
            recordingSessionId: String,
        ): SqlSampleSink? = SqlStationSettings(context).activeDestination()?.let {
            SqlSampleSink(context, it, diagnosticLogger, clock, recordingSessionId)
        }
    }
}

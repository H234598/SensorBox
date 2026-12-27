package com.tomasrepcik.sensorbox.recordinghost.sources.sensor

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.tomasrepcik.sensorbox.core.failure.AppError
import com.tomasrepcik.sensorbox.core.failure.AppErrorCode
import com.tomasrepcik.sensorbox.core.failure.DiagnosticLogger
import com.tomasrepcik.sensorbox.core.failure.appResult
import com.tomasrepcik.sensorbox.core.failure.toDiagnosticEvent
import kotlinx.coroutines.CompletableDeferred

internal class SeismicAlarm(
    private val context: Context,
    threshold: Double,
    private val diagnosticLogger: DiagnosticLogger,
) {
    private val detector = SeismicThreshold(threshold)
    private val lock = Any()
    private var handler: Handler? = null

    @Volatile
    private var stopped = false

    private val playbackStarts = mutableListOf<Long>()
    private var player: MediaPlayer? = null

    // SensorManager delivers events on the main looper when no handler is passed.
    fun onSample(sample: SensorSample) {
        if (stopped || !detector.crossed(sample.sensorTimestampNanos, sample.values)) return
        synchronized(lock) {
            if (stopped) return
            val playback = handler ?: startPlaybackThread().also { handler = it }
            playback.post {
                if (!stopped && player == null) play(sample.sensorTimestampNanos)
            }
        }
    }

    private fun startPlaybackThread(): Handler {
        val thread = HandlerThread(TAG).apply { start() }
        return Handler(thread.looper)
    }

    private fun play(timestampNanos: Long) {
        appResult(AppErrorCode.RECORDING, "Prepare seismic alarm audio") {
            val nextPlayer = MediaPlayer().also { player = it }
            nextPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            val customFile = SeismicAlarmAudio(context).file
            if (customFile.isFile) {
                customFile.inputStream().use { nextPlayer.setDataSource(it.fd) }
            } else {
                nextPlayer.setDataSource(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            }
            nextPlayer.setOnPreparedListener { startPlayer(it, timestampNanos) }
            nextPlayer.setOnCompletionListener { if (player === it) releasePlayer() }
            nextPlayer.setOnErrorListener { failedPlayer, what, extra ->
                if (player === failedPlayer) {
                    reportPlaybackFailure(AppError(AppErrorCode.RECORDING, "Play seismic alarm audio ($what/$extra)"))
                }
                true
            }
            nextPlayer.prepareAsync()
        }.onFailure(::reportPlaybackFailure)
    }

    private fun startPlayer(prepared: MediaPlayer, timestampNanos: Long) {
        if (stopped || player !== prepared) return
        appResult(AppErrorCode.RECORDING, "Start seismic alarm audio") {
            prepared.start()
            playbackStarts += timestampNanos
            Log.i(TAG, "Started seismic alarm at sensor timestamp $timestampNanos ns")
        }.onFailure(::reportPlaybackFailure)
    }

    private fun reportPlaybackFailure(error: AppError) {
        diagnosticLogger.record(error.toDiagnosticEvent())
        releasePlayer()
    }

    private fun releasePlayer() {
        val active = player
        player = null
        active?.release()
    }

    suspend fun stop(): List<Long> {
        val finished = CompletableDeferred<List<Long>>()
        synchronized(lock) {
            stopped = true
            val playback = handler ?: return emptyList()
            handler = null
            // Service destruction can block the main looper while stopping recording.
            playback.post {
                try {
                    appResult(AppErrorCode.RECORDING, "Release seismic alarm audio") {
                        releasePlayer()
                    }.onFailure { diagnosticLogger.record(it.toDiagnosticEvent()) }
                } finally {
                    playback.looper.quitSafely()
                    finished.complete(playbackStarts.toList())
                }
            }
        }
        return finished.await()
    }

    private companion object {
        const val TAG = "SensorBoxSeismicAlarm"
    }
}

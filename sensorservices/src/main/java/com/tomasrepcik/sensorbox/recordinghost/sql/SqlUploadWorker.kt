package com.tomasrepcik.sensorbox.recordinghost.sql

import android.content.Context
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import javax.net.ssl.HttpsURLConnection

class SqlUploadWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (!uploadLock.tryLock()) return Result.retry()
        return try {
            drain()
        } finally {
            uploadLock.unlock()
        }
    }

    private fun drain(): Result {
        val settings = SqlStationSettings(applicationContext)
        val outbox = SqlOutbox.get(applicationContext)
        val deadline = SystemClock.elapsedRealtime() + WORK_PERIOD_MS
        while (!isStopped && SystemClock.elapsedRealtime() < deadline) {
            uploadNext(settings, outbox)?.let { return it }
        }
        return Result.retry()
    }

    private fun uploadNext(settings: SqlStationSettings, outbox: SqlOutbox): Result? {
        val destination = settings.activeDestination() ?: return Result.success()
        val batch = outbox.pending(destination) ?: return Result.success()
        val status = try {
            transmit(destination, batch.payload)
        } catch (_: IOException) {
            0
        }
        settings.recordUploadStatus(destination, status)
        val acknowledged = status == HttpURLConnection.HTTP_NO_CONTENT
        if (acknowledged) outbox.acknowledge(batch.id)
        return if (acknowledged) null else Result.retry()
    }

    private fun transmit(destination: SqlDestination, payload: String): Int {
        val connection = URI(destination.endpoint).toURL().openConnection() as HttpsURLConnection
        try {
            val body = payload.toByteArray(Charsets.UTF_8)
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = REQUEST_TIMEOUT_MS
            connection.readTimeout = REQUEST_TIMEOUT_MS
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer ${destination.token}")
            connection.outputStream.use { it.write(body) }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    internal companion object {
        private const val REQUEST_TIMEOUT_MS = 15_000
        private const val WORK_PERIOD_MS = 60_000L
        private const val SEND_WORK = "sql-station-send"
        private const val RECOVERY_WORK = "sql-station-recovery"
        private val uploadLock = ReentrantLock()
        private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            enqueue(WorkManager.getInstance(context), ExistingWorkPolicy.KEEP)
        }

        fun activate(context: Context) {
            val workManager = WorkManager.getInstance(context)
            // Install the recovery job first. Reopening a station can replace a send job whose process exited
            // before WorkManager handed the job to Android's scheduler. Inserts are idempotent on the receiver.
            workManager.enqueueUniquePeriodicWork(
                RECOVERY_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SqlUploadWorker>(15, TimeUnit.MINUTES)
                    .setInitialDelay(15, TimeUnit.MINUTES)
                    .setConstraints(connected).build(),
            )
            enqueue(workManager, ExistingWorkPolicy.REPLACE)
        }

        private fun enqueue(workManager: WorkManager, policy: ExistingWorkPolicy) {
            workManager.enqueueUniqueWork(
                SEND_WORK,
                policy,
                OneTimeWorkRequestBuilder<SqlUploadWorker>().setConstraints(connected)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.SECONDS).build(),
            )
        }

        fun pause(context: Context) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(SEND_WORK)
            workManager.cancelUniqueWork(RECOVERY_WORK)
        }
    }
}

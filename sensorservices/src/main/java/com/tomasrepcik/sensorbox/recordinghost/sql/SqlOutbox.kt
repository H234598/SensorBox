package com.tomasrepcik.sensorbox.recordinghost.sql

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import com.tomasrepcik.sensorbox.recordinghost.station.SeismicEventLog
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONObject

internal class SqlOutbox private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "sql-outbox.db", null, 3) {

    internal val eventsChanged = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE pending (
                id INTEGER PRIMARY KEY,
                endpoint TEXT NOT NULL,
                station TEXT NOT NULL,
                payload TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX pending_destination ON pending(endpoint, station, id)")
        SeismicEventLog.createTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) correctEpochTimestamps(db)
        if (oldVersion < 3) SeismicEventLog.createTable(db)
    }

    private fun correctEpochTimestamps(db: SQLiteDatabase) {
        val clock = SensorTimestampAnchor(SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis())
        db.rawQuery("SELECT id, payload FROM pending", null).use { cursor ->
            while (cursor.moveToNext()) {
                val payload = JSONObject(cursor.getString(1))
                val rows = payload.getJSONArray("rows")
                val first = rows.getJSONArray(0).getLong(0)
                if (!clock.usesEpochTime(first)) continue
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONArray(index)
                    row.put(1, clock.toUtcMillis(row.getLong(0)))
                }
                db.update(
                    "pending",
                    ContentValues().apply { put("payload", payload.toString()) },
                    "id = ?",
                    arrayOf(cursor.getLong(0).toString()),
                )
            }
        }
    }

    fun add(destination: SqlDestination, payload: String) {
        writableDatabase.insertOrThrow(
            "pending",
            null,
            ContentValues().apply {
                put("endpoint", destination.endpoint)
                put("station", destination.station)
                put("payload", payload)
            },
        )
    }

    fun pending(destination: SqlDestination): PendingBatch? = readableDatabase.query(
        "pending",
        arrayOf("id", "payload"),
        "endpoint = ? AND station = ?",
        arrayOf(destination.endpoint, destination.station),
        null,
        null,
        "id",
        "1",
    ).use { cursor ->
        if (cursor.moveToFirst()) PendingBatch(cursor.getLong(0), cursor.getString(1)) else null
    }

    fun acknowledge(id: Long) {
        writableDatabase.delete("pending", "id = ?", arrayOf(id.toString()))
    }

    data class PendingBatch(val id: Long, val payload: String)

    companion object {
        @Volatile
        private var instance: SqlOutbox? = null

        fun get(context: Context): SqlOutbox = instance ?: synchronized(this) {
            instance ?: SqlOutbox(context).also { instance = it }
        }
    }
}

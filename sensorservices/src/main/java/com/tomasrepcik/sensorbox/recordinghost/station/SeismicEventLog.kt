package com.tomasrepcik.sensorbox.recordinghost.station

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CONFLICT_ABORT
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlDestination
import com.tomasrepcik.sensorbox.recordinghost.sql.SqlOutbox
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

class SeismicEventLog @Inject constructor(@ApplicationContext context: Context) {
    private val outbox = SqlOutbox.get(context)

    fun observe(): Flow<List<SeismicEvent>> = outbox.eventsChanged.onStart { emit(Unit) }.map { readEvents() }

    fun exportCsv(): String = buildString {
        appendLine("event_id;session_id;kind;sensor_ns;utc_ms;logged_utc_ms;strength_m_s2;threshold_m_s2")
        for (event in readEvents(limit = null)) {
            append(event.id).append(';').append(event.sessionId).append(';').append(event.kind.wireValue).append(';')
            append(event.sensorNs).append(';').append(event.utcMs).append(';').append(event.loggedUtcMs).append(';')
            append(event.strength).append(';').appendLine(event.threshold ?: "")
        }
    }

    internal fun insert(event: SeismicEvent, destination: SqlDestination?) {
        val db = outbox.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict(TABLE, null, event.values(), CONFLICT_ABORT)
            if (destination != null) {
                val payload = JSONObject()
                    .put("station", destination.station)
                    .put("session", event.sessionId)
                    .put("events", JSONArray().put(event.toJson()))
                outbox.add(destination, payload.toString())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        outbox.eventsChanged.tryEmit(Unit)
    }

    private fun SeismicEvent.values() = ContentValues().apply {
        put("id", id)
        put("session_id", sessionId)
        put("kind", kind.wireValue)
        put("sensor_ns", sensorNs)
        put("utc_ms", utcMs)
        put("logged_utc_ms", loggedUtcMs)
        put("strength", strength)
        put("threshold", threshold)
    }

    private fun readEvents(limit: String? = "200"): List<SeismicEvent> = outbox.readableDatabase.query(
        TABLE,
        arrayOf("id", "session_id", "kind", "sensor_ns", "utc_ms", "logged_utc_ms", "strength", "threshold"),
        null,
        null,
        null,
        null,
        "logged_utc_ms DESC, rowid DESC",
        limit,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    SeismicEvent(
                        id = cursor.getString(0),
                        sessionId = cursor.getString(1),
                        kind = SeismicEventKind.entries.first { it.wireValue == cursor.getString(2) },
                        sensorNs = cursor.getLong(3),
                        utcMs = cursor.getLong(4),
                        loggedUtcMs = cursor.getLong(5),
                        strength = cursor.getDouble(6),
                        threshold = if (cursor.isNull(7)) null else cursor.getDouble(7),
                    ),
                )
            }
        }
    }

    internal companion object {
        private const val TABLE = "seismic_events"

        fun createTable(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE seismic_events (
                    id TEXT PRIMARY KEY NOT NULL,
                    session_id TEXT NOT NULL,
                    kind TEXT NOT NULL,
                    sensor_ns INTEGER NOT NULL,
                    utc_ms INTEGER NOT NULL,
                    logged_utc_ms INTEGER NOT NULL,
                    strength REAL NOT NULL,
                    threshold REAL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX seismic_event_time ON seismic_events(logged_utc_ms)")
        }
    }
}

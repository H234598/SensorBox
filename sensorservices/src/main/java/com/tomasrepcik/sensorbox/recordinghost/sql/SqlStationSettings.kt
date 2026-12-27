package com.tomasrepcik.sensorbox.recordinghost.sql

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.URI

data class SqlStationStatus(
    val endpoint: String = "",
    val station: String = "",
    val enabled: Boolean = false,
    val lastUploadStatus: Int? = null,
)

interface SqlStationSettingsRepository {
    val status: Flow<SqlStationStatus>
    fun save(endpoint: String, station: String, newToken: String): Boolean
    fun pause()
}

class SqlStationSettings(context: Context) : SqlStationSettingsRepository {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("sql_station", Context.MODE_PRIVATE)

    override val status: Flow<SqlStationStatus> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(snapshot()) }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(snapshot())
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private fun snapshot() = SqlStationStatus(endpoint(), station(), isEnabled(), lastUploadStatus())

    private fun endpoint(): String = preferences.getString("endpoint", "").orEmpty()

    private fun station(): String = preferences.getString("station", "").orEmpty()

    private fun isEnabled(): Boolean = preferences.getBoolean("enabled", false)

    override fun save(endpoint: String, station: String, newToken: String): Boolean {
        val uri = runCatching { URI(endpoint) }.getOrNull()
        if (uri == null || !uri.isReceiverUrl() || !STATION.matches(station)) return false

        val sameDestination = endpoint == endpoint() && station == station()
        val token = newToken.ifEmpty {
            if (sameDestination) preferences.getString("token", "").orEmpty() else ""
        }
        if (!TOKEN.matches(token)) return false

        val update = preferences.edit().putString("endpoint", endpoint).putString("station", station)
            .putString("token", token).putBoolean("enabled", true)
        if (!sameDestination || newToken.isNotEmpty()) update.remove("upload_status")
        update.apply()
        SqlUploadWorker.activate(appContext)
        return true
    }

    override fun pause() {
        preferences.edit().putBoolean("enabled", false).apply()
        SqlUploadWorker.pause(appContext)
    }

    fun lastUploadStatus(): Int? = preferences.getInt("upload_status", -1).takeIf { it >= 0 }

    internal fun recordUploadStatus(destination: SqlDestination, status: Int) {
        val active = activeDestination() ?: return
        if (active.endpoint == destination.endpoint && active.station == destination.station &&
            active.token == destination.token
        ) {
            preferences.edit().putInt("upload_status", status).apply()
        }
    }

    internal fun activeDestination(): SqlDestination? {
        val values = preferences.all
        val endpoint = values["endpoint"] as? String
        val station = values["station"] as? String
        val token = values["token"] as? String
        if (values["enabled"] != true || endpoint == null || station == null || token == null) return null
        return SqlDestination(endpoint, station, token)
    }

    private companion object {
        val STATION = Regex("[a-zA-Z0-9_-]{1,48}")
        val TOKEN = Regex("[a-zA-Z0-9_-]{32,128}")

        fun URI.isReceiverUrl(): Boolean = scheme == "https" && host != null && !path.isNullOrEmpty() &&
            !hasCredentialsOrParameters()

        fun URI.hasCredentialsOrParameters(): Boolean = userInfo != null || rawQuery != null || rawFragment != null
    }
}

internal class SqlDestination(val endpoint: String, val station: String, val token: String)

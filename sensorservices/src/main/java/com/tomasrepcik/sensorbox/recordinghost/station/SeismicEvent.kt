package com.tomasrepcik.sensorbox.recordinghost.station

import org.json.JSONObject

enum class SeismicEventKind(val wireValue: String) {
    THRESHOLD("threshold"),
    MARKED("marked"),
}

data class SeismicEvent(
    val id: String,
    val sessionId: String,
    val kind: SeismicEventKind,
    val sensorNs: Long,
    val utcMs: Long,
    val loggedUtcMs: Long,
    val strength: Double,
    val threshold: Double?,
) {
    internal fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("kind", kind.wireValue)
        .put("sensor_ns", sensorNs)
        .put("utc_ms", utcMs)
        .put("logged_utc_ms", loggedUtcMs)
        .put("strength", strength)
        .put("threshold", threshold ?: JSONObject.NULL)
}

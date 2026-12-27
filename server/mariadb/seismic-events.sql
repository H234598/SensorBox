CREATE TABLE IF NOT EXISTS sensorbox.seismic_event (
    station VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    event_id BINARY(16) NOT NULL,
    session_id BINARY(16) NOT NULL,
    kind ENUM('threshold', 'marked') NOT NULL,
    sensor_ns BIGINT UNSIGNED NOT NULL,
    utc_ms BIGINT NOT NULL,
    logged_utc_ms BIGINT NOT NULL,
    strength_m_s2 DOUBLE NOT NULL,
    threshold_m_s2 DOUBLE NULL,
    received_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    mqtt_published_at TIMESTAMP(3) NULL,
    PRIMARY KEY (station, event_id),
    KEY by_station_event (station, kind, utc_ms),
    KEY mqtt_queue (kind, mqtt_published_at, received_at)
) ENGINE=InnoDB;

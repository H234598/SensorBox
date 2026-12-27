CREATE DATABASE IF NOT EXISTS sensorbox CHARACTER SET utf8mb4;

CREATE TABLE IF NOT EXISTS sensorbox.accelerometer (
    station VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    session_id BINARY(16) NOT NULL,
    sensor_ns BIGINT UNSIGNED NOT NULL,
    utc_ms BIGINT NOT NULL,
    x FLOAT NOT NULL,
    y FLOAT NOT NULL,
    z FLOAT NOT NULL,
    accuracy SMALLINT NOT NULL,
    received_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (station, session_id, sensor_ns),
    KEY by_station_time (station, utc_ms)
) ENGINE=InnoDB;

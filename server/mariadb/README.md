# MariaDB receiver for SensorBox

SensorBox keeps recording local CSV files. If SQL logging is enabled, new phone accelerometer recordings also enter a local upload queue. The app sends up to 250 readings at a time over HTTPS. The receiver acknowledges each batch with HTTP 204 after MariaDB accepts the insert. Repeating a batch preserves one row per station, recording session and sensor timestamp.

## Set up the database

Apply [schema.sql](schema.sql) on MariaDB 10.11 or a compatible MySQL installation. Create a dedicated receiver account restricted to the receiver's address. The example uses MariaDB, with a remote database connection that requires TLS.

```sql
CREATE USER 'sensorbox_ingest'@'RECEIVER_IP' IDENTIFIED BY 'DEDICATED_PASSWORD' REQUIRE SSL;
GRANT INSERT, UPDATE, SELECT (sensor_ns) ON sensorbox.accelerometer TO 'sensorbox_ingest'@'RECEIVER_IP';
```

For marks and threshold events, also apply [seismic-events.sql](seismic-events.sql) and grant:

```sql
GRANT INSERT, UPDATE, SELECT (event_id) ON sensorbox.seismic_event TO 'sensorbox_ingest'@'RECEIVER_IP';
```

The [FHEM setup](../fhem/README.md) delivers threshold events to MQTT. Marks remain in the separate `seismic_event` table with `kind = 'marked'`.

Give any querying account its own read permissions. The receiver does not delete old measurements. A station at 50 Hz produces 4,320,000 rows per day, excluding any recording gaps.

## Set up the HTTPS endpoint

1. Expose only [ingest.php](ingest.php) at a dedicated HTTPS URL on a 64-bit PHP 8.1+ host with PDO MySQL. Use a certificate trusted by the phone, pass the `Authorization` header to PHP, and disable caching. With Apache and PHP-FPM, enable `CGIPassAuth On` for this endpoint if the header is otherwise withheld.
2. Generate a unique token for each station with `openssl rand -hex 32`. Put only its SHA-256 digest in the file below. Each station uses 1–48 letters, digits, underscores or hyphens. Keep the token itself for Android.
3. Keep the configuration outside the web root, readable by the PHP worker. The default path is `/etc/sensorbox/ingest.json`. Set `SENSORBOX_SQL_CONFIG` in the PHP process environment to use a different absolute path. `db_ca` points to the trusted issuing CA for MariaDB. Configure it for remote SQL2 connections and use a DSN host present in the database certificate.

```json
{
  "db_dsn": "mysql:host=SQL_HOST;port=3306;dbname=sensorbox;charset=utf8mb4",
  "db_user": "sensorbox_ingest",
  "db_password": "DEDICATED_PASSWORD",
  "db_ca": "/etc/sensorbox/mariadb-ca.pem",
  "token_hashes": {"station01": "SHA256_OF_THE_STATION_TOKEN"}
}
```

## Configure the app

Under **Recording settings → SQL logging**, enter the full HTTPS URL, station ID and token. Enable logging and start a recording with the accelerometer selected. When the connection is unavailable, the app keeps its queued batches and retries them. Pausing stops uploads. An ongoing recording keeps its destination for that session. Restart recording to apply changes to what gets queued. If the destination changes, existing batches stay associated with their original endpoint and station.

`sensor_ns` preserves the raw sensor timestamp in nanoseconds. Most devices report elapsed realtime, which SensorBox converts to `utc_ms` using a clock anchor at recording start. Older devices can already deliver UTC nanoseconds. SensorBox converts those values directly to milliseconds. Synchronize the phone clock before starting. Use `received_at` to see when MariaDB received a batch. Axes are raw acceleration in m/s², including gravity.

Use the `sessionId` from the local `extra.json` to read the matching SQL records.

```sql
SELECT sensor_ns, utc_ms, x, y, z, accuracy
FROM sensorbox.accelerometer
WHERE station = 'station01'
  AND session_id = UNHEX(REPLACE('UUID_FROM_EXTRA_JSON', '-', ''))
ORDER BY sensor_ns;
```

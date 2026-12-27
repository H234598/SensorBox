# Deliver SensorBox events to FHEM

The phone sends marks and threshold events to the existing HTTPS receiver. Both are stored in the separate SQL table `sensorbox.seismic_event`. The relay publishes threshold events to the existing broker on the FHEM host. FHEM reads them through its configured MQTT client. Manual marks stay in the app log and SQL2.

1. Apply [seismic-events.sql](../mariadb/seismic-events.sql) and grant the HTTPS receiver the rights listed in the [MariaDB setup](../mariadb/README.md).
2. Create a dedicated database relay account restricted to the FHEM host. It needs `SELECT` and `UPDATE (mqtt_published_at)` on `sensorbox.seismic_event`. Require TLS.
3. Give a dedicated MQTT publisher account write access to the `sensorbox/+/event` topics on the local broker. Install PyMySQL and Eclipse Paho MQTT for Python 3 on the FHEM host.
4. Install [relay.py](relay.py) in `/usr/local/lib/sensorbox-mqtt` and [the systemd unit](sensorbox-mqtt-relay.service) for a dedicated local `sensorbox-mqtt` account. Store the database and MQTT passwords in separate root-readable files named `db_password` and `mqtt_password` under `/etc/sensorbox-mqtt`.
5. Add the definitions in [SensorBox.fhem](SensorBox.fhem) to FHEM, using the existing broker client name in `IODev`. The example publishes the `station01` readings and its monthly event log in the **SensorBox** room.

The relay configuration in `/etc/sensorbox-mqtt/relay.json` contains the connection details and the database CA certificate path.

```json
{
  "db_host": "SQL_HOST",
  "db_port": 3306,
  "db_user": "sensorbox_mqtt",
  "db_ca": "/etc/sensorbox-mqtt/mariadb-ca.pem",
  "mqtt_host": "127.0.0.1",
  "mqtt_port": 1883,
  "mqtt_user": "sensorbox_mqtt"
}
```

Events publish with QoS 1 and no retain flag. The relay updates `mqtt_published_at` after the broker acknowledges the message. An interruption between acknowledgment and the SQL update can produce another delivery with the same `event_id`. FHEM's example suppresses events for unchanged readings.

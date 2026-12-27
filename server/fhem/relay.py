#!/usr/bin/env python3
"""Publish committed SensorBox threshold events to the local MQTT broker."""

import json
import os
from pathlib import Path
import ssl
from threading import Event
import time
import uuid

import paho.mqtt.client as mqtt
import pymysql


PENDING = """
SELECT station, event_id, session_id, sensor_ns, utc_ms, logged_utc_ms, strength_m_s2, threshold_m_s2
FROM seismic_event
WHERE kind = 'threshold' AND mqtt_published_at IS NULL
ORDER BY received_at, event_id
LIMIT 50
"""

ACKNOWLEDGE = """
UPDATE seismic_event
SET mqtt_published_at = CURRENT_TIMESTAMP(3)
WHERE station = %s AND event_id = %s AND mqtt_published_at IS NULL
"""


def load_config():
    configuration = Path(os.environ.get("SENSORBOX_RELAY_CONFIG", "/etc/sensorbox-mqtt/relay.json"))
    credentials = Path(os.environ["CREDENTIALS_DIRECTORY"])
    config = json.loads(configuration.read_text())
    return config, (credentials / "db_password").read_text().strip(), (
        credentials / "mqtt_password"
    ).read_text().strip()


def mqtt_connection(config, password, ready):
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id="sensorbox-fhem-relay")
    client.username_pw_set(config["mqtt_user"], password)

    def connected(_client, _userdata, _flags, reason, _props):
        if not reason.is_failure:
            ready.set()

    def disconnected(_client, _userdata, _flags, _reason, _props):
        ready.clear()

    client.on_connect = connected
    client.on_disconnect = disconnected
    client.connect(config["mqtt_host"], config["mqtt_port"], keepalive=30)
    client.loop_start()
    return client


def database(config, password):
    trust = ssl.create_default_context(cafile=config["db_ca"])
    return pymysql.connect(
        host=config["db_host"],
        port=config["db_port"],
        database="sensorbox",
        user=config["db_user"],
        password=password,
        ssl=trust,
        connect_timeout=5,
        read_timeout=5,
        write_timeout=5,
        autocommit=True,
        cursorclass=pymysql.cursors.DictCursor,
    )


def publish(client, ready, event):
    if not ready.wait(10):
        raise RuntimeError("The MQTT broker did not accept the relay connection")
    payload = {
        **event,
        "event_id": str(uuid.UUID(bytes=event["event_id"])),
        "session_id": str(uuid.UUID(bytes=event["session_id"])),
        "kind": "threshold",
    }
    delivery = client.publish(f"sensorbox/{event['station']}/event", json.dumps(payload), qos=1, retain=False)
    delivery.wait_for_publish(timeout=10)
    if not delivery.is_published():
        raise RuntimeError("MQTT did not acknowledge the event")


def main():
    config, db_password, mqtt_password = load_config()
    ready = Event()
    client = mqtt_connection(config, mqtt_password, ready)
    try:
        with database(config, db_password) as connection:
            while True:
                with connection.cursor() as cursor:
                    cursor.execute(PENDING)
                    pending = cursor.fetchall()
                    for event in pending:
                        publish(client, ready, event)
                        cursor.execute(ACKNOWLEDGE, (event["station"], event["event_id"]))
                if not pending:
                    time.sleep(2)
    finally:
        client.disconnect()
        client.loop_stop()


if __name__ == "__main__":
    main()

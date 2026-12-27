<?php

declare(strict_types=1);

const MAX_BODY_BYTES = 65536;
const MAX_ROWS = 250;

function finish(int $status): never
{
    http_response_code($status);
    exit;
}

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    header('Allow: POST');
    finish(405);
}
header('Cache-Control: no-store');

$authorization = $_SERVER['HTTP_AUTHORIZATION'] ?? '';
if (!preg_match('/\ABearer ([a-zA-Z0-9_-]{32,128})\z/', $authorization, $match)) {
    finish(401);
}
$configFile = getenv('SENSORBOX_SQL_CONFIG') ?: '/etc/sensorbox/ingest.json';
try {
    $config = json_decode((string) file_get_contents($configFile), true, 16, JSON_THROW_ON_ERROR);
    if (!is_array($config) || !is_array($config['token_hashes'] ?? null)) {
        finish(503);
    }
} catch (JsonException) {
    finish(503);
}

$body = file_get_contents('php://input', false, null, 0, MAX_BODY_BYTES + 1);
if ($body === false || strlen($body) > MAX_BODY_BYTES) {
    finish(413);
}

try {
    $data = json_decode($body, true, 8, JSON_THROW_ON_ERROR);
} catch (JsonException) {
    finish(400);
}
if (!is_array($data) || !is_string($data['station'] ?? null) ||
    !preg_match('/\A[a-zA-Z0-9_-]{1,48}\z/', $data['station'])) {
    finish(400);
}
$station = $data['station'];
$tokenHash = $config['token_hashes'][$station] ?? '';
if (!hash_equals((string) $tokenHash, hash('sha256', $match[1]))) {
    finish(401);
}

function decodeId(mixed $id): ?string
{
    if (!is_string($id) ||
        !preg_match('/\A[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\z/', $id)) {
        return null;
    }
    return hex2bin(str_replace('-', '', $id));
}

function isAxis(mixed $value): bool
{
    // The limit is the largest finite value from Android's float sensor API.
    return (is_float($value) || is_int($value)) && abs($value) <= 3.4028234663852886e38;
}

function sampleValues(string $station, string $session, mixed $sample): array
{
    if (!is_array($sample) || !array_is_list($sample) || count($sample) !== 6) {
        finish(400);
    }
    [$sensorNs, $utcMs, $x, $y, $z, $accuracy] = $sample;
    if (!is_int($sensorNs) || $sensorNs < 0 || !is_int($utcMs) ||
        !isAxis($x) || !isAxis($y) || !isAxis($z) ||
        !is_int($accuracy) || $accuracy < -32768 || $accuracy > 32767) {
        finish(400);
    }
    return [$station, $session, $sensorNs, $utcMs, $x, $y, $z, $accuracy];
}

function eventValues(string $station, string $session, mixed $event): array
{
    if (!is_array($event)) {
        finish(400);
    }
    $id = decodeId($event['id'] ?? null);
    $kind = $event['kind'] ?? null;
    $sensorNs = $event['sensor_ns'] ?? null;
    $utcMs = $event['utc_ms'] ?? null;
    $loggedUtcMs = $event['logged_utc_ms'] ?? null;
    $strength = $event['strength'] ?? null;
    $threshold = $event['threshold'] ?? null;
    if ($id === null || !in_array($kind, ['threshold', 'marked'], true) ||
        !is_int($sensorNs) || $sensorNs < 0 || !is_int($utcMs) || !is_int($loggedUtcMs) ||
        !isAxis($strength) || $strength < 0 ||
        ($threshold !== null && (!isAxis($threshold) || $threshold <= 0)) ||
        ($kind === 'threshold' && ($threshold === null || $strength < $threshold))) {
        finish(400);
    }
    return [$station, $id, $session, $kind, $sensorNs, $utcMs, $loggedUtcMs, $strength, $threshold];
}

$session = decodeId($data['session'] ?? null);
$isEventBatch = array_key_exists('events', $data);
$rows = $isEventBatch ? $data['events'] : ($data['rows'] ?? null);
if ($session === null || ($isEventBatch && array_key_exists('rows', $data)) ||
    !is_array($rows) || !array_is_list($rows) || count($rows) < 1 || count($rows) > MAX_ROWS) {
    finish(400);
}

$values = [];
foreach ($rows as $row) {
    $fields = $isEventBatch ? eventValues($station, $session, $row) : sampleValues($station, $session, $row);
    array_push($values, ...$fields);
}

try {
    $options = [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_EMULATE_PREPARES => false,
        PDO::ATTR_TIMEOUT => 5,
    ];
    if (isset($config['db_ca'])) {
        $options[PDO::MYSQL_ATTR_SSL_CA] = $config['db_ca'];
        $options[PDO::MYSQL_ATTR_SSL_VERIFY_SERVER_CERT] = true;
    }
    $db = new PDO($config['db_dsn'], $config['db_user'], $config['db_password'], $options);
    if ($isEventBatch) {
        $placeholders = implode(', ', array_fill(0, count($rows), '(?, ?, ?, ?, ?, ?, ?, ?, ?)'));
        $query = 'INSERT INTO seismic_event ' .
            '(station, event_id, session_id, kind, sensor_ns, utc_ms, logged_utc_ms, strength_m_s2, threshold_m_s2) ' .
            'VALUES ' . $placeholders . ' ON DUPLICATE KEY UPDATE event_id = seismic_event.event_id';
    } else {
        $placeholders = implode(', ', array_fill(0, count($rows), '(?, ?, ?, ?, ?, ?, ?, ?)'));
        $query = 'INSERT INTO accelerometer (station, session_id, sensor_ns, utc_ms, x, y, z, accuracy) VALUES ' .
            $placeholders . ' ON DUPLICATE KEY UPDATE sensor_ns = accelerometer.sensor_ns';
    }
    $statement = $db->prepare($query);
    $statement->execute($values);
} catch (PDOException $error) {
    error_log('SensorBox SQL receiver database error ' . $error->getCode() . '/' . ($error->errorInfo[1] ?? 0));
    finish(503);
}

finish(204);

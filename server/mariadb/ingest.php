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

$session = $data['session'] ?? null;
$rows = $data['rows'] ?? null;
if (!is_string($session) ||
    !preg_match('/\A[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\z/', $session) ||
    !is_array($rows) || !array_is_list($rows) || count($rows) < 1 || count($rows) > MAX_ROWS) {
    finish(400);
}

function isAxis(mixed $value): bool
{
    // The limit is the largest finite value from Android's float sensor API.
    return (is_float($value) || is_int($value)) && abs($value) <= 3.4028234663852886e38;
}

$session = hex2bin(str_replace('-', '', $session));
$values = [];
foreach ($rows as $sample) {
    if (!is_array($sample) || !array_is_list($sample) || count($sample) !== 6) {
        finish(400);
    }
    [$sensorNs, $utcMs, $x, $y, $z, $accuracy] = $sample;
    if (!is_int($sensorNs) || $sensorNs < 0 || !is_int($utcMs) ||
        !isAxis($x) || !isAxis($y) || !isAxis($z) ||
        !is_int($accuracy) || $accuracy < -32768 || $accuracy > 32767) {
        finish(400);
    }
    array_push($values, $station, $session, $sensorNs, $utcMs, $x, $y, $z, $accuracy);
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
    $placeholders = implode(', ', array_fill(0, count($rows), '(?, ?, ?, ?, ?, ?, ?, ?)'));
    $statement = $db->prepare(
        'INSERT INTO accelerometer (station, session_id, sensor_ns, utc_ms, x, y, z, accuracy) VALUES ' .
        $placeholders . ' ON DUPLICATE KEY UPDATE sensor_ns = accelerometer.sensor_ns'
    );
    $statement->execute($values);
} catch (PDOException $error) {
    error_log('SensorBox SQL receiver database error ' . $error->getCode() . '/' . ($error->errorInfo[1] ?? 0));
    finish(503);
}

finish(204);

<?php
session_name('IvoryNotebook');
session_start(['cookie_httponly' => true, 'cookie_samesite' => 'Strict']);
if (parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH) !== '/api/session') {
    readfile(__DIR__ . '/sample.html');
    exit;
}
header('Content-Type: application/json');
$_SESSION['entries'] ??= [];
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $input = json_decode(file_get_contents('php://input'), true);
    $name = $input['name'] ?? null;
    $value = $input['value'] ?? null;
    if (!str_starts_with($_SERVER['CONTENT_TYPE'] ?? '', 'application/json') || !is_string($name) || !trim($name) || strlen($name) > 480 || ($value !== null && (!is_string($value) || strlen($value) > 480))) {
        http_response_code(400);
        exit;
    }
    if ($value === null) unset($_SESSION['entries'][$name]);
    else $_SESSION['entries'][$name] = $value;
} elseif ($_SERVER['REQUEST_METHOD'] === 'DELETE') $_SESSION['entries'] = [];
echo json_encode(['entries' => (object)$_SESSION['entries'], 'version' => PHP_VERSION, 'time' => date('H:i:s'), 'memory' => memory_get_usage()]);

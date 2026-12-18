<?php
$path = parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH);
$method = $_SERVER['REQUEST_METHOD'];
if ($path === '/') {
    readfile(dirname(__DIR__) . '/sample.html');
    exit;
}

function respond($data, $status = 200) {
    header('Content-Type: application/json');
    http_response_code($status);
    echo json_encode(['success' => $status < 400, 'data' => $data], JSON_UNESCAPED_UNICODE);
    exit;
}

$db = new PDO('sqlite:' . dirname(__DIR__) . '/tasks.sqlite');
$db->exec('CREATE TABLE IF NOT EXISTS tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0)');
if ($path === '/api/info') respond(['php' => PHP_VERSION, 'storage' => 'SQLite']);
if ($path === '/api/tasks' && $method === 'GET') {
    $rows = $db->query('SELECT * FROM tasks ORDER BY id DESC')->fetchAll(PDO::FETCH_ASSOC);
    foreach ($rows as &$row) $row['done'] = (bool)$row['done'];
    respond($rows);
}
if (!str_starts_with($_SERVER['CONTENT_TYPE'] ?? '', 'application/json') && $method !== 'DELETE') respond(null, 415);
if ($path === '/api/tasks/completed/all' && $method === 'DELETE') {
    $db->exec('DELETE FROM tasks WHERE done=1');
    respond(null);
}
$data = json_decode(file_get_contents('php://input'), true);
$value = $data['text'] ?? $data['title'] ?? null;
if ($method === 'POST' && $path === '/api/tasks') {
    if (!is_string($value) || !trim($value) || strlen($value) > 640) respond(null, 400);
    $db->prepare('INSERT INTO tasks (text) VALUES (?)')->execute([trim($value)]);
    respond(['id' => $db->lastInsertId()], 201);
}
if (!preg_match('#^/api/tasks/(\d+)(/toggle)?$#', $path, $match)) respond(null, 404);
$id = $match[1];
if ($method === 'DELETE') {
    $stmt = $db->prepare('DELETE FROM tasks WHERE id=?');
    $stmt->execute([$id]);
} elseif ($method === 'PATCH' && isset($match[2])) {
    $stmt = $db->prepare('UPDATE tasks SET done=1-done WHERE id=?');
    $stmt->execute([$id]);
} elseif ($method === 'PATCH' && is_string($value) && trim($value) && strlen($value) <= 640) {
    $stmt = $db->prepare('UPDATE tasks SET text=? WHERE id=?');
    $stmt->execute([trim($value), $id]);
} else respond(null, 400);
respond(null, $stmt->rowCount() ? 200 : 404);

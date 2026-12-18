<?php
$root = dirname(__DIR__);
$routes = require $root . '/routes/web.php';
$path = parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH);
$route = preg_replace('#/\d+$#', '/{id}', $path);
$action = $routes[$_SERVER['REQUEST_METHOD'] . ' ' . $route] ?? null;
$id = (int)basename($path);
if ($action === 'home') {
    readfile($root . '/sample.html');
    exit;
}

function result($data, $status = 200) {
    header('Content-Type: application/json');
    http_response_code($status);
    echo json_encode(['success' => $status < 400, 'data' => $data], JSON_UNESCAPED_UNICODE);
    exit;
}

if (!$action) result(null, 404);
$db = new PDO('sqlite:' . $root . '/journal.sqlite');
$db->exec('CREATE TABLE IF NOT EXISTS posts(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, content TEXT NOT NULL)');
if ($action === 'index') result($db->query('SELECT * FROM posts ORDER BY id DESC')->fetchAll(PDO::FETCH_ASSOC));
if ($action === 'delete') {
    $statement = $db->prepare('DELETE FROM posts WHERE id=?');
    $statement->execute([$id]);
    result(null, $statement->rowCount() ? 200 : 404);
}
if (!str_starts_with($_SERVER['CONTENT_TYPE'] ?? '', 'application/json')) result(null, 415);
$input = json_decode(file_get_contents('php://input'), true);
$title = $input['title'] ?? null;
$content = $input['content'] ?? null;
if (!is_string($title) || !trim($title) || strlen($title) > 480 || !is_string($content) || strlen($content) > 32000) result(null, 400);
if ($action === 'create') {
    $db->prepare('INSERT INTO posts(title,content) VALUES (?,?)')->execute([trim($title), $content]);
    result(['id' => $db->lastInsertId()], 201);
}
$statement = $db->prepare('UPDATE posts SET title=?, content=? WHERE id=?');
$statement->execute([trim($title), $content, $id]);
result(null, $statement->rowCount() ? 200 : 404);

<?php
$documentRoot = realpath(getenv('WTA_DOCUMENT_ROOT'));
$frontController = realpath(getenv('WTA_FRONT_CONTROLLER'));
$host = $_SERVER['HTTP_HOST'] ?? '';
$origin = $_SERVER['HTTP_ORIGIN'] ?? '';
if ($host !== '127.0.0.1:' . $_SERVER['SERVER_PORT'] || $origin !== '' && $origin !== 'http://' . $host) {
    http_response_code(403);
    exit;
}
$path = rawurldecode(parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH) ?? '/');
if (preg_match('~^/(?:php_exts|python_exts|nodejs_exts)(?:/|$)|[.](?:so|pyd|node|dylib|dll)(?:[./]|$)~i', $path)) {
    http_response_code(404);
    exit;
}
if (!$documentRoot || !$frontController || preg_match('~(?:^|/)\.|[\\\\:\x00]|/wp-content/database(?:/|$)|/wp-config\.php|[.](?:sqlite3?|db|db3|ini|log|sql|bak|env|phar)(?:$|/)~i', $path)) {
    http_response_code(404);
    exit;
}
$prefix = $documentRoot . DIRECTORY_SEPARATOR;
$target = realpath($documentRoot . $path);
if ($target && is_file($target) && str_starts_with($target, $prefix)) {
    if (strtolower(pathinfo($target, PATHINFO_EXTENSION)) !== 'php') {
        return false;
    }
    $frontController = $target;
}
if (!str_starts_with($frontController, $prefix)) {
    http_response_code(403);
    exit;
}
$_SERVER['SCRIPT_FILENAME'] = $frontController;
$_SERVER['SCRIPT_NAME'] = '/' . str_replace(DIRECTORY_SEPARATOR, '/', substr($frontController, strlen($prefix)));
$_SERVER['PHP_SELF'] = $_SERVER['SCRIPT_NAME'];
chdir(dirname($frontController));
require $frontController;

<?php
return [
    'GET /' => 'home',
    'GET /api/posts' => 'index',
    'POST /api/posts' => 'create',
    'PUT /api/posts/{id}' => 'update',
    'DELETE /api/posts/{id}' => 'delete',
];

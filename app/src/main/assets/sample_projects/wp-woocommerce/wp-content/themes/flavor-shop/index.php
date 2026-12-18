<?php
$page = file_get_contents(__DIR__ . '/page.html');
ob_start();
wp_head();
$head = ob_get_clean();
ob_start();
wp_footer();
$footer = ob_get_clean();
echo strtr($page, ['</head>' => $head . '</head>', '</body>' => $footer . '</body>']);

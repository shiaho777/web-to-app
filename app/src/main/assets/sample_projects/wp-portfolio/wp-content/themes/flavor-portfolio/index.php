<?php
$page = file_get_contents(__DIR__ . '/page.html');
$posts = [];
foreach (get_posts(['numberposts' => 12, 'post_status' => 'publish', 'has_password' => false]) as $entry) {
    $posts[] = [
        'id' => $entry->ID,
        'title' => html_entity_decode(get_the_title($entry), ENT_QUOTES | ENT_HTML5, 'UTF-8'),
        'content' => wp_strip_all_tags(strip_shortcodes($entry->post_content)),
        'url' => get_permalink($entry),
        'tag' => get_the_date('', $entry)
    ];
}
$payload = '<script>window.samplePosts=' . wp_json_encode($posts, JSON_HEX_TAG | JSON_HEX_AMP) . ';</script>';
ob_start();
wp_head();
$head = ob_get_clean();
ob_start();
wp_footer();
$footer = ob_get_clean();
echo strtr($page, ['</head>' => $head . $payload . '</head>', '</body>' => $footer . '</body>']);

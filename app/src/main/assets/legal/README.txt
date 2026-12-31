WebToApp distribution notices

The Unlicense covers WebToApp's own code. Third-party components retain
their own terms. The same catalog covers the builder, runtime template and
optional downloads. A listing does not indicate that a component is present.

dependencies.txt lists the resolved Gradle runtime artifacts for this build
before shrinking and export filtering. In a generated app it describes the
shell. The builder's own list is separate. For paired catalog versions, the
builder version comes first. NOTICE.txt gathers notices from those archives,
including nested JARs, Google SDK notices and GeckoView's about:license
where available. See third_party_licenses.json for component references,
licenses/ for offline texts and sample_projects/ui/ for React and Vue notices.
Native Godot exports also carry assets/wta_godot/NOTICE.txt.

Only non-F-Droid builds of the WebToApp builder include MiSans by Xiaomi.
The original agreement accompanies the font in assets/fonts/MiSans-License.pdf.
https://hyperos.mi.com/font/download
MiSans is licensed for use in the application. Do not redistribute the
standalone font. The builder also uses a subset of Material Symbols Rounded.

Android resource definitions (Apache License 2.0)
Resources.proto, Copyright (C) 2016 The Android Open Source Project
Configuration.proto, Copyright (C) 2017 The Android Open Source Project

Mozilla Public License 2.0 sources

GeckoView 142.0.20250827004350 uses this Mozilla release revision:
https://hg.mozilla.org/releases/mozilla-release/rev/179e4da8d58fdece16dcbf164c80199917a5946e
The upstream files can be obtained from that revision's source browser.
OkHttp's publicsuffixes.gz is compiled from the Public Suffix List.
https://publicsuffix.org/list/public_suffix_list.dat
https://github.com/square/okhttp/tree/parent-4.12.0

Optional runtimes and source distribution

Python uses CPython 3.14.6 with WebToApp startup configuration, musl
where applicable and the python-build-standalone 20260623 distribution.
https://github.com/astral-sh/python-build-standalone/releases/tag/20260623
https://github.com/python/cpython/tree/v3.14.6
WebToApp builds its local process bridge from patched musl 1.2.5.
https://github.com/shiaho777/web-to-app/tree/main/app/src/main/cpp/musl

WordPress 7.0 and SQLite Database Integration 2.2.23 are available as source:
https://wordpress.org/wordpress-7.0.zip
https://downloads.wordpress.org/plugin/sqlite-database-integration.2.2.23.zip
Distributors must supply the corresponding source for the versions they
distribute, including their changes, under the applicable licenses. Preserve
the notices and source for added themes, plugins, packages and other content.
An encrypted archive alone is insufficient to provide readable source.

Android PHP 8.4.16, arm64, php-8.4.16-android-arm64-wta2

This product includes PHP software, freely available from <http://www.php.net/software/>.
This product includes the Zend Engine, freely available at http://www.zend.com
This software is based in part on the work of the Independent JPEG Group.

The PHP executable links GMP 6.3.0 and ChunkUtils2 0.3.5 (LGPL v3) and
libmbfl (LGPL v2.1). See licenses/php.txt for notices and the full terms.
The matching sources, build workflow and relinking instructions are in
PHP-8.4-Android-arm64-WebToApp-sources.tar.gz at the following release.
https://github.com/shiaho777/web-to-app-runtimes/releases/tag/php-8.4.16-android-arm64-wta2

Extract the archive and follow rebuild/README.txt. The source package
includes the original library archives in download_cache/ and the exact
build recipe in rebuild/php-android-runtime.yml. The PHP executable is
embedded as lib/arm64-v8a/libphp.so in PHP and WordPress exports.

https://github.com/php/php-src/tree/php-8.4.16
https://github.com/php/php-src/tree/php-8.4.16/ext/mbstring/libmbfl
https://github.com/pmmp/DependencyMirror/releases/download/mirror/gmp-6.3.0.tar.xz
https://github.com/pmmp/ext-chunkutils2/tree/0.3.5
https://github.com/pmmp/PHP-Binaries/tree/3296ff36d9957b97733d71d2774fd6747d04c994
https://github.com/pmmp/musl-cross-make/tree/43fcb1e63786b96add78f89d7454709ae0159fa0
https://github.com/shiaho777/web-to-app/blob/40a0150ccf75aa240958c050360135eb8700bb0d/.github/workflows/php-android-runtime.yml

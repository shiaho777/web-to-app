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

The WebToApp builder uses the MiSans typeface by Xiaomi.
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

Android PHP 8.4.16, arm64, php-8.4.16-android-arm64-wta1

This product includes PHP software, freely available from <http://www.php.net/software/>.
This product includes the Zend Engine, freely available at http://www.zend.com
This software is based in part on the work of the Independent JPEG Group.

The PHP executable links GMP 6.3.0 and ChunkUtils2 0.3.5 (LGPL v3) and
libmbfl (LGPL v2.1). See licenses/php.txt for notices and the full terms.
The source archives and build scripts for replacing and relinking these
libraries are available without charge at the following locations.

https://github.com/php/php-src/tree/php-8.4.16
https://github.com/php/php-src/tree/php-8.4.16/ext/mbstring/libmbfl
https://github.com/pmmp/DependencyMirror/releases/download/mirror/gmp-6.3.0.tar.xz
https://github.com/pmmp/ext-chunkutils2/tree/0.3.5
https://github.com/pmmp/PHP-Binaries/tree/3296ff36d9957b97733d71d2774fd6747d04c994
https://github.com/pmmp/musl-cross-make/tree/43fcb1e63786b96add78f89d7454709ae0159fa0
https://github.com/shiaho777/web-to-app/blob/ee4b4ef992051089f2390f6442e07e5d8b10b4e1/.github/workflows/php-android-runtime.yml

Follow the build job in the pinned workflow on Ubuntu 22.04. The pinned
compile.sh specifies the versions and download locations for the other
libraries and extensions. Build the aarch64-linux-musl toolchain, remove
--enable-pmmpthread and --disable-session from compile.sh as in the workflow
and place the toolchain's bin directory on PATH. To modify a library,
apply your patch in compile.sh immediately after that library's extraction,
before configure. Build from a clean directory with this command:

./compile.sh -t android-aarch64 -x -j 4 -g -P 5 -c ./download_cache -D -z 8.4

The resulting bin/php7/bin/php can replace lib/arm64-v8a/libphp.so in
the exported package. Rebuild, align and sign the package with your own
Android key. Distributors should retain corresponding sources and build
inputs for their release, including any modifications and relinking materials.

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
test -s app/src/main/jniLibs/arm64-v8a/libwta_macos_sign.so
./gradlew -I scripts/desktop/phase1.init.gradle --no-configuration-cache --no-daemon --no-parallel --max-workers=1 \
    -Dorg.gradle.jvmargs="-Xmx4300m -XX:MaxMetaspaceSize=768m -XX:ActiveProcessorCount=4 -XX:+UseG1GC -Dfile.encoding=UTF-8" \
    -Pkotlin.compiler.execution.strategy=in-process \
    -PskipShellTemplateSync=true -PallowDebugSignedRelease=true \
    :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest

#!/bin/bash
# Baut mediathek-rekorder.jar (Java 17+, enthält JSch und org.json) und die .deb-Pakete für arm64 und amd64.
set -eo pipefail
cd "$(dirname "$0")"
VERSION=$(cat VERSION)
rm -rf build && mkdir -p build/classes build/jar
javac -encoding UTF-8 --release 17 -nowarn -cp libs/jsch-2.28.4.jar:libs/json.jar -d build/classes $(find src -name '*.java') 2>&1 \
    | { grep -v '^Hinweis' || true; }
cp -r build/classes/. build/jar/
mkdir -p build/jar/res && cp res/* build/jar/res/
for j in libs/*.jar; do (cd build/jar && unzip -q -o ../../$j -x 'META-INF/*' 2>/dev/null || true); done
printf 'Manifest-Version: 1.0\nMain-Class: de.mediathek.rekorder.Main\nImplementation-Version: %s\n' "$VERSION" > build/MANIFEST.MF
(cd build/jar && jar cfm ../mediathek-rekorder.jar ../MANIFEST.MF .)
ls -la build/mediathek-rekorder.jar
[ "$1" = "jar" ] && exit 0
for ARCH in arm64 amd64; do packaging/mkdeb.sh "$VERSION" "$ARCH"; done
ls -la dist/

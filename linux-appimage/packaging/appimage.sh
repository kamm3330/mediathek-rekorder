#!/bin/bash
# appimage.sh <Version> <x86_64|aarch64>
set -eo pipefail
cd "$(dirname "$0")/.."
TV=${TV:-$([ -d ../mediathek-tv ] && echo ../mediathek-tv || echo ../android-tv)}
V=$1 A=$2 T=build/AppDir-$2
\rm -rf "$T"; mkdir -p "$T/usr/lib" "$T/usr/share/icons/hicolor/512x512/apps" "$T/usr/share/applications" "$T/usr/share/doc" dist
cache/jdk-x86_64/bin/jlink --module-path "cache/jdk-$A/jmods" --output "$T/usr/lib/java" --strip-java-debug-attributes --no-header-files --no-man-pages --compress=0 \
    --add-modules java.base,java.desktop,java.naming,java.xml,java.logging,java.management,java.security.jgss,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.unsupported,jdk.charsets,jdk.localedata,jdk.zipfs --include-locales=de,en
cp -r build/app "$T/usr/lib/rekorder"
python3 packaging/libs.py "cache/apt-$A/root" "$T/usr/lib/mpv"
# Lizenzen und Herkunft aller mitgelieferten Pakete
for r in "cache/apt-$A" cache/apt-fonts; do
    for d in "$r"/root/usr/share/doc/*/; do n=$(basename "$d"); [ -f "$d/copyright" ] && install -Dm644 "$d/copyright" "$T/usr/share/doc/$n/copyright"; done
    for f in "$r"/var/cache/apt/archives/*.deb; do dpkg-deb -W --showformat='${Package} ${Version} (Quelle: ${source:Package} ${source:Version})\n' "$f"; done
done | sort -u > "$T/usr/share/doc/PAKETE.txt"
cp packaging/LIZENZEN.txt "$T/usr/share/doc/"
cp packaging/AppRun "$T/AppRun"; chmod 755 "$T/AppRun"
cp packaging/mediathek-rekorder.desktop "$T/"; cp packaging/mediathek-rekorder.desktop "$T/usr/share/applications/"
cp "$TV/icon-512.png" "$T/mediathek-rekorder.png"; cp "$TV/icon-512.png" "$T/usr/share/icons/hicolor/512x512/apps/mediathek-rekorder.png"
cp "$TV/icon-512.png" "$T/.DirIcon"
O=dist/Mediathek-Rekorder-$V-$A.AppImage
\rm -f "$O"
ARCH=$A APPIMAGE_EXTRACT_AND_RUN=1 cache/appimagetool --no-appstream --comp zstd --runtime-file "cache/runtime-$A" "$T" "$O" >"build/appimage-$A.log" 2>&1 || { tail -20 "build/appimage-$A.log"; exit 1; }
echo "$O $(du -h "$O" | cut -f1)"

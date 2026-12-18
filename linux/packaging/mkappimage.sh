#!/bin/bash
# mkappimage.sh -> dist/Mediathek-Rekorder-VERSION-x86_64.AppImage (mit eingebautem Java via jlink)
# Benötigt: JDK 17+ (jlink), appimagetool (https://github.com/AppImage/appimagetool) im PATH oder als APPIMAGETOOL
set -eo pipefail
cd "$(dirname "$0")/.."
V=$(cat VERSION)
[ -f build/mediathek-rekorder.jar ] || ./build.sh
A=build/AppDir
rm -rf $A && mkdir -p $A/usr/share/mediathek-rekorder $A/usr/share/applications $A/usr/share/icons/hicolor/512x512/apps dist
jlink --add-modules java.base,java.desktop,java.logging,java.security.jgss,jdk.crypto.ec,java.naming \
    --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output $A/usr/jre
cp build/mediathek-rekorder.jar $A/usr/share/mediathek-rekorder/
cp res/icon-512.png $A/mediathek-rekorder.png
cp res/icon-512.png $A/usr/share/icons/hicolor/512x512/apps/mediathek-rekorder.png
cp packaging/mediathek-rekorder.desktop $A/
cp packaging/mediathek-rekorder.desktop $A/usr/share/applications/
install -m 755 packaging/appimage/AppRun $A/AppRun
ARCH=x86_64 ${APPIMAGETOOL:-appimagetool} --appimage-extract-and-run $A dist/Mediathek-Rekorder-$V-x86_64.AppImage

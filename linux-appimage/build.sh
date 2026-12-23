#!/bin/bash
# Baut aus dem unveränderten Quelltext der TV-App (../android-tv bzw. ../mediathek-tv) die AppImages für x86_64 und aarch64.
#   ./build.sh         beide AppImages       ./build.sh jar    nur das Programm (build/app)
set -eo pipefail
cd "$(dirname "$0")"
export TV=${TV:-$([ -d ../mediathek-tv ] && echo ../mediathek-tv || echo ../android-tv)}
V=$(sed -n 's/.*versionName="\([^"]*\)".*/\1/p' "$TV/AndroidManifest.xml")
[ -f cache/apt-fonts/fertig ] || ./fetch.sh
JDK=$PWD/cache/jdk-x86_64
rm -rf build && mkdir -p build/classes build/app/lib build/app/fonts
cp libs/*.jar "$TV"/libs/jsch-*.jar "$TV"/libs/android-mail-*.jar "$TV"/libs/android-activation-*.jar build/app/lib/
R=$(find "$TV/build/gen" -name R.java 2>/dev/null | head -1)
[ -n "$R" ] || { echo "Zuerst $TV/build.sh ausführen (erzeugt R.java)"; exit 1; }
find shim/src "$TV/src" -name '*.java' > build/quellen; echo "$R" >> build/quellen
"$JDK/bin/javac" -encoding UTF-8 --release 17 -nowarn -Xlint:none -Xmaxerrs 400 -cp "$(ls build/app/lib/*.jar | paste -sd:)" -d build/classes @build/quellen 2>&1 | { grep -v '^Note' || true; }
[ -f build/classes/de/mediathek/rekorder/HomeActivity.class ] || exit 1
mkdir -p build/classes/res build/classes/assets
cp -r "$TV"/assets/. build/classes/assets/
cp "$TV"/res/drawable-nodpi/*.png "$TV"/res/drawable-xhdpi/*.png build/classes/res/
cp "$TV/icon-512.png" build/classes/icon.png
"$JDK/bin/jar" cfe build/app/lib/rekorder.jar linux.Main -C build/classes .
F=cache/apt-fonts/root/usr/share/fonts/truetype
cp $F/roboto/unhinted/RobotoTTF/Roboto-{Regular,Bold,Light}.ttf $F/dejavu/DejaVuSans{,Mono}.ttf $F/noto/NotoSans{,Symbols,Symbols2}-Regular.ttf $F/ancient-scripts/Symbola_hint.ttf build/app/fonts/
cp packaging/fonts.conf build/app/fonts/
echo "$V" > build/app/version
echo "Programm gebaut (Version $V)"
[ "$1" = jar ] && exit 0
for A in x86_64 aarch64; do packaging/appimage.sh "$V" "$A"; done
ls -la dist

#!/bin/bash
# Baut MediathekRekorder.apk ohne Gradle (aapt2 + javac + R8 + apksigner)
set -eo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_SDK:-$HOME/android-sdk}
BT=$SDK/build-tools/35.0.0
JAR=$SDK/platforms/android-35/android.jar
KS=${KEYSTORE:-rekorder.keystore}
rm -rf build && mkdir -p build/res build/gen build/classes build/dex build/libs
# Bibliotheken ohne META-INF (Multi-Release-Klassen/Signaturen stören R8)
for j in libs/*.jar; do
    d=build/libs/$(basename $j .jar); mkdir -p $d
    (cd $d && unzip -q -o ../../../$j -x 'META-INF/*' '*module-info.class' 2>/dev/null || true)
    (cd $d && zip -q -r ../$(basename $j) .)
done
LIBS=$(ls build/libs/*.jar | paste -sd:)
[ -f icon-512.png ] || python3 mkicon.py
$BT/aapt2 compile --dir res -o build/res/res.zip
# assets/: mdk-urls.txt (Adressen für „mdk“/„HBV“)
$BT/aapt2 link -o build/app.apk -I $JAR --manifest AndroidManifest.xml -A assets --java build/gen build/res/res.zip
javac -encoding UTF-8 -source 11 -target 11 -nowarn -Xlint:-options -classpath $JAR:$LIBS -d build/classes $(find src build/gen -name '*.java') 2>&1 | { grep -v '^Hinweis' || true; }
(cd build/classes && zip -q -r ../app-classes.jar .)
# R8 entfernt ungenutzte Teile von ExoPlayer/Guava (APK viel kleiner); nichts wird umbenannt
java -Xmx2g -cp $BT/lib/d8.jar com.android.tools.r8.R8 --release --min-api 26 --lib $JAR \
    --pg-conf proguard.pro --pg-conf libs/media3-rules.pro --output build/dex build/app-classes.jar build/libs/*.jar \
    2>build/r8.log || { cat build/r8.log; exit 1; }
(cd build/dex && zip -q ../app.apk classes*.dex)
# FFmpeg-Tondecoder (libs/jni/<abi>/*.so) als lib/<abi>/ ins APK
mkdir -p build/native/lib && cp -r libs/jni/* build/native/lib/
(cd build/native && zip -q -r ../app.apk lib)
$BT/zipalign -f -p 4 build/app.apk build/aligned.apk
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -storepass rekorder -keypass rekorder -alias rekorder -keyalg RSA \
        -keysize 2048 -validity 20000 -dname "CN=Mediathek Rekorder" >/dev/null 2>&1
fi
$BT/apksigner sign --ks "$KS" --ks-pass pass:rekorder --out MediathekRekorder.apk build/aligned.apk
$BT/apksigner verify MediathekRekorder.apk && ls -la MediathekRekorder.apk

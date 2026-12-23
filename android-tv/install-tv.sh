#!/bin/bash
# Installiert die App auf dem Google TV.
#   ./install-tv.sh <Verbindungs-Port>                      (schon gekoppelt)
#   ./install-tv.sh <Verbindungs-Port> <Kopplungs-Port> <Code>
# Ports/Code: Einstellungen > System > Entwickleroptionen > Kabelloses Debugging
set -e
cd "$(dirname "$0")"
TV=${TV:-192.168.0.121}
[ -n "$1" ] || { sed -n '2,5p' "$0"; exit 1; }
[ -z "$3" ] || adb pair "$TV:$2" "$3"
adb connect "$TV:$1"
adb -s "$TV:$1" wait-for-device
adb -s "$TV:$1" install -r --no-incremental MediathekRekorder.apk
# adb legt Updates wieder intern ab: nur für den Hauptnutzer installieren und auf den USB-Speicher (falls vorhanden) verschieben
adb -s "$TV:$1" shell pm uninstall --user 10 de.mediathek.rekorder >/dev/null 2>&1 || true
VOL=$(adb -s "$TV:$1" shell sm list-volumes private | awk '/mounted/ && $3!="null" {print $3; exit}')
[ -z "$VOL" ] || adb -s "$TV:$1" shell pm move-package de.mediathek.rekorder "$VOL" || true
# Im Standby weiter übertragen dürfen
adb -s "$TV:$1" shell dumpsys deviceidle whitelist +de.mediathek.rekorder
adb -s "$TV:$1" shell pm grant de.mediathek.rekorder android.permission.POST_NOTIFICATIONS || true
adb -s "$TV:$1" shell am start -n de.mediathek.rekorder/.HomeActivity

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
adb -s "$TV:$1" install -r MediathekRekorder.apk
# Im Standby weiter übertragen dürfen
adb -s "$TV:$1" shell dumpsys deviceidle whitelist +de.mediathek.rekorder
adb -s "$TV:$1" shell pm grant de.mediathek.rekorder android.permission.POST_NOTIFICATIONS || true
adb -s "$TV:$1" shell am start -n de.mediathek.rekorder/.HomeActivity

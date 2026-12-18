#!/bin/bash
# mkdeb.sh VERSION ARCH  -> dist/mediathek-rekorder_VERSION_ARCH.deb
set -eo pipefail
cd "$(dirname "$0")/.."
V=$1; A=$2
R=build/deb-$A
rm -rf $R && mkdir -p $R/DEBIAN $R/usr/bin $R/usr/share/mediathek-rekorder $R/usr/share/applications \
    $R/usr/share/icons/hicolor/512x512/apps $R/usr/share/icons/hicolor/128x128/apps $R/usr/share/doc/mediathek-rekorder
install -m 755 packaging/mediathek-rekorder packaging/mediathek-apps packaging/mediathek-cec $R/usr/bin/
mkdir -p $R/usr/lib/systemd/system
install -m 644 packaging/mediathek-cec.service $R/usr/lib/systemd/system/
mkdir -p $R/etc/xdg/autostart
install -m 644 packaging/mediathek-apps.desktop $R/etc/xdg/autostart/
install -m 644 build/mediathek-rekorder.jar $R/usr/share/mediathek-rekorder/
install -m 644 packaging/mediathek-rekorder.desktop $R/usr/share/applications/
install -m 644 res/icon-512.png $R/usr/share/icons/hicolor/512x512/apps/mediathek-rekorder.png
convert res/icon-512.png -resize 128x128 $R/usr/share/icons/hicolor/128x128/apps/mediathek-rekorder.png
install -m 644 README.md $R/usr/share/doc/mediathek-rekorder/
mkdir -p $R/usr/lib/udev/hwdb.d
install -m 644 packaging/70-firetv-remote.hwdb $R/usr/lib/udev/hwdb.d/
mkdir -p $R/usr/lib/udev/rules.d
install -m 644 packaging/70-firetv-remote.rules $R/usr/lib/udev/rules.d/
SIZE=$(du -sk $R/usr | cut -f1)
cat > $R/DEBIAN/control <<CTL
Package: mediathek-rekorder
Version: $V
Architecture: $A
Maintainer: Mediathek Rekorder <root@localhost>
Installed-Size: $SIZE
Depends: default-jre (>= 2:1.17) | openjdk-21-jre | openjdk-17-jre | java17-runtime, mpv, fonts-dejavu-core, xdotool, v4l-utils, python3, x11-xserver-utils
Suggests: vlc
Section: video
Priority: optional
Description: Mediathek-Filme suchen, aufnehmen und abspielen (Fernbedienung)
 Sucht auf mediathekviewweb.de, speichert Filme direkt per SFTP auf ein
 Netzlaufwerk (oder lokal), spielt Aufnahmen, Live-Sender, HbbTV-Inhalte und
 Enigma2-Receiver mit mpv ab. Bedienung komplett mit Pfeiltasten/OK/Zurück.
CTL
cat > $R/DEBIAN/postinst <<'PI'
#!/bin/sh
set -e
command -v gtk-update-icon-cache >/dev/null && gtk-update-icon-cache -q /usr/share/icons/hicolor 2>/dev/null || true
command -v update-desktop-database >/dev/null && update-desktop-database -q 2>/dev/null || true
# Tastenbelegung der Fire-TV-Fernbedienung aktivieren
command -v systemd-hwdb >/dev/null && systemd-hwdb update 2>/dev/null && udevadm control --reload 2>/dev/null; udevadm trigger -s input -s hidraw 2>/dev/null || true
# Soft-Standby per HDMI-CEC (Fernseher aus -> Box schläft)
if [ -d /run/systemd/system ]; then systemctl daemon-reload; systemctl enable mediathek-cec.service >/dev/null 2>&1; systemctl restart mediathek-cec.service 2>/dev/null; fi
exit 0
PI
chmod 755 $R/DEBIAN/postinst
cat > $R/DEBIAN/postrm <<'PR'
#!/bin/sh
command -v systemd-hwdb >/dev/null && systemd-hwdb update 2>/dev/null; udevadm control --reload 2>/dev/null || true
[ -d /run/systemd/system ] && systemctl daemon-reload 2>/dev/null
exit 0
PR
cat > $R/DEBIAN/prerm <<'PM'
#!/bin/sh
[ "$1" = remove ] && [ -d /run/systemd/system ] && { systemctl stop mediathek-cec.service; systemctl disable mediathek-cec.service; } 2>/dev/null
exit 0
PM
chmod 755 $R/DEBIAN/postrm $R/DEBIAN/prerm
mkdir -p dist
dpkg-deb --root-owner-group --build $R dist/mediathek-rekorder_${V}_${A}.deb >/dev/null

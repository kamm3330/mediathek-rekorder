#!/bin/bash
# Lädt alles, was in die AppImages kommt, nach cache/ (einmalig).
set -eo pipefail
cd "$(dirname "$0")"
mkdir -p cache libs
get() { [ -s "$2" ] || { echo "lade $2"; curl -fsSL --retry 3 -o "$2.tmp" "$1" && mv "$2.tmp" "$2"; }; }
MVN=https://repo1.maven.org/maven2
get "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse" cache/jdk-x86_64.tar.gz
get "https://api.adoptium.net/v3/binary/latest/17/ga/linux/aarch64/jdk/hotspot/normal/eclipse" cache/jdk-aarch64.tar.gz
get https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage cache/appimagetool
get https://github.com/AppImage/type2-runtime/releases/download/continuous/runtime-x86_64 cache/runtime-x86_64
get https://github.com/AppImage/type2-runtime/releases/download/continuous/runtime-aarch64 cache/runtime-aarch64
chmod +x cache/appimagetool
for a in x86_64 aarch64; do [ -d cache/jdk-$a ] || { mkdir -p cache/jdk-$a.tmp && tar xzf cache/jdk-$a.tar.gz -C cache/jdk-$a.tmp --strip-components=1 && mv cache/jdk-$a.tmp cache/jdk-$a; }; done
P=$MVN/org/apache/pdfbox V=2.0.32
get $P/pdfbox/$V/pdfbox-$V.jar libs/pdfbox-$V.jar
get $P/fontbox/$V/fontbox-$V.jar libs/fontbox-$V.jar
get $MVN/commons-logging/commons-logging/1.2/commons-logging-1.2.jar libs/commons-logging-1.2.jar
T=$MVN/com/twelvemonkeys TV=3.12.0
for m in common/common-lang common/common-io common/common-image imageio/imageio-core imageio/imageio-metadata imageio/imageio-webp imageio/imageio-jpeg; do
  get $T/$m/$TV/$(basename $m)-$TV.jar libs/$(basename $m)-$TV.jar; done

get $MVN/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar libs/android-json.jar
get $MVN/com/github/weisj/jsvg/1.6.1/jsvg-1.6.1.jar libs/jsvg-1.6.1.jar

# Pakete mit apt holen, ohne etwas am System zu ändern (eigenes Wurzelverzeichnis)
aptroot() { # Name Arch Quellen... ; Pakete in $PK
  local n=$1 arch=$2 R=$PWD/cache/apt-$1; shift 2
  [ -f "$R/fertig" ] && return
  \rm -rf "$R"; mkdir -p "$R"/{etc/apt/apt.conf.d,etc/apt/preferences.d,var/lib/apt/lists/partial,var/cache/apt/archives/partial,var/lib/dpkg}
  : > "$R/var/lib/dpkg/status"; printf '%s\n' "$@" > "$R/etc/apt/sources.list"
  local o=(-o Dir="$R" -o Dir::State::status="$R/var/lib/dpkg/status" -o APT::Architecture=$arch -o APT::Architectures::=$arch
    -o APT::Install-Recommends=false -o APT::Sandbox::User=root -o Dir::Etc::sourceparts=/dev/null)
  apt-get "${o[@]}" update
  apt-get "${o[@]}" -y --download-only install $PK
  mkdir -p "$R/root"; for d in "$R"/var/cache/apt/archives/*.deb; do dpkg-deb -x "$d" "$R/root"; done
  touch "$R/fertig"
}
K=cache/keys; mkdir -p $K
get "https://keyserver.ubuntu.com/pks/lookup?op=get&search=0xF6ECB3762474EDA9D21B7022871920D1991BC93C" $K/ubuntu.asc
PK="mpv libxtst6 libxi6" aptroot x86_64 amd64 \
  "deb [signed-by=$PWD/$K/ubuntu.asc] http://archive.ubuntu.com/ubuntu jammy main universe" \
  "deb [signed-by=$PWD/$K/ubuntu.asc] http://archive.ubuntu.com/ubuntu jammy-updates main universe"
D=/usr/share/keyrings/debian-archive-keyring.gpg
PK="mpv libxtst6 libxi6" aptroot aarch64 arm64 \
  "deb [signed-by=$D] http://deb.debian.org/debian bookworm main" \
  "deb [signed-by=$D] http://deb.debian.org/debian bookworm-updates main" \
  "deb [signed-by=$D] http://security.debian.org/debian-security bookworm-security main"
PK="fonts-roboto-unhinted fonts-dejavu-core fonts-noto-core fonts-symbola" aptroot fonts amd64 "deb [signed-by=$D] http://deb.debian.org/debian bookworm main"
ls -la cache libs

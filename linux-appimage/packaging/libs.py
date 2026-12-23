#!/usr/bin/env python3
"""Sammelt mpv und alle benötigten Bibliotheken aus einem entpackten Paketbaum: libs.py <root> <ziel>"""
import os, re, shutil, subprocess, sys
root, ziel = sys.argv[1:3]
# glibc kommt immer vom System
NIE = re.compile(r'^(ld-linux.*|libc|libm|libdl|libpthread|librt|libresolv|libutil|libnsl|libanl|libmvec|libBrokenLocale|libthread_db|libnss_.*)\.so')
# gehört zu System, Grafiktreiber oder Tonserver: nur benutzen, wenn der Rechner sie nicht hat
SYSTEM = re.compile(r'^lib(stdc\+\+|gcc_s|GL|EGL|GLX|GLdispatch|OpenGL|GLES.*|gbm|drm.*|X.*|x.*xcb.*|xcb.*|xkb.*|wayland.*|asound|fontconfig|freetype|harfbuzz|fribidi|z|zstd|lzma|bz2|expat|ffi|xml2|icu.*|elf|tinfo|edit|bsd|md|sensors|pciaccess|glapi|vulkan|cap|systemd|udev|mount|blkid|selinux|dbus-1|glib-2\.0|gobject-2\.0|gio-2\.0|gmodule-2\.0|pcre.*|uuid|gpg-error|gcrypt|lz4|png16|graphite2|brotli.*|va|va-.*|vdpau|pulse.*|pipewire.*|jack|sndio|ICE|SM|OpenCL|apparmor|sndfile|FLAC|ogg|vorbis.*|opus|asyncns)\.so')
wo = {}
for d, _, fs in os.walk(root):
    if '/lib' not in d: continue
    for f in fs:
        if '.so' in f and '/dri' not in d and 'vdpau' not in os.path.basename(d): wo.setdefault(f, []).append(os.path.join(d, f))
def kandidat(n):
    l = [p for p in wo.get(n, []) if os.path.exists(p) or os.path.islink(p)]
    l.sort(key=lambda p: (('/blas/' not in p and '/lapack/' not in p), len(p)))
    return l[0] if l else None
def echt(p):
    for _ in range(9):
        if not os.path.islink(p): return p
        t = os.readlink(p)
        p = root + t if t.startswith('/') else os.path.join(os.path.dirname(p), t)
    return p
def braucht(p):
    o = subprocess.run(['readelf', '-d', p], capture_output=True, text=True).stdout
    return re.findall(r'\(NEEDED\).*\[(.+?)\]', o)
shutil.rmtree(ziel, ignore_errors=True)
os.makedirs(ziel + '/lib'); os.makedirs(ziel + '/system'); os.makedirs(ziel + '/bin')
mpv = root + '/usr/bin/mpv'
shutil.copy2(mpv, ziel + '/bin/mpv')
# dazu, was Javas Oberfläche braucht
offen, fertig, fehlt = braucht(mpv) + ['libX11.so.6', 'libXext.so.6', 'libXi.so.6', 'libXrender.so.1', 'libXtst.so.6', 'libfontconfig.so.1'], set(), []
while offen:
    n = offen.pop()
    if n in fertig or NIE.match(n): continue
    fertig.add(n)
    p = kandidat(n)
    if not p or not os.path.exists(echt(p)): fehlt.append(n); continue
    p = echt(p)
    if SYSTEM.match(n):
        os.makedirs(f'{ziel}/system/{n}'); shutil.copy2(p, f'{ziel}/system/{n}/{n}')
    else: shutil.copy2(p, f'{ziel}/lib/{n}')
    offen += braucht(p)
print(f'{len(os.listdir(ziel+"/lib"))} eigene, {len(os.listdir(ziel+"/system"))} Ersatz-Bibliotheken')
if fehlt: sys.exit('FEHLT: ' + ' '.join(sorted(fehlt)))

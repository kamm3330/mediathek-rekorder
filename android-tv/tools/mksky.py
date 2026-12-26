#!/usr/bin/env python3
"""Erzeugt assets/sky.bin (Sterne bis 6 mag, Sternbilder, Milchstraße) aus den Daten von d3-celestial
(github.com/ofrohn/d3-celestial, BSD-3-Clause, (c) 2015 Olaf Frohn).
Aufruf: mksky.py <Ordner mit stars.6.json starnames.json constellations.json constellations.lines.json mw.json>"""
import json, math, os, struct, sys
import numpy as np
from PIL import Image, ImageChops, ImageDraw

src = sys.argv[1]
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets", "sky.bin")
load = lambda n: json.load(open(os.path.join(src, n), encoding="utf8"))
clean = lambda s: " ".join((s or "").replace("\u2005", " ").replace("\u2009", " ").split())
b = bytearray()
utf = lambda s: struct.pack(">H", len(s.encode())) + s.encode()
pos = lambda c: struct.pack(">ff", math.radians(c[0] % 360), math.radians(c[1]))

names = load("starnames.json")
stars = sorted(load("stars.6.json")["features"], key=lambda f: f["properties"]["mag"])
b += struct.pack(">i", len(stars))
for f in stars:
    p = f["properties"]
    n = names.get(str(f["id"]), {})
    name = clean(n.get("de") or n.get("name"))
    bay = clean(n.get("bayer") or n.get("flam"))
    b += pos(f["geometry"]["coordinates"])
    b += struct.pack(">hh", round(p["mag"] * 100), round(float(p.get("bv") or 0.5) * 100))
    b += utf(name) + utf(bay + " " + n.get("c", "") if bay else "")

lines = {}
for f in load("constellations.lines.json")["features"]:
    lines.setdefault(f["id"], []).extend(f["geometry"]["coordinates"])
cons, seen = [], set()
for f in load("constellations.json")["features"]:
    cons.append((f["id"], clean(f["properties"]["de"]), f["geometry"]["coordinates"], [] if f["id"] in seen else lines.get(f["id"], [])))
    seen.add(f["id"])
b += struct.pack(">i", len(cons))
for i, de, c, ls in cons:
    b += utf(i) + utf(de) + pos(c) + struct.pack(">i", len(ls))
    for l in ls:
        b += struct.pack(">i", len(l)) + b"".join(pos(x) for x in l)

# Milchstraße: Helligkeitsstufen auf gleichmäßig verteilte Punkte (Fibonacci-Kugel) übertragen
W, H = 3600, 1800
level = np.zeros((H, W), np.uint8)
for f in load("mw.json")["features"]:
    m = Image.new("1", (W, H))
    for poly in f["geometry"]["coordinates"]:
        for ring in poly:
            # Rektaszension fortlaufend machen; Ringe rund um den ganzen Himmel über den Südpol schließen
            un = [list(ring[0])]
            for x, y in ring[1:]: un.append([un[-1][0] + (x - un[-1][0] + 180) % 360 - 180, y])
            if abs(un[-1][0] - un[0][0]) > 180: un += [[un[-1][0], -90], [un[0][0], -90]]
            r = Image.new("1", (W, H))
            for off in (-360, 0, 360):
                q = Image.new("1", (W, H))
                ImageDraw.Draw(q).polygon([((x + 180 + off) * 10, (90 - y) * 10) for x, y in un], fill=1)
                r = ImageChops.logical_or(r, q)
            m = ImageChops.logical_xor(m, r)
    level += np.asarray(m, np.uint8)
N, pts = 9000, []
for i in range(N):
    d = math.asin(1 - 2 * (i + .5) / N)
    ra = (i * math.pi * (3 - math.sqrt(5))) % (2 * math.pi)
    x = int(((math.degrees(ra) + 180) % 360) * 10) % W
    y = min(H - 1, int((90 - math.degrees(d)) * 10))
    l = float(level[max(0, y - 8):y + 9, max(0, x - 8):x + 9].mean())
    if l > .3: pts.append((ra, d, min(255, round(l * 50))))
b += struct.pack(">i", len(pts)) + b"".join(struct.pack(">ffB", *p) for p in pts)
open(out, "wb").write(b)
Image.fromarray(level * 50).resize((900, 450)).save(sys.argv[2]) if len(sys.argv) > 2 else None
print(len(stars), "Sterne,", len(cons), "Sternbilder,", len(pts), "Milchstraßen-Punkte,", len(b), "Bytes")

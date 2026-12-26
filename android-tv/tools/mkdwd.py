#!/usr/bin/env python3
"""Stationsliste des DWD (MOSMIX-Stationskatalog, Grad.Minuten) → assets/dwd-stationen.txt: Kennung|Name|Breite|Länge (Dezimalgrad)."""
import os, urllib.request
URL = "https://www.dwd.de/DE/leistungen/met_verfahren_mosmix/mosmix_stationskatalog.cfg?view=nasPublication"
out = []
def deg(s):
    v = float(s); g = int(abs(v)); d = g + round((abs(v) - g) * 100) / 60
    return -d if s.strip().startswith("-") else d
for l in urllib.request.urlopen(URL, timeout=60).read().decode("latin-1").splitlines():
    try: out.append("%s|%s|%.3f|%.3f" % (l[:5].strip(), l[11:31].strip().replace("|", " "), deg(l[32:38]), deg(l[39:46])))
    except ValueError: pass
p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets", "dwd-stationen.txt")
open(p, "w", encoding="utf-8").write("\n".join(out) + "\n")
print(len(out), "Stationen")

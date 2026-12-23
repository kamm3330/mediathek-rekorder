#!/usr/bin/env python3
"""Zeichnet die Kachelbilder der Spiele (res/drawable-nodpi/game_*.png)."""
import os
from PIL import Image, ImageDraw, ImageFont
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "res", "drawable-nodpi"); os.makedirs(OUT, exist_ok=True)
F = lambda s: ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", s)
Z = 480
def new(bg):
    i = Image.new("RGBA", (Z, Z), (0, 0, 0, 0)); d = ImageDraw.Draw(i); d.rounded_rectangle((0, 0, Z-1, Z-1), 56, fill=bg); return i, d
def disc(d, x, y, r, c, o=None): d.ellipse((x-r, y-r, x+r, y+r), fill=c, outline=o, width=8)
def save(i, n): i.resize((240, 240), Image.LANCZOS).save(os.path.join(OUT, "game_" + n + ".png"), optimize=True)
L, D = "#f1e6cf", "#23201e"
i, d = new("#17583a")
for k, (t, c) in enumerate((("K♠", D), ("D♥", "#c81e1e"), ("B♣", D))):
    x, y = 60+k*82, 60+k*55; d.rounded_rectangle((x, y, x+195, y+265), 20, fill="white", outline="#444", width=4); d.text((x+14, y+8), t, font=F(58), fill=c)
d.text((322, 300), "♣", font=F(110), fill=D, anchor="lm"); save(i, "solitaer")
i, d = new("#8a5a35")
for r in range(4):
    for c in range(4):
        if (r+c) % 2 == 0: d.rectangle((40+c*100, 40+r*100, 140+c*100, 140+r*100), fill="#e8d2ae")
for x, y, a, b in ((190, 90, D, "#6b625a"), (390, 90, D, "#6b625a"), (290, 190, D, "#6b625a"), (90, 390-0, L, "#c9b68f"), (190, 290, L, "#c9b68f"), (290, 390, L, "#c9b68f")): disc(d, x, y, 40, a, b)
save(i, "dame")
i, d = new("#c79a5b")
for o in (60, 120, 180): d.rectangle((o, o, Z-o, Z-o), outline="#4a3018", width=9)
for a in ((240, 60, 240, 180), (240, 300, 240, 420), (60, 240, 180, 240), (300, 240, 420, 240)): d.line(a, fill="#4a3018", width=9)
for x, y, c in ((60, 60, L), (240, 60, L), (420, 60, L), (360, 240, D), (120, 360, D), (240, 300, D), (180, 180, L)): disc(d, x, y, 34, c, "#80705a")
save(i, "muehle")
i, d = new("#1f6b5c")
for k, (t, p) in enumerate((("W", 3), ("O", 2), ("R", 1), ("T", 1))):
    x, y = 45+(k % 2)*200, 45+(k//2)*200; d.rounded_rectangle((x, y, x+190, y+190), 22, fill="#f0e2be"); d.text((x+86, y+92), t, font=F(122), fill="#1d1a14", anchor="mm"); d.text((x+164, y+162), str(p), font=F(34), fill="#4b4436", anchor="mm")
save(i, "scrabble")
i, d = new("#ffffff")
for k in range(4): d.line((30+k*140, 30, 30+k*140, 450), fill=D, width=8); d.line((30, 30+k*140, 450, 30+k*140), fill=D, width=8)
for k, t in enumerate("5 7 9 2 8"):
    if t != " ": d.text((100+(k % 3)*140, 100+(k//3)*140), t, font=F(96), fill=D if k % 4 else "#1b62c4", anchor="mm")
save(i, "sudoku")
i, d = new("#1f7a4a")
for k in range(1, 4): d.line((120*k, 0, 120*k, Z), fill="#14573a", width=6); d.line((0, 120*k, Z, 120*k), fill="#14573a", width=6)
for x, y, c in ((1, 1, L), (2, 2, L), (1, 2, D), (2, 1, D), (3, 0, L), (0, 2, D), (2, 3, D)): disc(d, 60+120*x, 60+120*y, 48, c)
save(i, "reversi")
i, d = new("#8c2f39")
for x, y, pips in ((45, 45, (0, 2, 4, 6, 8)), (235, 235, (0, 2, 3, 5, 6, 8))):
    d.rounded_rectangle((x, y, x+200, y+200), 34, fill="#fafaf5")
    for n in pips: disc(d, x+46+n % 3*54, y+46+n//3*54, 20, D)
save(i, "yacht")
i, d = new("#6f6459")
for k, (t, c, f) in enumerate((("2", "#eee4da", "#6b6157"), ("0", "#f2b179", "white"), ("4", "#f65e3b", "white"), ("8", "#edc22e", "white"))):
    x, y = 35+(k % 2)*210, 35+(k//2)*210; d.rounded_rectangle((x, y, x+200, y+200), 22, fill=c); d.text((x+100, y+100), t, font=F(130), fill=f, anchor="mm")
save(i, "2048")

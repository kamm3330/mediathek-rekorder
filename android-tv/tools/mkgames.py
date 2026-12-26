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

def box(d, x, y, s, c): d.rounded_rectangle((x+2, y+2, x+s-2, y+s-2), 9, fill=c)
i, d = new("#10161d")
for x, y, c in ((3, 1, "#b065e0"), (2, 2, "#b065e0"), (3, 2, "#b065e0"), (4, 2, "#b065e0"), (0, 5, "#f0963a"), (0, 6, "#f0963a"), (1, 6, "#f0963a"), (2, 6, "#5cc95a"), (3, 6, "#5cc95a"), (3, 5, "#5cc95a"), (4, 5, "#5cc95a"),
                (5, 6, "#f2cf3b"), (6, 6, "#f2cf3b"), (5, 5, "#f2cf3b"), (6, 5, "#f2cf3b"), (4, 6, "#e8504a")): box(d, 30+x*60, 30+y*60, 60, c)
save(i, "tetris")
i, d = new("#0b0f14")
P = lambda x, y, z: (240+(x-2.5)*86/(1+z*.16), 240+(y-2.5)*86/(1+z*.16))
for z in range(0, 9, 2): d.rectangle(P(0, 0, z)+P(5, 5, z), outline="#2e8b5a", width=4)
for k in range(6):
    for a, b in (((k, 0), (k, 0)), ((k, 5), (k, 5)), ((0, k), (0, k)), ((5, k), (5, k))): d.line(P(*a, 0)+P(*b, 8), fill="#2e8b5a", width=4)
for x, y, c in ((0, 4, "#4a72e8"), (1, 4, "#4a72e8"), (0, 3, "#4a72e8"), (4, 4, "#4a72e8"), (4, 0, "#38b45a")): d.rectangle(P(x, y, 7)+P(x+1, y+1, 7), fill=c)
for x, y in ((1, 1), (2, 1), (3, 1), (2, 2)): d.rectangle(P(x, y, 1)+P(x+1, y+1, 1), fill="#e8504a", outline="white", width=6)
save(i, "blockout")
i, d = new("#05070c")
d.rounded_rectangle((24, 24, 456, 456), 40, outline="#2f5bff", width=10)
d.pieslice((60, 140, 240, 320), 35, 325, fill="#ffd83b")
for x in (265, 315): disc(d, x, 230, 11, "#ffd9b0")
d.pieslice((345, 160, 435, 250), 180, 360, fill="#ff3b30"); d.polygon(((345, 204), (435, 204), (435, 300), (420, 280), (405, 300), (390, 280), (375, 300), (360, 280), (345, 300)), fill="#ff3b30")
for x in (370, 410): disc(d, x, 208, 14, "white"); disc(d, x-5, 208, 7, "#1b2bc0")
save(i, "pacman")
i, d = new("#05070c")
def shape(p, c, w): d.line(p+(p[0], p[1]), fill=c, width=w, joint="curve")
shape(((70, 90), (150, 50), (215, 85), (225, 160), (165, 200), (125, 175), (75, 185), (45, 135)), "#e4f2ff", 8)
shape(((350, 90), (400, 70), (435, 110), (415, 155), (365, 160), (335, 125)), "#e4f2ff", 8)
shape(((330, 330), (385, 310), (425, 345), (410, 410), (350, 420), (315, 380)), "#e4f2ff", 8)
shape(((245, 230), (205, 390), (180, 350), (125, 350)), "#8fe3ff", 9)
for k in range(3): disc(d, 262+k*17, 195-k*62, 7, "white")
save(i, "asteroids")
i, d = new("#05070c")
def alien(x, y, s, c):
    for r, t in enumerate(("..#.....#..", "#..#...#..#", "#.#######.#", "###.###.###", "###########", ".#########.", "..#.....#..", ".#.......#.")):
        for k, q in enumerate(t):
            if q == "#": d.rectangle((x+k*s, y+r*s, x+k*s+s, y+r*s+s), fill=c)
alien(108, 60, 24, "#7beb6b"); d.line((240, 290, 240, 350), fill="white", width=10)
d.rounded_rectangle((165, 390, 315, 440), 12, fill="#8fe3ff"); d.rectangle((225, 365, 255, 395), fill="#8fe3ff")
save(i, "invaders")

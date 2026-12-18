#!/usr/bin/env python3
"""Erzeugt die Sender-Knöpfe res/drawable-xhdpi/live_*.png (eigene Schriftbilder, keine Original-Logos)."""
from PIL import Image, ImageDraw, ImageFont
import os

S = 4  # Überabtastung für glatte Kanten
SIZE = 96
BOLD = "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"
# Datei, Hintergrund, Schriftfarbe, Text, Anteil der Breite
LOGOS = [
    ("ard", "#00205B", "#FFFFFF", "1", 0.42),
    ("zdf", "#FA7D19", "#FFFFFF", "ZDF", 0.78),
    ("zdfneo", "#1E2A33", "#FA7D19", "neo", 0.74),
    ("zdfinfo", "#1E2A33", "#FFFFFF", "info", 0.74),
    ("3sat", "#E3001B", "#FFFFFF", "3sat", 0.80),
    ("arte", "#FA481C", "#111111", "arte", 0.80),
    ("hr", "#0069B4", "#FFFFFF", "hr", 0.60),
]
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "res", "drawable-xhdpi")
os.makedirs(out, exist_ok=True)
for name, bg, fg, text, share in LOGOS:
    n = SIZE * S
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, n - 1, n - 1], radius=14 * S, fill=bg)
    size = 10
    while True:  # größte Schrift, die in die gewünschte Breite/Höhe passt
        f = ImageFont.truetype(BOLD, size + 4)
        b = d.textbbox((0, 0), text, font=f)
        if b[2] - b[0] > n * share or b[3] - b[1] > n * 0.62:
            break
        size += 4
    f = ImageFont.truetype(BOLD, size)
    b = d.textbbox((0, 0), text, font=f)
    d.text(((n - (b[2] - b[0])) / 2 - b[0], (n - (b[3] - b[1])) / 2 - b[1]), text, font=f, fill=fg)
    if name == "ard":  # kleiner Zusatz unter der 1
        sf = ImageFont.truetype(BOLD, 15 * S)
        sb = d.textbbox((0, 0), "ARD", font=sf)
        d.text(((n - (sb[2] - sb[0])) / 2 - sb[0], n - 22 * S), "ARD", font=sf, fill=fg)
    im.resize((SIZE, SIZE), Image.LANCZOS).save(os.path.join(out, "live_" + name + ".png"))
    print("live_" + name + ".png")

#!/usr/bin/env python3
"""Erzeugt die weißen Menü-Symbole (res/drawable-xhdpi/ic_*.png) aus FontAwesome 4 (Paket fonts-font-awesome)."""
import os
from PIL import Image, ImageDraw, ImageFont

FONT = "/usr/share/fonts/truetype/font-awesome/fontawesome-webfont.ttf"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "res", "drawable-xhdpi")
ICONS = {
    "tv": 0xf26c, "live": 0xf1eb, "mediathek": 0xf03d, "hbv": 0xf192, "epg": 0xf073, "history": 0xf1da,
    "fav": 0xf005, "video1": 0xf008, "video2": 0xf0a0, "radio": 0xf001, "podcast": 0xf2ce, "rss": 0xf09e,
    "settings": 0xf013, "search": 0xf002, "power": 0xf011, "timer": 0xf017, "rec": 0xf03d, "channels": 0xf00a,
    "folder": 0xf07c, "play": 0xf04b, "pictures": 0xf03e, "offtimer": 0xf186, "help": 0xf059,
    "instapaper": 0xf02e, "fullscreen": 0xf065, "playlist": 0xf0cb, "games": 0xf11b, "apps": 0xf009, "note": 0xf044, "stop": 0xf04d, "dlf": 0xf130, "magazine": 0xf02d, "news": 0xf1ea, "topics": 0xf02c, "user": 0xf007, "broadcast": 0xf012, "pdf": 0xf1c1, "chart": 0xf201, "weather": 0xf0c2, "wiki": 0xf266, "dlna": 0xf0e8,
    "tagesschau": 0xf0a1, "calendar": 0xf274, "youtube": 0xf16a, "mail": 0xf0e0, "web": 0xf0ac, "home": 0xf015, "map": 0xf279, "globe": 0xf0ac,
    "money": 0xf153, "sport": 0xf1e3, "science": 0xf0c3, "detective": 0xf21b, "fire": 0xf06d, "laugh": 0xf118, "car": 0xf1b9, "paw": 0xf1b0,
    "bulb": 0xf0eb, "star": 0xf005, "people": 0xf0c0, "game": 0xf11b, "inland": 0xf19c, "blog": 0xf0e6, "sky": 0xf135,
    "math": 0xf1ec, "earth": 0xf185, "dict": 0xf1ab, "maps": 0xf279, "kino": 0xf145, "nature": 0xf06c, "translate": 0xf0ec, "toggle_on": 0xf205, "toggle_off": 0xf204, "paste": 0xf0ea,
    "bold": 0xf032, "italic": 0xf033, "underline": 0xf0cd, "strike": 0xf0cc, "left": 0xf036, "center": 0xf037, "right": 0xf038, "bullets": 0xf0ca,
    "numbers": 0xf0cb, "undo": 0xf0e2, "redo": 0xf01e, "print": 0xf02f, "trash": 0xf1f8, "plus": 0xf067, "color": 0xf1fc, "select": 0xf246, "font": 0xf031,
}

def main():
    font = ImageFont.truetype(FONT, 88)
    for name, cp in ICONS.items():
        img = Image.new("RGBA", (112, 112), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        ch = chr(cp)
        l, t, r, b = d.textbbox((0, 0), ch, font=font)
        d.text(((112 - (r - l)) / 2 - l, (112 - (b - t)) / 2 - t), ch, font=font, fill=(255, 255, 255, 255))
        img.save(os.path.join(OUT, "ic_" + name + ".png"), optimize=True)
    print(len(ICONS), "Symbole geschrieben")

if __name__ == "__main__":
    main()

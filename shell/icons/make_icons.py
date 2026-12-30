"""Draws the Sinduk Explorer-menu icons (blue/gold, readable on light and dark menus) and writes multi-size .ico files.
Run: python3 make_icons.py  (needs Pillow)"""
from PIL import Image, ImageDraw, ImageFont
import os
S = 256
BLUE = (37, 99, 235, 255); BLUE2 = (59, 130, 246, 255); GOLD = (251, 191, 36, 255); DARK = (30, 64, 175, 255)
GREEN = (22, 163, 74, 255); WHITE = (255, 255, 255, 255)
here = os.path.dirname(os.path.abspath(__file__))

def chest(d, x0, y0, x1, y1):
    d.rounded_rectangle((x0, y0, x1, y1), radius=(x1 - x0) // 7, fill=BLUE, outline=DARK, width=8)
    h = y0 + (y1 - y0) * 0.38
    d.rectangle((x0 + 4, h - 6, x1 - 4, h + 6), fill=GOLD)
    w = (x1 - x0)
    for fx in (0.25, 0.75):
        cx = x0 + w * fx; d.rectangle((cx - 6, y0 + 4, cx + 6, y1 - 4), fill=GOLD)

def folder(d, x0, y0, x1, y1):
    w = x1 - x0
    d.rounded_rectangle((x0, y0, x0 + w * 0.45, y0 + 40), radius=12, fill=GOLD)
    d.rounded_rectangle((x0, y0 + 22, x1, y1), radius=18, fill=(245, 170, 20, 255), outline=(180, 110, 0, 255), width=6)

def arrow_down(d, cx, y0, y1, col=BLUE, w=26):
    d.rectangle((cx - w / 2, y0, cx + w / 2, y1 - 40), fill=col)
    d.polygon([(cx - 52, y1 - 50), (cx + 52, y1 - 50), (cx, y1)], fill=col)

def plus(d, cx, cy, r, col=GREEN):
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=col, outline=WHITE, width=10)
    t = r * 0.18; L = r * 0.55
    d.rectangle((cx - L, cy - t, cx + L, cy + t), fill=WHITE); d.rectangle((cx - t, cy - L, cx + t, cy + L), fill=WHITE)

def badge(d, cx, cy, r, text, col):
    d.rounded_rectangle((cx - r * 1.25, cy - r * 0.8, cx + r * 1.25, cy + r * 0.8), radius=22, fill=col, outline=WHITE, width=8)
    f = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", int(r * 1.05))
    d.text((cx, cy + 2), text, font=f, fill=WHITE, anchor="mm")

def make(name, draw):
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im); draw(d)
    im.save(os.path.join(here, name + ".ico"), sizes=[(16, 16), (20, 20), (24, 24), (32, 32), (40, 40), (48, 48), (64, 64)])
    im.resize((64, 64), Image.LANCZOS).save(os.path.join(here, name + ".png"))

make("extract-here", lambda d: (chest(d, 30, 120, 226, 236), arrow_down(d, 128, 6, 150, DARK, 30)))
make("extract-to", lambda d: (folder(d, 18, 80, 238, 236), arrow_down(d, 128, 6, 190, BLUE, 30)))
def ext_files(d):
    folder(d, 18, 80, 238, 236); arrow_down(d, 100, 6, 170, BLUE, 26)
    for i in range(3): d.ellipse((150 + i * 30 - 11, 190 - 11, 150 + i * 30 + 11, 190 + 11), fill=DARK)
make("extract-files", ext_files)
def test(d):
    d.polygon([(128, 12), (228, 50), (218, 150), (128, 244), (38, 150), (28, 50)], fill=BLUE, outline=DARK)
    d.line([(78, 132), (115, 172), (184, 90)], fill=WHITE, width=30, joint="curve")
make("test", test)
make("add", lambda d: (chest(d, 14, 70, 196, 210), plus(d, 190, 186, 62)))
make("add-zip", lambda d: (chest(d, 14, 40, 200, 170), badge(d, 158, 190, 62, "ZIP", (234, 88, 12, 255))))
make("add-7z", lambda d: (chest(d, 14, 40, 200, 170), badge(d, 158, 190, 62, "7z", GREEN)))

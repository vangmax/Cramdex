#!/usr/bin/env python3
"""Makes branding/social-preview.png (1280 x 640), the picture GitHub shows when the repository link is shared.

Upload it on github.com: Settings -> General -> Social preview. Usage: python3 tools/icon/make_social_preview.py
Needs Inkscape and Pillow, like make_icons.py.
"""
import os, subprocess, tempfile
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FONTS = os.path.join(ROOT, "shared/src/commonMain/composeResources/font")
W, H = 1280, 640
BG, TEXT, SOFT, YELLOW = (29, 43, 58), (255, 255, 255), (190, 202, 214), (255, 216, 77)

with tempfile.TemporaryDirectory() as tmp:
    icon_png = os.path.join(tmp, "icon.png")
    subprocess.run(["inkscape", os.path.join(ROOT, "branding/cramdex-icon.svg"), "--export-type=png",
                    f"--export-filename={icon_png}", "-w", "400", "-h", "400"], check=True, capture_output=True)
    icon = Image.open(icon_png).convert("RGBA")

img = Image.new("RGB", (W, H), BG)
img.paste(icon, (70, (H - 400) // 2), icon)
d = ImageDraw.Draw(img)
bold = lambda s: ImageFont.truetype(os.path.join(FONTS, "atkinson_hyperlegible_bold.ttf"), s)
regular = lambda s: ImageFont.truetype(os.path.join(FONTS, "atkinson_hyperlegible_regular.ttf"), s)
x = 520
d.text((x, 170), "Cramdex", font=bold(112), fill=TEXT)
d.rectangle((x, 305, x + 120, 317), fill=YELLOW)
d.text((x, 345), "Search your own lecture PDFs", font=regular(44), fill=TEXT)
d.text((x, 400), "during an exam, offline.", font=regular(44), fill=TEXT)
d.text((x, 485), "Android  ·  Windows  ·  Linux", font=regular(34), fill=SOFT)
out = os.path.join(ROOT, "branding/social-preview.png")
img.save(out, optimize=True)
print(out)

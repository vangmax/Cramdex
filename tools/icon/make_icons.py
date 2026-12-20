#!/usr/bin/env python3
"""Makes every app icon from branding/cramdex-icon.svg (desktop step 6).

Run from the repository root after changing the SVG:  python3 tools/icon/make_icons.py
Needs Inkscape (renders the SVG) and Pillow (packs .ico and .icns). The results are committed, so a build needs neither.

Android (adaptive icon, minSdk 33):
  app/src/main/res/mipmap-anydpi/ic_launcher.xml          background colour + foreground + monochrome (themed icons)
  app/src/main/res/mipmap-*dpi/ic_launcher_foreground.png the foreground group on the 108 dp grid
  app/src/main/res/mipmap-*dpi/ic_launcher_monochrome.png the same in one colour
  app/src/main/res/values/ic_launcher_background.xml      the fill of the background group
Desktop:
  desktopApp/icons/cramdex.png   512 px, Linux packages
  desktopApp/icons/cramdex.ico   16 to 256 px, Windows
  desktopApp/icons/cramdex.icns  with Apple's margin around the tile, macOS
  desktopApp/src/main/resources/cramdex-icon.png  256 px, the window icon
"""
import copy
import os
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SOURCE = os.path.join(ROOT, "branding", "cramdex-icon.svg")
SVG_NS = "http://www.w3.org/2000/svg"
ET.register_namespace("", SVG_NS)

# Android densities: the adaptive icon layer is 108 dp.
DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
TILE = (18, 18, 72, 72)  # the visible tile in the 108 grid
ICO_SIZES = [16, 20, 24, 32, 40, 48, 64, 128, 256]


def group(tree, gid):
    for el in tree.iter(f"{{{SVG_NS}}}g"):
        if el.get("id") == gid:
            return el
    sys.exit(f"{SOURCE}: no <g id=\"{gid}\">")


def variant(tree, keep, view_box, one_colour=None):
    """A copy of the SVG with only the groups in [keep], the given viewBox, and optionally every paint in one colour."""
    t = copy.deepcopy(tree)
    root = t.getroot()
    for gid in ("background", "foreground"):
        if gid not in keep:
            root.remove(group(t, gid))
    root.set("viewBox", " ".join(str(v) for v in view_box))
    root.attrib.pop("width", None)
    root.attrib.pop("height", None)
    if one_colour:
        for el in root.iter():
            for attr in ("fill", "stroke"):
                if el.get(attr) not in (None, "none"):
                    el.set(attr, one_colour)
    return t


def render(tree, out, size, tmp):
    svg = os.path.join(tmp, "in.svg")
    tree.write(svg, xml_declaration=True, encoding="UTF-8")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    subprocess.run(
        ["inkscape", svg, "--export-type=png", f"--export-filename={out}", f"--export-width={size}", f"--export-height={size}"],
        check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    return out


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


def main():
    tree = ET.parse(SOURCE)
    rect = next(group(tree, "background").iter(f"{{{SVG_NS}}}rect"), None)
    background = (rect.get("fill") if rect is not None else None) or sys.exit("the background group needs a <rect> with a fill")
    res = os.path.join(ROOT, "app", "src", "main", "res")
    icons = os.path.join(ROOT, "desktopApp", "icons")
    with tempfile.TemporaryDirectory() as tmp:
        # Android: the system draws the background colour and cuts the icon shape; we give the layers.
        full_grid = (0, 0, 108, 108)
        for name, scale in DENSITIES.items():
            size = round(108 * scale)
            render(variant(tree, {"foreground"}, full_grid), os.path.join(res, f"mipmap-{name}", "ic_launcher_foreground.png"), size, tmp)
            render(variant(tree, {"foreground"}, full_grid, "#FFFFFF"), os.path.join(res, f"mipmap-{name}", "ic_launcher_monochrome.png"), size, tmp)
        write(os.path.join(res, "values", "ic_launcher_background.xml"),
              f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by tools/icon/make_icons.py from branding/cramdex-icon.svg. -->\n'
              f'<resources>\n    <color name="ic_launcher_background">{background}</color>\n</resources>\n')
        write(os.path.join(res, "mipmap-anydpi", "ic_launcher.xml"),
              '<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by tools/icon/make_icons.py from branding/cramdex-icon.svg. -->\n'
              '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
              '    <background android:drawable="@color/ic_launcher_background" />\n'
              '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
              '    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />\n'
              '</adaptive-icon>\n')

        # Desktop: the whole tile with its rounded corners, transparent around it.
        tile = variant(tree, {"background", "foreground"}, TILE)
        render(tile, os.path.join(icons, "cramdex.png"), 512, tmp)
        render(tile, os.path.join(ROOT, "desktopApp", "src", "main", "resources", "cramdex-icon.png"), 256, tmp)
        # Windows: each size rendered on its own, so the small ones stay sharp.
        images = [Image.open(render(tile, os.path.join(tmp, f"ico-{s}.png"), s, tmp)).convert("RGBA") for s in ICO_SIZES]
        images[-1].save(os.path.join(icons, "cramdex.ico"), sizes=[(s, s) for s in ICO_SIZES], append_images=images[:-1])
        # macOS: Apple's template puts an 824 px tile on a 1024 px canvas.
        margin = 72 * (1024 / 824 - 1) / 2
        mac = variant(tree, {"background", "foreground"}, (18 - margin, 18 - margin, 72 + 2 * margin, 72 + 2 * margin))
        Image.open(render(mac, os.path.join(tmp, "mac.png"), 1024, tmp)).convert("RGBA").save(os.path.join(icons, "cramdex.icns"))
    print("icons written: Android adaptive icon (5 densities), desktop .png, .ico, .icns and window icon")


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Bakes the logo for the engine, the kit, the Android app and the README.

    tools/bake_logo.py colour.png mono.png [plate.png]

The colour logo is the first (fruit on transparent), the monochrome one the
second. Optional plate.png is the brand-board app icon (fruit on the dark
rounded plate) used for the README mark and legacy ``ic_launcher.png``.

Writes:

    assets/logo/mono.alpha      u16 width, u16 height, then alpha bytes, the
                                monochrome logo for the handheld's screens
    assets/logo/colour.rgba     u16 width, u16 height, then RGBA, for the kit
    assets/logo/pocket-native.png
    assets/logo/apricot-native.png (same bake; prefer this name going forward)
    scripts/android/res/mipmap-*/ic_launcher.png and ic_launcher_foreground.png,
                                the adaptive icon's logo

Brand-board source (shipping app icon):

    design/apricot-native/assets/apricot-native-icon.jpg
    → fruit / mono / plate PNGs beside it, then:

    tools/bake_logo.py \\
        design/apricot-native/assets/apricot-native-fruit.png \\
        design/apricot-native/assets/apricot-native-mono.png \\
        design/apricot-native/assets/apricot-native-icon-plate.png
"""
import struct
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
MONO_HEIGHT = 112
COLOUR_HEIGHT = 128
ANDROID = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def sized(image, height):
    return image.resize((round(image.width * height / image.height), height), Image.LANCZOS)


def square(image, side):
    image = image.copy()
    image.thumbnail((side, side), Image.LANCZOS)
    out = Image.new("RGBA", (side, side))
    out.paste(image, ((side - image.width) // 2, (side - image.height) // 2), image)
    return out


def main(colour_png, mono_png, plate_png=None):
    colour = Image.open(colour_png).convert("RGBA")
    mono = Image.open(mono_png).convert("RGBA")
    plate = Image.open(plate_png).convert("RGBA") if plate_png else colour
    out = ROOT / "assets" / "logo"
    out.mkdir(parents=True, exist_ok=True)
    alpha = sized(mono, MONO_HEIGHT).getchannel("A")
    (out / "mono.alpha").write_bytes(struct.pack("<HH", *alpha.size) + alpha.tobytes())
    small = sized(colour, COLOUR_HEIGHT)
    (out / "colour.rgba").write_bytes(struct.pack("<HH", *small.size) + small.tobytes())
    sized(plate, 512).save(out / "pocket-native.png", optimize=True)
    sized(plate, 512).save(out / "apricot-native.png", optimize=True)
    # Brand plate field — same as @color/icon_background in the APK.
    plate_bg = (0x18, 0x17, 0x1C, 255)
    for density, side in ANDROID.items():
        folder = ROOT / "scripts" / "android" / "res" / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        square(plate, side).save(folder / "ic_launcher.png", optimize=True)
        # Adaptive layer is 108 dp. Paint the brand plate onto an opaque field so
        # the plate's own rounded mask does not show as a second frame; fruit
        # fills most of the canvas so launcher masks match the brand-board JPG.
        canvas_side = side * 9 // 4
        canvas = Image.new("RGBA", (canvas_side, canvas_side), plate_bg)
        logo = square(plate, canvas_side * 96 // 108)
        canvas.paste(logo, ((canvas_side - logo.width) // 2,) * 2, logo)
        canvas.save(folder / "ic_launcher_foreground.png", optimize=True)


if __name__ == "__main__":
    if len(sys.argv) not in (3, 4):
        raise SystemExit("usage: bake_logo.py colour.png mono.png [plate.png]")
    main(*sys.argv[1:4])

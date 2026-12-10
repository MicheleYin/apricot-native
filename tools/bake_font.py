#!/usr/bin/env python3
"""Bakes Roboto into assets/fonts/menu.font.

    tools/bake_font.py assets/fonts/Roboto-Variable.ttf assets/fonts/menu.font

The font is rasterized at twice its logical size, for sharper scaling on
handheld displays. The file holds one alpha atlas and, for each face, its glyphs:

    b"PNF2", u16 atlas width, u16 atlas height, u16 faces, u16 pixel scale
    per face: u16 pixels, u16 line height, f32 ascent, u16 glyphs
        per glyph: u32 code point, u16 x, u16 y, u16 bitmap width/height,
                   f32 left/top (from baseline), f32 advance
    atlas width * atlas height alpha bytes
"""
import struct
import sys

from PIL import Image, ImageDraw, ImageFont

SIZES = (15, 13)
PIXEL_SCALE = 2
CHARACTERS = [chr(c) for c in range(32, 127)] + [chr(c) for c in range(160, 256)] + list("…←→↑↓")
WIDTH = 1024


def main(ttf, out):
    fonts = []
    for size in SIZES:
        font = ImageFont.truetype(ttf, size * PIXEL_SCALE)
        font.set_variation_by_name("Regular")
        fonts.append(font)
    placed, x, y, row = [], 1, 1, 0
    for font in fonts:
        glyphs = []
        for char in CHARACTERS:
            left, top, right, bottom = font.getbbox(char, anchor="ls")
            width, height = max(right - left, 0), max(bottom - top, 0)
            if x + width + 1 > WIDTH:
                x, y, row = 1, y + row + 1, 0
            glyphs.append((char, x, y, width, height, left, top, font.getlength(char)))
            x, row = x + width + 1, max(row, height)
        placed.append(glyphs)
    height = y + row + 1
    atlas = Image.new("L", (WIDTH, height), 0)
    draw = ImageDraw.Draw(atlas)
    out_bytes = bytearray(
        b"PNF2" + struct.pack("<HHHH", WIDTH, height, len(fonts), PIXEL_SCALE)
    )
    for font, size, glyphs in zip(fonts, SIZES, placed):
        ascent, descent = font.getmetrics()
        out_bytes += struct.pack(
            "<HHfH",
            size,
            round((ascent + descent) / PIXEL_SCALE),
            ascent / PIXEL_SCALE,
            len(glyphs),
        )
        for char, gx, gy, w, h, left, top, advance in glyphs:
            if w and h:
                draw.text((gx - left, gy - top), char, font=font, fill=255, anchor="ls")
            out_bytes += struct.pack(
                "<IHHHHfff",
                ord(char),
                gx,
                gy,
                w,
                h,
                left / PIXEL_SCALE,
                top / PIXEL_SCALE,
                advance / PIXEL_SCALE,
            )
    out_bytes += atlas.tobytes()
    open(out, "wb").write(out_bytes)
    print(f"{out}: {WIDTH}x{height} atlas, {len(out_bytes)} bytes")


if __name__ == "__main__":
    main(*sys.argv[1:3])

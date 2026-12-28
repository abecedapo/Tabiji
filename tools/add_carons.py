#!/usr/bin/env python3
"""Noto Sans JP has no c, s or z with a caron, which Slovenian names need. This adds them (and c
with an acute) by combining the font's own letters and accents: tools/add_carons.py FONT.ttf"""
import sys
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import Glyph, GlyphComponent

ACCENTS = {"caron": 0x02C7, "acute": 0x00B4}
WANTED = [("c", "caron", 0x10D), ("s", "caron", 0x161), ("z", "caron", 0x17E), ("c", "acute", 0x107),
          ("C", "caron", 0x10C), ("S", "caron", 0x160), ("Z", "caron", 0x17D), ("C", "acute", 0x106)]


def main(path):
    font = TTFont(path)
    glyf, hmtx, cmap = font["glyf"], font["hmtx"], font.getBestCmap()
    order = font.getGlyphOrder()
    for letter, accent, code in WANTED:
        if code in cmap: continue
        base, mark = cmap[ord(letter)], cmap[ACCENTS[accent]]
        b, m = glyf[base], glyf[mark]
        size = 0.6 if accent == "caron" else 1.0  # the font's own caron is drawn for Bopomofo, much larger
        dx = round((b.xMin + b.xMax) / 2 - size * (m.xMin + m.xMax) / 2)
        dy = round(b.yMax + 0.05 * font["head"].unitsPerEm - size * m.yMin)
        parts = []
        for name, x, y, flags in ((base, 0, 0, 0x0204), (mark, dx, dy, 0x0004)):
            c = GlyphComponent()
            c.glyphName, c.x, c.y, c.flags = name, x, y, flags
            if name == mark and size != 1.0: c.transform = [[size, 0], [0, size]]
            parts.append(c)
        g = Glyph()
        g.numberOfContours, g.components = -1, parts
        name = f"uni{code:04X}"
        order.append(name)
        font.setGlyphOrder(order)
        glyf[name] = g
        g.recalcBounds(glyf)
        hmtx[name] = (hmtx[base][0], g.xMin)
        if "vmtx" in font: font["vmtx"][name] = font["vmtx"][base]
        for table in font["cmap"].tables:
            if table.isUnicode(): table.cmap[code] = name
    font.save(path)


main(sys.argv[1])

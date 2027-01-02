"""wall_screen.glb, wall_screen_wide.glb: frame of a 2x2, 3x2 screen beside a controller. Origin = foot of the wall, middle of the blocks, front -Z, wall at z 0.

Usage: wall_screen_model.py [preview folder]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, flat, plate, vent
from research_lab_model import Mesh, dull, shine, write

GREEN = (24, 150, 62)
LOW, HIGH = 1 / 32, 63 / 32
SILL, LINTEL = 6 / 16, 30 / 16
DEEP = 2 / 16


def frame(m, blocks):
    half, glass = blocks / 2 - 1 / 32, blocks / 2 - 2 / 16
    m.box("body", (-half, LOW, -DEEP), (half, SILL, 0), SLATE, plate, skip=(4,))
    m.box("body", (-half, LINTEL, -DEEP), (half, HIGH, 0), SLATE, flat)
    for s in (-1, 1):
        lo, hi = sorted((s * glass, s * half))
        m.box("body", (lo, SILL, -DEEP), (hi, LINTEL, 0), SLATE, flat)
    m.box("body", (-half - 1 / 64, HIGH - 1 / 64, -DEEP - 1.5 / 16), (half + 1 / 64, HIGH + 1 / 64, 0), DARK, flat)
    m.box("body", (-glass, SILL, -.01), (glass, LINTEL, 0), DARK, flat)


def controls(m, edge):
    for k in range(6):
        x = edge - .28 - k * .115
        m.box("body", (x - .04, .15, -DEEP - .03), (x + .04, .25, -DEEP), STEEL, flat)
    m.box("body", (.66 - edge, .1, -DEEP - .015), (.98 - edge, .3, -DEEP), DARK, vent)
    for x in (.5 - edge, .34 - edge):
        m.box("body", (x - .05, .15, -DEEP - .05), (x + .05, .25, -DEEP), DARK, flat)
        m.box("body", (x - .01, .2, -DEEP - .06), (x + .01, .25, -DEEP - .05), STEEL, flat)
    for node, paint in (("lit", shine(np.array(GREEN))), ("dark", dull(np.array(GREEN)))):
        m.box(node, (.14 - edge, .17, -DEEP - .025), (.2 - edge, .23, -DEEP), STEEL, paint)


if __name__ == "__main__":
    for name, blocks in (("wall_screen", 2), ("wall_screen_wide", 3)):
        screen = Mesh()
        frame(screen, blocks)
        controls(screen, blocks / 2)
        page = write(screen, name, {}, {}, (0, 0, 0), {})
        if len(sys.argv) > 1:
            page.save(f"{sys.argv[1]}/{name}.png")

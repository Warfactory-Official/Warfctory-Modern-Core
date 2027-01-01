"""wall_screen.glb: frame of a 2x2 screen beside a controller. Origin = foot of the wall, middle of the two blocks, front -Z, wall at z 0.

Usage: wall_screen_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, flat, plate, vent
from research_lab_model import Mesh, dull, shine, write

GREEN = (24, 150, 62)
HALF, LOW, HIGH = 31 / 32, 1 / 32, 63 / 32
GLASS, SILL, LINTEL = 14 / 16, 6 / 16, 30 / 16
DEEP = 2 / 16


def frame(m):
    m.box("body", (-HALF, LOW, -DEEP), (HALF, SILL, 0), SLATE, plate, skip=(4,))
    m.box("body", (-HALF, LINTEL, -DEEP), (HALF, HIGH, 0), SLATE, flat)
    for s in (-1, 1):
        lo, hi = sorted((s * GLASS, s * HALF))
        m.box("body", (lo, SILL, -DEEP), (hi, LINTEL, 0), SLATE, flat)
    m.box("body", (-HALF - 1 / 64, HIGH - 1 / 64, -DEEP - 1.5 / 16), (HALF + 1 / 64, HIGH + 1 / 64, 0), DARK, flat)
    m.box("body", (-GLASS, SILL, -.01), (GLASS, LINTEL, 0), DARK, flat)


def controls(m):
    for k in range(6):
        x = .72 - k * .115
        m.box("body", (x - .04, .15, -DEEP - .03), (x + .04, .25, -DEEP), STEEL, flat)
    m.box("body", (-.34, .1, -DEEP - .015), (-.02, .3, -DEEP), DARK, vent)
    for x in (-.5, -.66):
        m.box("body", (x - .05, .15, -DEEP - .05), (x + .05, .25, -DEEP), DARK, flat)
        m.box("body", (x - .01, .2, -DEEP - .06), (x + .01, .25, -DEEP - .05), STEEL, flat)
    for node, paint in (("lit", shine(np.array(GREEN))), ("dark", dull(np.array(GREEN)))):
        m.box(node, (-.86, .17, -DEEP - .025), (-.8, .23, -DEEP), STEEL, paint)


if __name__ == "__main__":
    screen = Mesh()
    frame(screen)
    controls(screen)
    page = write(screen, "wall_screen", {}, {}, (0, 0, 0), {})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

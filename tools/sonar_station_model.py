"""sonar_station.glb: transducer drum hung in the cage. Origin = foot of the block under the controller, front -Z; wave about its own middle.

Usage: sonar_station_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import BRONZE, DARK, SLATE, STEEL, flat, plate
from research_lab_model import Mesh, shine, write, yaw
from seismic_station_model import collar, strand
from thermal_station_model import OLIVE, hatch, mounting

AXIS = (0, 0, 3)
SIDES = 20
ROWS, FIRST, PITCH, TALL, WIDE = 5, 1.4, .62, .57, .5
CYAN = np.array((96, 236, 255.))


def tile(glow, rgb):
    """glow None = brass."""
    def draw(f, n):
        f.bevel()
        if min(f.w, f.h) < 7 or abs(n[1]) > .5:
            return
        y, x = np.mgrid[0:f.h, 0:f.w]
        square = (x > 0) & (x < f.w - 1) & (y > 0) & (y < f.h - 1)
        shade = 4.6 + (f.rng.random((f.h, f.w)) - .5) - 1.8 * ((x == f.w - 2) | (y == f.h - 2)) + 1.6 * ((x == 1) | (y == 1))
        f.rgb[square] = (BRONZE[np.clip(np.round(shade), 0, 7).astype(int)] * 1.1)[square]
        middle = np.hypot(x - f.w / 2 + .5, y - f.h / 2 + .5)
        f.rgb[middle < 2.6] = DARK[0]
        f.rgb[middle < 1.9] = rgb
        f.rgb[int(f.h / 2) - 1, int(f.w / 2) - 1] = np.minimum(255, np.array(rgb) * 1.3 + 14)
        if glow:
            f.rgb[square & (middle >= 2.6)] = CYAN * (.3 + .4 * glow)
            f.glow[square] = glow
    return draw


def body(m):
    def ring(*rings, colours=STEEL, paint=collar, cap=None):
        m.prism("body", list(rings), colours, paint, SIDES, cap, at=AXIS)

    ring((1.45, 1.02), (1.95, 1.02), (1.95, 1.3), cap=mounting)
    ring((1.76, 1.3), (1.76, 4.5), colours=DARK, paint=flat)
    ring((1.76, 4.5), (1.98, 4.5), (1.98, 4.8), cap=mounting)
    ring((1.7, 4.8), (.9, 5.3), colours=OLIVE, paint=plate, cap=hatch)
    m.prism("body", [(.42, 5.3), (.42, 5.42), (.3, 5.5), (.3, 5.86), (.44, 5.9), (.44, 6)], STEEL, flat, 12, at=AXIS)
    for k in range(10):
        m.box("body", (-.07, 1.3, -1.97), (.07, 4.5, -1.8), STEEL, flat, yaw((2 * k + .5) * 2 * np.pi / SIDES), AXIS, skip=(2, 3))
    m.box("body", (-.08, 1, 5.17), (.08, 6, 5.33), STEEL, strand, skip=(2, 3))
    for y in (1, 5.8):
        m.box("body", (-.2, y, 5.05), (.2, y + .2, 5.45), SLATE, plate)


def tiles(m):
    looks = [("lit", 1, (240, 255, 255)), ("dim", .12, (52, 128, 144)), ("dark", None, (46, 78, 86))]
    for row in range(ROWS):
        y = FIRST + row * PITCH
        for node, glow, rgb in looks if row == ROWS // 2 else [("drum", None, (116, 122, 126))]:
            for k in range(SIDES):
                m.box(node, (-WIDE / 2, y, -1.87), (WIDE / 2, y + TALL, -1.76), DARK, tile(glow, rgb), yaw(k * 2 * np.pi / SIDES), AXIS, skip=(4,))


def wave(m):
    r = 1.96
    wide = 2 * r * np.tan(np.pi / SIDES)
    for k in range(SIDES):
        m.box("wave", (-wide / 2, -.16, -r), (wide / 2, .16, -r + .05), STEEL, shine(CYAN), yaw(k * 2 * np.pi / SIDES), skip=(2, 3))


if __name__ == "__main__":
    station = Mesh()
    body(station)
    tiles(station)
    wave(station)
    page = write(station, "sonar_station", {}, {}, (0, 0, 0), {})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

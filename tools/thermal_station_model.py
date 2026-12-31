"""thermal_station.glb: twin-eye head on the tower. Origin = foot of the block under the controller, front -Z; head about its own axis.

Usage: thermal_station_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, fins, flat, plate, vent
from research_lab_model import Mesh, dull, shine, write
from seismic_station_model import collar, disc, ribs, strand

OLIVE = np.array((104, 112, 78.)) * np.array([.4, .54, .68, .84, .96, 1.08, 1.2, 1.3])[:, None]
RED = (232, 60, 48)


def slit(f, n):
    plate(f, n)
    if n[2] < -.5:
        f.bevel(2, 2, f.w - 4, f.h - 4, sunk=True)
        f.rgb[3:-3, 3:-3] = (34, 12, 12)
        for x in range(5, f.w - 6, 6):
            f.rgb[4:-4, x:x + 3], f.glow[4:-4, x:x + 3] = (232, 96, 40), .8


def mounting(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    d = np.hypot(x - f.w / 2 + .5, y - f.h / 2 + .5)
    f.t[:] = np.where(d > f.w / 2 - 1.5, 6, f.t)
    for k in range(14):
        a = 2 * np.pi * (k + .5) / 14
        f.rivet(int(f.w / 2 + np.cos(a) * (f.w / 2 - 3)), int(f.h / 2 + np.sin(a) * (f.h / 2 - 3)))


def glass(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    d = np.hypot(x - f.w / 2 + .5, y - f.h / 2 + .5) / (f.w / 2)
    for edge, rgb, glow in ((2, (40, 14, 14), .3), (.82, (96, 26, 18), .6), (.62, (178, 58, 26), .8), (.4, (236, 120, 44), 1), (.2, (255, 206, 120), 1)):
        f.rgb[d < edge], f.glow[d < edge] = rgb, glow
    a = int(f.w * .32)
    f.rgb[a:a + 2, a:a + 3], f.glow[a:a + 2, a:a + 3] = (255, 226, 200), 1


def hatch(f, n):
    plate(f, n)
    if min(f.w, f.h) >= 10:
        f.bevel(3, 3, f.w - 6, f.h - 6, sunk=True)
        f.bevel(4, 4, f.w - 8, f.h - 8)


def tube(m, node, path, r):
    for a, b in zip(path, path[1:]):
        a, b = np.array(a, float), np.array(b, float)
        d = b - a
        long = np.linalg.norm(d)
        up = d / long
        side = np.cross(up, (0, 0, 1.) if abs(up[2]) < .9 else (1., 0, 0))
        side /= np.linalg.norm(side)
        m.box(node, (-r, -long / 2 - r / 2, -r), (r, long / 2 + r / 2, r), STEEL, strand, np.column_stack((side, up, np.cross(side, up))), (a + b) / 2)


def body(m):
    m.prism("body", [(1.25, 10), (1.25, 10.18)], STEEL, collar, 16, mounting, at=(0, 0, 2))
    m.prism("body", [(1.0, 10.18), (.86, 10.6)], SLATE, ribs, 16, plate, at=(0, 0, 2))
    for z in (1.56, 2.44):
        m.box("body", (-1.62, 2, z - .05), (-1.52, 10.7, z + .05), STEEL, flat)
        for y in (3.2, 6.2, 9.4):
            m.box("body", (-1.54, y, z - .04), (-1.5, y + .14, z + .04), DARK, flat)
    for k in range(25):
        m.box("body", (-1.6, 2.25 + k / 3, 1.61), (-1.54, 2.31 + k / 3, 2.39), STEEL, flat, skip=(4, 5))
    tube(m, "body", [(.7, 10, 3.2), (.7, 10.5, 3.3), (.5, 10.75, 2.9)], .08)


def turret(m):
    """About the head's axis."""
    m.prism("turret", [(1.05, -1.1), (1.05, -.88)], DARK, plate, 16, flat)
    disc(m, "turret", -1.1, 1.05, False, DARK, plate)
    m.box("turret", (-1, -.88, -.75), (1, .75, .85), SLATE, hatch)
    m.box("turret", (-.85, -.35, -.9), (.85, .35, -.75), DARK, slit)
    m.box("turret", (-1.05, .35, -1.02), (1.05, .45, -.7), DARK, plate)
    m.box("turret", (-.8, .75, -.55), (.8, .9, .65), DARK, plate)
    m.box("turret", (-.35, .9, -.2), (.35, 1.12, .4), STEEL, plate)
    m.box("turret", (-.8, -.5, .85), (.8, .55, .97), OLIVE, vent)
    for s in (-1, 1):
        lo, hi = sorted((s * 1.0, s * 1.14))
        m.box("turret", (lo, -.52, -.45), (hi, .5, .5), DARK, plate)
        tube(m, "turret", [(s * .7, .74, .5), (s * .95, .98, .5), (s * 1.3, .8, .4), (s * 1.4, .4, .3)], .06)
    m.box("turret", (-.63, .9, .37), (-.57, 2.2, .43), STEEL, flat)
    for node, paint in (("lit", shine(RED)), ("dark", dull(RED))):
        m.box(node, (-.69, 2.2, .31), (-.51, 2.38, .49), STEEL, paint)


def eyes(m):
    """About the arms."""
    for s in (-1, 1):
        lo, hi = sorted((s * 1.1, s * 1.95))
        m.box("eyes", (lo, -.32, -.34), (hi, .34, .38), OLIVE, hatch)
        lo, hi = sorted((s * 1.9, s * 3.0))
        m.box("eyes", (lo, -.65, -.8), (hi, .65, .8), STEEL, hatch)
        m.box("eyes", (lo + .12, -.5, .8), (hi - .12, .5, .95), SLATE, fins)
        m.box("eyes", (lo - .05, .62, -1.45), (hi + .05, .72, .3), DARK, plate)
        for x in (lo - .05, hi - .03):
            m.box("eyes", (x, .3, -1.4), (x + .08, .62, -.8), DARK, flat)
    for node in ("lens0", "lens1"):
        m.prism(node, [(.47, -.52), (.54, -.44), (.54, 0)], SLATE, collar, 12)
        disc(m, node, -.52, .47, False, DARK, glass, 12)


if __name__ == "__main__":
    head = Mesh()
    body(head)
    turret(head)
    eyes(head)
    page = write(head, "thermal_station", {}, {}, (0, 0, 0), {})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

"""deep_scanner.glb: drop weight, winch and geophones. Origin = foot of the block under the controller, front -Z; moving nodes about their own axle.

Usage: deep_scanner_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, flat, plate, vent
from basic_mill_model import cyl
from mesh_tidy import settle
from research_lab_model import Mesh, dull, shine, write
from radar_station_model import bar
from seismic_station_model import ORANGE, ROPE, YELLOW, collar, disc, mouth, ribs, strand, wheel, wound
from thermal_station_model import tube

GREEN = np.array((40, 205, 110.))
C = 3


def hazard(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    f.t[:] = 5
    f.rgb[(x + y) // 3 % 2 == 0] = (38, 38, 40)
    f.rgb[0] = f.rgb[0] * 1.2
    f.rgb[-1] = f.rgb[-1] * .6


def slab(f, n):
    f.bevel()
    for x in range(3, f.w - 3, 6):
        f.rivet(x, 2)
        f.rivet(x, f.h - 4)


def body(m):
    m.prism("body", [(1.45, 0), (1.45, .2), (1.2, .36)], STEEL, collar, 16, mouth, at=(0, 0, C))
    # guide rails, braces
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = sx * 1.34, C + sz * 1.34
            m.box("body", (x - .08, 0, z - .08), (x + .08, 9, z + .08), STEEL, flat, skip=(2, 3))
            for y in (.5, 3.2, 5.9, 8.6):
                m.box("body", (min(x, sx * 1.55), y, z - .12), (max(x, sx * 1.55), y + .2, z + .12), DARK, plate)
    # winch deck
    for s in (-1, 1):
        x = s * 1.18
        m.box("body", (x - .14, 10, C - .1), (x + .14, 10.25, C + 1.5), DARK, plate)
        m.box("body", (x - .1, 10.25, C + .3), (x + .1, 11.4, C + 1.1), SLATE, slab)
    m.box("body", (1.28, 10.1, C + .15), (2.35, 11.1, C + 1.25), SLATE, vent)
    m.box("body", (1.4, 11.1, C + .35), (2.2, 11.3, C + 1.05), DARK, plate)
    m.box("body", (-2.3, 10, C - .1), (-1.6, 10.9, C + .7), STEEL, slab)
    m.box("body", (-2.36, 10.9, C - .16), (-1.54, 11.0, C + .76), DARK, plate)
    for s in (-1, 1):
        for z in (-2.4, 2.4):
            tube(m, "body", [(s * 2.4, 10, C + z), (s * 2.4, 11, C + z)], .045)
        tube(m, "body", [(s * 2.4, 11, C - 2.4), (s * 2.4, 11, C + 2.4)], .045)
        tube(m, "body", [(s * 2.4, 10.5, C - 2.4), (s * 2.4, 10.5, C + 2.4)], .035)
    for z in (-2.4, 2.4):
        for y in (10.5, 11):
            tube(m, "body", [(-2.4, y, C + z), (2.4, y, C + z)], .04)
    # geophones and their cables
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = sx * 3.0, C + sz * 3.0
            m.prism("body", [(.36, 0), (.36, .12)], DARK, collar, 8, plate, at=(x, 0, z))
            m.prism("body", [(.26, .12), (.26, .5), (.16, .62)], ORANGE, ribs, 8, plate, at=(x, 0, z))
            for node, paint in (("lit", shine(GREEN)), ("dark", dull(GREEN))):
                m.prism(node, [(.1, .62), (.1, .74)], STEEL, paint, 8, paint, at=(x, 0, z))
            tube(m, "body", [(x - sx * .3, .05, z), (sx * 2.45, .05, C + sz * 2.4), (sx * 1.9, .05, C + sz * 1.6), (sx * 1.4, .08, C + sz * .4)], .05)


def moving(m):
    """Weight up from its foot; drum about its axle."""
    m.prism("weight", [(.75, 0), (.95, .14)], STEEL, flat, 16, flat)
    for y, r, colours in ((0, .75, STEEL), (.14, 1.12, DARK), (.72, 1.1, SLATE), (1.94, 1.12, DARK)):
        disc(m, "weight", y, r, False, colours, plate)
    m.prism("weight", [(1.12, .14), (1.12, .4)], DARK, collar, 16, plate)
    m.prism("weight", [(1.02, .4), (1.02, .72)], YELLOW, hazard, 16)
    m.prism("weight", [(1.1, .72), (1.1, 1.62)], SLATE, slab, 16, plate)
    m.prism("weight", [(1.02, 1.62), (1.02, 1.94)], YELLOW, hazard, 16)
    m.prism("weight", [(1.12, 1.94), (1.12, 2.16), (.7, 2.34)], DARK, collar, 16, plate)
    for s in (-1, 1):
        m.box("weight", (s * .26 - .07, 2.3, -.16), (s * .26 + .07, 2.72, .16), STEEL, flat)
        for z in (-1, 1):
            for y in (.78, 1.42):
                a, b = np.array((s * .68, y + .08, z * .68)), np.array((s * 1.18, y + .08, z * 1.32))
                bar(m, "weight", a, b, np.array((0, 1., 0)), .24, .16, ORANGE, plate, ends=True)
                # shoe round the inner half of the rail, clear of its brackets
                for lo, hi, w in ((1.13, 1.252, (-.17, .17)), (1.252, 1.33, (-.17, -.088)), (1.252, 1.33, (.088, .17))):
                    x, q = sorted((s * lo, s * hi)), sorted((z * (1.34 + w[0]), z * (1.34 + w[1])))
                    m.box("weight", (x[0], y - .06, q[0]), (x[1], y + .22, q[1]), DARK, flat)
    m.box("weight", (-.34, 2.56, -.06), (.34, 2.68, .06), DARK, flat)
    m.box("weight", (-.11, 2.5, -.11), (.11, 2.86, .11), DARK, plate)
    m.box("rope", (-.06, 0, -.06), (.06, 1, .06), STEEL, strand)
    m.prism("drum", [(.64, -.86), (.64, .86)], STEEL, wound, 16)
    cyl(m, "drum", (0, -1.36, 0), (0, 1.12, 0), .14, STEEL, plate, 8, flat)
    for s, node in ((-1, "flange_left"), (1, "flange_right")):
        y0, y1 = sorted((s * .86, s * .98))
        m.prism(node, [(1.0, y0), (1.0, y1)], ORANGE, flat, 16)
        for up, y in ((True, y1), (False, y0)):
            disc(m, node, y, 1.0, up, ORANGE, wheel(6, .3, .74, ROPE))


if __name__ == "__main__":
    rig = Mesh()
    body(rig)
    moving(rig)
    settle(rig)
    page = write(rig, "deep_scanner", {}, {}, (0, 0, 0), {})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

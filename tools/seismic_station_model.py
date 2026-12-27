"""seismic_station.glb: winch, crown wheel and probe. Origin = foot of the block under the controller, front -Z; moving nodes about their own axle.

Usage: seismic_station_model.py [preview.png]"""
import sys
import zlib

import numpy as np

from assembly_line_models import DARK, PX, SLATE, STEEL, Face, flat, plate
from research_lab_model import Mesh, dull, shine, write

ORANGE = np.array((206, 104, 40.)) * np.array([.34, .48, .64, .8, .92, 1.04, 1.16, 1.24])[:, None]
YELLOW = np.array((206, 162, 48.)) * np.array([.34, .48, .64, .8, .92, 1.04, 1.14, 1.22])[:, None]
ROPE = np.array((62, 64, 68.))
BAND = np.array((110, 245, 140.))
BORE = (2, 1)
CROWN = (1.58, 4.6, 1)
DRUM = (-1.6, 1.15, .5)
MOTOR_X = -3.05


def disc(m, node, y, r, up, colours, paint, sides=16):
    """Flat end of a prism, drawn as one square picture."""
    half = np.pi / sides
    size = 2 * r / np.cos(half)
    f = Face(int(round(size * PX)), int(round(size * PX)), colours, zlib.crc32(f"{node}/{m.serial}".encode()))
    m.serial += 1
    f.glow, f.alpha = np.zeros((f.h, f.w)), np.full((f.h, f.w), 255.0)
    paint(f, None)
    rim = [np.array((-np.sin(2 * half * (k + .5)) * r / np.cos(half), y, -np.cos(2 * half * (k + .5)) * r / np.cos(half))) for k in range(sides)]
    m.faces.append((node, f, rim, np.array((0, 1. if up else -1., 0)), False, np.array((0, y, 0)), size))


def wheel(spokes, hub, rim, hole):
    def draw(f, n):
        y, x = np.mgrid[0:f.h, 0:f.w]
        dx, dy = x - f.w / 2 + .5, y - f.h / 2 + .5
        d = np.hypot(dx, dy) / (f.w / 2)
        a = np.arctan2(dy, dx) * spokes / (2 * np.pi) % 1
        across = np.minimum(a, 1 - a) * 2 * np.pi / spokes * d * f.w / 2
        solid = (d > rim) | (d < hub) | (across < 1.6)
        f.t[:] = np.where(d > .93, 1.6, f.t)
        f.t[(d > rim) & (d < rim + .07)] = 6
        f.t[(d < hub) & (d > hub - .1)] = 1.4
        f.t[d < .12] = 6.6
        f.rgb[~solid] = hole * .5
    return draw


def wound(f, n):
    for y in range(f.h):
        f.rgb[y] = ROPE * ((1.3, .62)[y % 2] + .08 * ((np.arange(f.w) + y // 2) % 3 == 0))[:, None]


def strand(f, n):
    f.rgb[:] = ROPE * .6
    f.rgb[::3] = ROPE * 1.05


def ribs(f, n):
    for y in range(f.h):
        f.t[y] = (5.6, 3.4, .6)[y % 3]


def collar(f, n):
    f.bevel()
    for x in range(1, f.w - 1, 3):
        f.rivet(x, f.h // 2 - 1)


def tag(f, n):
    plate(f, n)
    if f.w >= 9 and f.h >= 9:
        f.rgb[3:f.h - 3, 3:f.w - 3] = (190, 184, 162)
        f.rgb[4:f.h - 4:2, 4:f.w - 4] = (66, 64, 60)


def mouth(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    d = np.hypot(x - f.w / 2 + .5, y - f.h / 2 + .5)
    f.t[:] = np.where(d > f.w / 2 - 1.5, 1.4, f.t)
    for k in range(10):
        a = 2 * np.pi * (k + .5) / 10
        f.rivet(int(f.w / 2 + np.cos(a) * (f.w / 2 - 3)), int(f.h / 2 + np.sin(a) * (f.h / 2 - 3)))
    f.rgb[d < 6.4] = (58, 62, 68)
    f.rgb[d < 5.4] = (12, 13, 16)


def paper(rgb):
    def draw(f, n):
        f.rgb[:] = np.array(rgb) * (.94 + .1 * f.rng.random((f.h, f.w, 1)))
        f.rgb[0] = np.array(rgb) * 1.15
        f.rgb[-1] = np.array(rgb) * .66
    return draw


def body(m):
    x, z = BORE
    m.prism("body", [(.78, 0), (.78, .19)], STEEL, collar, 12, mouth, at=(x, 0, z))
    for s in (-1, 1):
        m.box("body", (CROWN[0] - .5, 4.32, z + s * .36 - .06), (CROWN[0] + .5, 5.0, z + s * .36 + .06), DARK, plate)
        side = DRUM[2] + s * .78
        m.box("body", (-3.45, 0, side - .13), (-.55, .19, side + .13), DARK, plate, skip=(3,))
        m.box("body", (DRUM[0] - .56, .19, side - .1), (DRUM[0] + .56, .6, side + .1), SLATE, plate)
        m.box("body", (DRUM[0] - .34, .6, side - .1), (DRUM[0] + .34, 1.42, side + .1), SLATE, plate)
    for cx in (-3.3, -.7):
        m.box("body", (cx - .12, .02, DRUM[2] - .65), (cx + .12, .16, DRUM[2] + .65), DARK, plate)
    m.box("body", (MOTOR_X - .38, .19, -.3), (MOTOR_X + .38, .95, .3), SLATE, tag)
    m.box("body", (MOTOR_X - .26, .19, .36), (MOTOR_X + .26, .34, 1.1), DARK, plate)
    m.box("body", (MOTOR_X - .16, .92, .5), (MOTOR_X + .16, 1.1, .82), DARK, plate)
    m.box("body", (-3.2, .19, 1.12), (-2.9, .5, 1.5), DARK, plate)


def belt(m):
    """Between the pulleys, both runs."""
    a, b = np.array((MOTOR_X, .57)), np.array(DRUM[:2])
    d = b - a
    long = np.hypot(*d)
    angle = np.arctan2(d[1], d[0])
    turn = np.array([[np.cos(angle), -np.sin(angle), 0], [np.sin(angle), np.cos(angle), 0], [0, 0, 1]])
    for s in (-1, 1):
        lean = s * np.arcsin((.4 - .19) / long)
        tilt = np.array([[np.cos(lean), -np.sin(lean), 0], [np.sin(lean), np.cos(lean), 0], [0, 0, 1]])
        mid = np.array((*(a + b) / 2, -.455)) + turn @ np.array((0, s * .3, 0))
        m.box("body", (-long / 2, -.03, -.05), (long / 2, .03, .05), STEEL, strand, turn @ tilt, mid)


def moving(m):
    for s, node in ((1, "flange_back"), (-1, "flange_front")):
        y0, y1 = sorted((s * .56, s * .64))
        m.prism(node, [(.95, y0), (.95, y1)], ORANGE, flat, 16)
        for up, y in ((True, y1), (False, y0)):
            disc(m, node, y, .95, up, ORANGE, wheel(6, .32, .72, ROPE))
    m.prism("drum", [(.62, -.56), (.62, .56)], STEEL, wound, 16)
    m.prism("axle", [(.13, -.98), (.13, .98)], STEEL, plate, 8)
    for up, y in ((True, .98), (False, -.98)):
        disc(m, "axle", y, .13, up, STEEL, flat, 8)
    m.prism("pulley", [(.4, -.06), (.4, .06)], DARK, flat, 12)
    m.prism("pinion", [(.19, -.06), (.19, .06)], DARK, flat, 8)
    for node, r, sides in (("pulley", .4, 12), ("pinion", .19, 8)):
        disc(m, node, -.06, r, False, DARK, wheel(3, .4, .7, ROPE), sides)
        disc(m, node, .06, r, True, DARK, wheel(3, .4, .7, ROPE), sides)
    m.prism("motor", [(.33, 0), (.33, .74), (.24, .84)], STEEL, ribs, 12, plate)
    m.prism("crown", [(.4, -.1), (.4, .1)], STEEL, wound, 16)
    for y0, y1 in ((-.15, -.1), (.1, .15)):
        m.prism("crown", [(.47, y0), (.47, y1)], YELLOW, flat, 16)
        for up, y in ((True, y1), (False, y0)):
            disc(m, "crown", y, .47, up, YELLOW, wheel(5, .3, .74, ROPE))
    for node in ("rope", "fleet"):
        m.box(node, (-.035, 0, -.035), (.035, 1, .035), STEEL, strand)


def probe(m):
    """Hangs from its origin."""
    grey = paper((168, 176, 184))
    m.prism("probe", [(.08, -.26), (.18, -.1), (.06, 0)], DARK, flat, 8, flat)
    m.prism("probe", [(.26, -.42), (.18, -.26)], STEEL, flat, 8)
    m.prism("probe", [(.26, -.98), (.26, -.42)], STEEL, grey, 8)
    m.prism("probe", [(.285, -.8), (.285, -.62)], ORANGE, flat, 8, flat)
    m.prism("probe", [(.3, -1.1), (.3, -.98)], DARK, plate, 8, flat)
    m.prism("probe", [(.3, -1.42), (.3, -1.3)], DARK, plate, 8, flat)
    m.prism("probe", [(.24, -2.1), (.24, -1.42)], SLATE, ribs, 8)
    m.prism("probe", [(.3, -2.22), (.3, -2.1)], DARK, plate, 8, flat)
    m.prism("probe", [(.26, -2.7), (.26, -2.22)], STEEL, grey, 8)
    m.prism("probe", [(.285, -2.55), (.285, -2.37)], ORANGE, flat, 8, flat)
    m.prism("probe", [(.04, -3.1), (.26, -2.7)], YELLOW, flat, 8)
    m.prism("lit", [(.25, -1.3), (.25, -1.1)], STEEL, shine(BAND), 8)
    m.prism("dark", [(.25, -1.3), (.25, -1.1)], STEEL, dull(BAND), 8)
    for k in range(3):
        node = f"arm{k}"
        reach = [(.25, -1.46), (.44, -1.6), (.5, -1.76), (.44, -1.92), (.25, -2.06)]
        for (r0, y0), (r1, y1) in zip(reach, reach[1:]):
            d, long = np.arctan2(r1 - r0, y0 - y1), np.hypot(r1 - r0, y1 - y0)
            turn = np.array([[np.cos(d), -np.sin(d), 0], [np.sin(d), np.cos(d), 0], [0, 0, 1]])
            m.box(node, (-.03, -long / 2, -.06), (.03, long / 2, .06), STEEL, flat, turn, ((r0 + r1) / 2, (y0 + y1) / 2, 0))
        m.box(node, (.48, -1.86, -.08), (.54, -1.66, .08), DARK, dull(ROPE))


if __name__ == "__main__":
    rig = Mesh()
    body(rig)
    belt(rig)
    moving(rig)
    probe(rig)
    page = write(rig, "seismic_station", {}, {}, (0, 0, 0), {})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

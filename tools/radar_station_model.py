"""radar_station.glb: cabin with two mesh reflectors, turning on the tower. Origin = foot of the block under the controller, front -Z; rotor about its own axis.

Usage: radar_station_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, fins, flat, plate, vent
from research_lab_model import Mesh, dull, pitch, shine, write, yaw
from seismic_station_model import collar, ribs
from thermal_station_model import RED, hatch, mounting, tube

GREEN = np.array((92, 128, 104.)) * np.array([.42, .56, .7, .84, .95, 1.06, 1.18, 1.3])[:, None]
OLIVE = np.array((132, 134, 92.)) * np.array([.42, .56, .7, .84, .95, 1.06, 1.18, 1.3])[:, None]
RUST = np.array((124, 76, 46.))
CENTRE = 3


def worn(paint):
    def draw(f, n):
        paint(f, n)
        for _ in range(f.w * f.h // 160):
            x, y = f.rng.integers(1, max(2, f.w - 1)), f.rng.integers(f.h // 3, max(f.h // 3 + 1, f.h - 1))
            f.rgb[y:y + f.rng.integers(1, 4), x] = RUST * (.8 + .3 * f.rng.random())
    return draw


def side(f, n):
    """Cabin wall: ribbed sheet, a door on one long side, a window and a grille on the others."""
    f.bevel()
    for x in range(9, f.w - 4, 10):
        f.seam(x, 2, f.h - 4, down=True)
    f.set(1, f.h - 5, f.w - 2, 1, 1.4)
    if n[0] < -.5:
        a = f.w // 2 - 7
        f.bevel(a, 8, 14, f.h - 11, sunk=True)
        f.bevel(a + 1, 9, 12, f.h - 13)
        f.rgb[12:18, a + 4:a + 10] = (40, 58, 64)
        f.rgb[12, a + 4:a + 10] = (118, 150, 152)
        f.set(a + 10, 26, 2, 3, 0.4)
    elif n[0] > .5:
        f.louvre(6, 10, 18, 14)
        f.louvre(f.w - 24, 10, 18, 14)
        f.rgb[f.h - 14:f.h - 8, f.w // 2 - 5:f.w // 2 + 5] = (196, 150, 52)
        f.rgb[f.h - 13:f.h - 9, f.w // 2 - 1:f.w // 2 + 1] = (40, 38, 34)
    else:
        for a in (8, f.w - 20):
            f.bevel(a, 9, 12, 9, sunk=True)
            f.rgb[10:17, a + 1:a + 11] = (44, 62, 68)
            f.rgb[10, a + 1:a + 11] = (122, 154, 156)


def net(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    wire = (x % 4 == 1) | (y % 4 == 1)
    f.t[:] = np.where(y % 4 == 1, 5.4, 4)
    f.alpha[~wire] = 0


def horn(f, n):
    plate(f, n)
    if n[2] > .5 and min(f.w, f.h) >= 5:
        f.t[1:-1, 1:-1] = 0


def bar(m, node, a, b, normal, wide, deep, colours, paint=flat):
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    long = np.linalg.norm(d)
    up = d / long
    z = normal - up * (normal @ up)
    z /= np.linalg.norm(z)
    m.box(node, (-wide / 2, -long / 2, -deep / 2), (wide / 2, long / 2, deep / 2), colours, paint, np.column_stack((np.cross(up, z), up, z)), (a + b) / 2, skip=(2, 3))


def reflector(m, wide, high, focus, turn, at, horns, columns=12, rows=4):
    """Opens to -Z before the turn."""
    turn, at = np.asarray(turn), np.array(at, float)

    def point(i, j, back=0.0):
        u, v = 2 * i / columns - 1, 2 * j / rows - 1
        x, y = u * wide / 2, v * high / 2 * (1 - .42 * abs(u) ** 3)
        return turn @ np.array((x, y, -(x * x + y * y) / (4 * focus) + back)) + at

    def normal(i, j):
        a, b = point(i + .1, j) - point(i - .1, j), point(i, j + .1) - point(i, j - .1)
        n = np.cross(a, b)
        return n / np.linalg.norm(n)

    for i in range(columns):
        for j in range(rows):
            quad = [point(i, j), point(i + 1, j), point(i + 1, j + 1), point(i, j + 1)]
            w, h = np.linalg.norm(quad[1] - quad[0]), max(np.linalg.norm(quad[3] - quad[0]), np.linalg.norm(quad[2] - quad[1]))
            m.face("rotor", w, h, OLIVE, net, quad, normal(i + .5, j + .5), glass=True)
    for i in range(columns + 1):
        heavy = i % 3 == 0
        for j in range(rows):
            bar(m, "rotor", point(i, j, .09), point(i, j + 1, .09), normal(i, j + .5), .1 if heavy else .06, .2 if heavy else .12, OLIVE)
    for j in range(rows + 1):
        edge = j in (0, rows)
        for i in range(columns):
            bar(m, "rotor", point(i, j, .07), point(i + 1, j, .07), normal(i + .5, j), .1 if edge else .05, .14, OLIVE)
    # truss behind
    spine = [point(i, rows / 2, .75 - .5 * abs(2 * i / columns - 1)) for i in range(columns + 1)]
    for i in range(columns):
        bar(m, "rotor", spine[i], spine[i + 1], turn @ np.array((0, 0, 1.)), .12, .12, OLIVE)
    for i in range(0, columns + 1, 2):
        for j in (rows / 2 - 1, rows / 2 + 1):
            bar(m, "rotor", spine[i], point(i, j, .1), turn @ np.array((1., 0, 0)), .06, .06, OLIVE)
    # feed
    def local(x, y, z):
        return turn @ np.array((x, y, z)) + at
    front = -focus * .92
    m.box("rotor", (-.16, -horns * .19 - .1, -.09), (.16, horns * .19 + .1, .09), DARK, plate, turn, local(0, 0, front - .3))
    for k in range(horns):
        y = (k - (horns - 1) / 2) * .38
        m.box("rotor", (-.3, -.16, -.24), (.3, .16, .24), STEEL, horn, turn, local(0, y, front))
    low, top = -high / 2, high / 2
    for s in (-1, 1):
        tube(m, "rotor", [local(s * 1.2, low, -.4), local(s * .14, -horns * .19, front - .3)], .06)
    tube(m, "rotor", [local(0, top, -.3), local(0, horns * .19, front - .3)], .05)
    tube(m, "rotor", [local(.3, low, -.1), local(.1, low * .8, front * .5), local(.05, -horns * .19, front - .25)], .035)


def body(m):
    at = (0, 0, CENTRE)
    m.prism("body", [(2.3, 10), (2.3, 10.16)], STEEL, collar, 16, mounting, at=at)
    m.prism("body", [(1.75, 10.16), (1.65, 10.5)], SLATE, ribs, 16, at=at)
    for s in (-1, 1):
        for a in range(-4, 5, 2):
            for x, z in ((s * 4.4, a * 1.1), (a * 1.1, s * 4.4)):
                m.box("body", (x - .05, 4, CENTRE + z - .05), (x + .05, 5.05, CENTRE + z + .05), DARK, flat)
        for y in (4.5, 5.0):
            m.box("body", (-4.43, y, CENTRE + s * 4.4 - .035), (4.43, y + .07, CENTRE + s * 4.4 + .035), STEEL, flat)
            m.box("body", (s * 4.4 - .035, y, CENTRE - 4.4), (s * 4.4 + .035, y + .07, CENTRE + 4.4), STEEL, flat)
    for x in (1.0, 1.7):
        m.box("body", (x - .05, 4, CENTRE + 2.56), (x + .05, 10.4, CENTRE + 2.66), STEEL, flat)
    for k in range(18):
        m.box("body", (1.0, 4.3 + k / 3, CENTRE + 2.58), (1.7, 4.36 + k / 3, CENTRE + 2.64), STEEL, flat, skip=(0, 1))


def rotor(m):
    """Up from the bearing."""
    m.prism("rotor", [(1.9, 0), (1.9, .16)], DARK, collar, 16, flat)
    for x in (-1.5, 1.5):
        m.box("rotor", (x - .16, .16, -2.1), (x + .16, .46, 2.3), DARK, plate)
    m.box("rotor", (-2.25, .46, -1.85), (2.25, .6, 2.05), DARK, plate)
    m.box("rotor", (-2.1, .6, -1.7), (2.1, 3.1, 1.9), GREEN, worn(side))
    m.box("rotor", (-2.2, 3.1, -1.8), (2.2, 3.24, 2.0), GREEN, worn(plate))
    m.box("rotor", (-2.62, .46, -.45), (-2.1, .54, .65), DARK, plate)
    m.box("rotor", (1.0, 3.24, -1.4), (1.9, 3.8, -.4), SLATE, vent)
    m.box("rotor", (-1.9, 3.24, -1.5), (-1.1, 3.6, -.6), STEEL, hatch)
    m.box("rotor", (2.1, 1.0, -1.2), (2.4, 2.0, -.2), SLATE, fins)
    # mast of the upper reflector
    m.prism("rotor", [(.62, 3.24), (.5, 3.5), (.42, 4.6)], SLATE, ribs, 8, at=(0, 0, 1.0))
    m.box("rotor", (-.9, 4.45, .72), (.9, 4.8, 1.28), DARK, plate)
    for s in (-1, 1):
        tube(m, "rotor", [(s * 1.7, 3.24, 1.7), (s * 1.0, 5.6, 1.35)], .07)
        tube(m, "rotor", [(s * 1.7, 3.24, -.2), (s * .9, 4.7, .9)], .06)
        tube(m, "rotor", [(s * 1.6, 1.2, 1.9), (s * 1.5, 1.6, 2.5)], .09)
        tube(m, "rotor", [(s * 1.6, 2.7, 1.9), (s * 1.5, 2.4, 2.5)], .09)
    reflector(m, 11, 4.2, 3.6, pitch(np.radians(9)), (0, 6.2, .75), 6)
    reflector(m, 8.6, 2.7, 3.0, yaw(np.pi) @ pitch(np.radians(20)), (0, 2.0, 2.75), 4, 10, 3)
    for node, paint in (("lit", shine(RED)), ("dark", dull(RED))):
        m.box(node, (-.1, 8.36, .5), (.1, 8.58, .7), STEEL, paint)
        for s in (-1, 1):
            m.box(node, (s * 2.0 - .08, 3.24, 1.76), (s * 2.0 + .08, 3.42, 1.92), STEEL, paint)


if __name__ == "__main__":
    rig = Mesh()
    body(rig)
    rotor(rig)
    page = write(rig, "radar_station", {}, {}, (0, 0, 0), {}, see="MASK")
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

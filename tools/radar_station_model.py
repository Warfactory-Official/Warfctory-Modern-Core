"""radar_station.glb: cabin with two mesh reflectors, turning on the tower. Origin = foot of the block under the controller, front -Z; rotor about its own axis.

Usage: radar_station_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, fins, flat, plate, vent
from mesh_tidy import settle, sweep
from research_lab_model import Mesh, dull, pitch, shine, write, yaw
from seismic_station_model import collar, disc, ribs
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


def bar(m, node, a, b, normal, wide, deep, colours, paint=flat, ends=False):
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    long = np.linalg.norm(d)
    up = d / long
    z = normal - up * (normal @ up)
    z /= np.linalg.norm(z)
    m.box(node, (-wide / 2, -long / 2, -deep / 2), (wide / 2, long / 2, deep / 2), colours, paint, np.column_stack((np.cross(up, z), up, z)), (a + b) / 2, skip=() if ends else (2, 3))


def reflector(m, wide, high, focus, turn, at, horns, columns=12, rows=4):
    """Opens to -Z before the turn; returns its (column, row, behind) -> place."""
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
    right, back = turn @ np.array((1., 0, 0)), turn @ np.array((0, 0, 1.))
    for i in range(columns + 1):
        heavy = i % 3 == 0
        sweep(m, "rotor", [point(i, j, .09) for j in range(rows + 1)], right, [normal(i, j) for j in range(rows + 1)], .1 if heavy else .06, .2 if heavy else .12, OLIVE, flat)
    for j in range(rows + 1):
        sweep(m, "rotor", [point(i, j, .07) for i in range(columns + 1)], turn @ np.array((0, 1., 0)), [normal(i, j) for i in range(columns + 1)],
              .1 if j in (0, rows) else .05, .14, OLIVE, flat)
    # truss behind
    spine = [point(i, rows / 2, .75 - .5 * abs(2 * i / columns - 1)) for i in range(columns + 1)]
    sweep(m, "rotor", spine, turn @ np.array((0, 1., 0)), back, .12, .12, OLIVE, flat)
    for i in range(0, columns + 1, 2):
        for j in (rows / 2 - 1, rows / 2 + 1):
            bar(m, "rotor", spine[i], point(i, j, .1), right, .05, .05, OLIVE, ends=True)
    # feed
    def local(x, y, z):
        return turn @ np.array((x, y, z)) + at
    front = -focus * .92
    m.box("rotor", (-.16, -horns * .19 - .1, -.09), (.16, horns * .19 + .1, .09), DARK, plate, turn, local(0, 0, front - .3))
    for k in range(horns):
        y = (k - (horns - 1) / 2) * .38
        m.box("rotor", (-.3, -.16, -.24), (.3, .16, .24), STEEL, horn, turn, local(0, y, front))
    low, top = -high / 2, high / 2
    dish = lambda x, y: local(x, y, .07 - (x * x + y * y) / (4 * focus))
    for s in (-1, 1):
        tube(m, "rotor", [dish(s * 1.2, low), local(s * .14, -horns * .19, front - .3)], .06)
    tube(m, "rotor", [dish(0, top), local(0, horns * .19, front - .3)], .05)
    tube(m, "rotor", [dish(.3, low), local(.1, low * .8, front * .5), local(.05, -horns * .19, front - .25)], .035)
    return point


def strut(m, a, b, r, turn=np.eye(3)):
    """From a wall or roof to the back of a reflector, plates at both ends."""
    tube(m, "rotor", [a, b], r)
    lo, hi = np.array((-r * 1.9, -r * 1.9, -.06)), np.array((r * 1.9, r * 1.9, .06))
    m.box("rotor", lo, hi, DARK, plate, turn, a)
    m.box("rotor", lo, hi, DARK, plate, np.eye(3), b)


def body(m):
    at = (0, 0, CENTRE)
    m.prism("body", [(2.3, 10), (2.3, 10.16)], STEEL, collar, 16, mounting, at=at)
    m.prism("body", [(1.75, 10.16), (1.65, 10.5)], SLATE, ribs, 16, plate, at=at)
    for s in (-1, 1):
        for a in range(-4, 5, 2):
            for x, z in ((s * 4.4, a * 1.1), (a * 1.1, s * 4.4))[:2 if abs(a) < 4 else 1]:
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
    disc(m, "rotor", 0, 1.9, False, DARK, flat)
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
    m.prism("rotor", [(.62, 3.24), (.5, 3.5), (.42, 4.6)], SLATE, ribs, 8, plate, at=(0, 0, 1.0))
    m.box("rotor", (-.9, 4.45, .72), (.9, 4.8, 1.28), DARK, plate)
    upper = reflector(m, 11, 4.2, 3.6, pitch(np.radians(9)), (0, 6.2, .75), 6)
    lower = reflector(m, 8.6, 2.7, 3.0, yaw(np.pi) @ pitch(np.radians(20)), (0, 2.0, 2.75), 4, 10, 3)
    roof = pitch(np.pi / 2)
    for s in (-1, 1):
        strut(m, (s * 1.7, 3.24, 1.6), upper(6 + s, 2, .13), .07, roof)
        strut(m, (s * 1.7, 3.24, -.2), (s * .8, 4.62, .86), .06, roof)
        m.box("rotor", (s * .87 - .09, 4.5, .2), (s * .87 + .09, 4.72, 1.0), DARK, plate)
        strut(m, (s * 1.6, 1.2, 1.9), lower(5 - 2 * s, 1, .13), .08)
        strut(m, (s * 1.6, 2.6, 1.9), lower(5 - 2 * s, 2, .13), .08)
    for node, paint in (("lit", shine(RED)), ("dark", dull(RED))):
        x, y, z = upper(6, 4)
        m.box(node, (x - .1, y - .02, z - .05), (x + .1, y + .2, z + .15), STEEL, paint)
        for s in (-1, 1):
            m.box(node, (s * 2.0 - .08, 3.24, 1.76), (s * 2.0 + .08, 3.42, 1.92), STEEL, paint)


if __name__ == "__main__":
    rig = Mesh()
    body(rig)
    rotor(rig)
    settle(rig)
    page = write(rig, "radar_station", {}, {}, (0, 0, 0), {}, see="MASK")
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

"""large_radar.glb: tower fittings, turning cabin with two mesh reflectors, three relay dishes. Origin = foot of the block under the controller, front -Z;
rotor about its bearing, relay dishes about their pole with the mouth up.

Usage: large_radar_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import DARK, SLATE, STEEL, fins, flat, plate, vent
from radar_station_model import GREEN, OLIVE, bar, reflector, side, worn
from research_lab_model import Mesh, dull, hub, pitch, shine, write, yaw
from seismic_station_model import YELLOW, collar, disc, ribs
from thermal_station_model import RED, hatch, tube

WHITE = np.array((214, 216, 214.)) * np.linspace(.5, 1.12, 8)[:, None]
CENTRE, BEARING, GALLERY, HALL = 5, 37, 18, 6
WARM, LINKED = (255, 220, 150), (96, 236, 150)
RELAYS = ((-7, -7), (7, -7), (7, 7))
RELAY_Y = 20.9


def upright(m, node, x, y0, y1, z, half=.04, colours=STEEL):
    m.box(node, (x - half, y0, z - half), (x + half, y1, z + half), colours, flat)


def rail(m, node, a, b, y, high=1.0):
    a, b = np.array((a[0], y, a[1]), float), np.array((b[0], y, b[1]), float)
    for h in (high, high * .55):
        bar(m, node, a + (0, h, 0), b + (0, h, 0), np.array((0, 1., 0)), .07, .07, YELLOW)
    steps = max(1, round(np.linalg.norm(b - a) / 1.4))
    for k in range(steps + 1):
        p = a + (b - a) * k / steps
        upright(m, node, p[0], y, y + high, p[2], colours=YELLOW)


def body(m):
    mid = np.array((0, 0, CENTRE), float)
    # ties between the legs: (from, to, half width of the tower)
    for low, high, half in ((9, 17, 6), (18, 26, 5), (27, 34, 4)):
        wide = half - 1.5
        for quarter in range(4):
            turn = yaw(quarter * np.pi / 2)
            out = turn @ np.array((0, 0, -1.))
            for s, deep in ((-1, half + .08), (1, half - .12)):
                bar(m, "body", turn @ np.array((-wide * s, low + .05, -deep)) + mid, turn @ np.array((wide * s, high - .05, -deep)) + mid, out, .34, .18, STEEL, plate)
            m.box("body", (-.5, -.5, -.16), (.5, .5, .16), DARK, plate, turn, turn @ np.array((0, (low + high) / 2, -half - .02)) + mid)
    # gallery
    edge, reach = 7.35, 5.4
    for s in (-1, 1):
        rail(m, "body", (s * edge, CENTRE - reach), (s * edge, CENTRE + reach), GALLERY)
        rail(m, "body", (-reach, CENTRE + s * edge), (reach, CENTRE + s * edge), GALLERY)
    for x, z in RELAYS:
        m.box("body", (x - .3, GALLERY, CENTRE + z - .3), (x + .3, GALLERY + .12, CENTRE + z + .3), DARK, plate)
        m.prism("body", [(.16, GALLERY + .12), (.16, RELAY_Y + 1.5)], STEEL, ribs, 8, plate, at=(x, 0, CENTRE + z))
    m.prism("body", [(.16, GALLERY), (.12, GALLERY + 3), (.05, GALLERY + 6)], DARK, ribs, 6, flat, at=(-7, 0, CENTRE + 7))
    # ladder on the cable trunk
    for x in (1.75, 2.25):
        m.box("body", (x - .035, HALL, CENTRE - .035), (x + .035, BEARING - 2, CENTRE + .035), STEEL, flat)
    for y in range((BEARING - 2 - HALL) * 2 - 1):
        m.box("body", (1.75, HALL + .3 + y / 2, CENTRE - .025), (2.25, HALL + .35 + y / 2, CENTRE + .025), STEEL, flat, skip=(0, 1))
    for y in range(HALL + 2, BEARING - 2, 4):
        m.box("body", (1.45, y, CENTRE - .04), (1.8, y + .08, CENTRE + .04), STEEL, flat)
    # hall
    front = -.5
    m.box("body", (2.5, 0, front - .12), (4.4, 2.0, front), DARK, plate, skip=(4,))
    m.box("body", (2.7, .05, front - .2), (4.2, 1.85, front - .1), OLIVE, hatch)
    m.box("body", (-4.4, 2.1, front - .16), (-1.7, 3.7, front), SLATE, vent)
    for x in (2.1, 4.75):
        m.box("body", (x - .14, 2.2, front - .3), (x + .14, 2.45, front), DARK, plate)
        m.box("lamps", (x - .1, 2.12, front - .27), (x + .1, 2.2, front - .05), STEEL, shine(WARM))
    for x in (-3.9, 2.4):
        m.box("body", (x, HALL, CENTRE + 2.2), (x + 1.8, HALL + .9, CENTRE + 4.4), SLATE, vent)


def rotor(m):
    """Up from the bearing."""
    m.prism("rotor", [(3.1, 0), (3.1, .3)], DARK, collar, 20, flat)
    for x in (-2.4, 0, 2.4):
        m.box("rotor", (x - .22, .3, -3.4), (x + .22, .8, 3.9), DARK, plate)
    m.box("rotor", (-3.7, .8, -3.1), (3.7, 1.0, 3.6), DARK, plate)
    m.box("rotor", (-3.5, 1, -2.9), (3.5, 5, 3.4), GREEN, worn(side))
    m.box("rotor", (-3.65, 5, -3.05), (3.65, 5.25, 3.55), GREEN, worn(plate))
    m.box("rotor", (-4.4, .8, -.9), (-3.5, .95, 1.5), DARK, plate)
    rail(m, "rotor", (-4.35, -.85), (-4.35, 1.45), .95, .9)
    m.box("rotor", (1.7, 5.25, -2.4), (3.1, 6.2, -.6), SLATE, vent)
    m.box("rotor", (-3.1, 5.25, -2.5), (-1.8, 5.8, -1.1), STEEL, hatch)
    m.box("rotor", (3.5, 1.6, -2.1), (4, 3.4, -.3), SLATE, fins)
    m.box("rotor", (3.5, 1.6, .5), (3.9, 2.8, 2.4), SLATE, vent)
    # mast of the upper reflector, struts
    m.prism("rotor", [(1.05, 5.25), (.85, 5.8), (.7, 8)], SLATE, ribs, 12, at=(0, 0, 1.7))
    m.box("rotor", (-1.6, 7.7, 1.2), (1.6, 8.3, 2.2), DARK, plate)
    for s in (-1, 1):
        for (x0, y0, z0), (x1, y1, z1), r in (((2.9, 5.25, 3.1), (1.9, 10.4, 2.45), .12), ((2.9, 5.25, -.3), (1.5, 8.1, 1.6), .1), ((3.2, 5.25, 1.5), (6.4, 11.4, 2), .12),
                                              ((2.7, 1.9, 3.4), (2.6, 2.6, 4.5), .15), ((2.7, 4.5, 3.4), (2.6, 4.1, 4.5), .15)):
            tube(m, "rotor", [(s * x0, y0, z0), (s * x1, y1, z1)], r)
    reflector(m, 26, 9.6, 8.6, pitch(np.radians(9)), (0, 12.4, 1.3), 12, 26, 9)
    reflector(m, 19, 5.8, 6.4, yaw(np.pi) @ pitch(np.radians(20)), (0, 3.7, 5.2), 7, 20, 5)
    for node, paint in (("lit", shine(RED)), ("dark", dull(RED))):
        m.box(node, (-.14, 17.1, .4), (.14, 17.45, .7), STEEL, paint)
        for s in (-1, 1):
            m.box(node, (s * 3.4 - .12, 5.25, 3.2), (s * 3.4 + .12, 5.55, 3.44), STEEL, paint)


def relays(m):
    for k in range(len(RELAYS)):
        node = f"relay{k}"
        m.prism(node, [(.4, -.3), (.4, .3)], DARK, plate, 8, flat)
        m.prism(node, [(.55, .3), (1.15, .5), (1.15, 1.2)], WHITE, plate, 14)
        disc(m, node, 1.2, 1.15, True, WHITE, hub, 14)
        for name, paint in (("linked", shine(LINKED)), ("alone", dull((120, 124, 122)))):
            m.box(f"{name}{k}", (-.13, 1.5, -.13), (.13, 1.8, .13), STEEL, paint)


if __name__ == "__main__":
    rig = Mesh()
    body(rig)
    rotor(rig)
    relays(rig)
    page = write(rig, "large_radar", {}, {}, (0, 0, 0), {}, see="MASK")
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

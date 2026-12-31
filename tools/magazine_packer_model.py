"""magazine_packer.glb. Origin = foot of the controller, front -Z.

Usage: magazine_packer_model.py [preview.png]"""
import sys

import numpy as np

import research_lab_model
import seismic_station_model
from assembly_line_models import DARK, SLATE, STEEL, flat, plate, stripes, vent
from basic_mill_model import BRASS, YELLOW, cyl
from mesh_tidy import lining, settle
from research_lab_model import Mesh, hub, write
from radar_station_model import OLIVE
from seismic_station_model import ORANGE, mouth, ribs, strand

BLUE = np.array((66, 104, 142.)) * np.array([.4, .54, .68, .84, .96, 1.08, 1.2, 1.3])[:, None]
INK = DARK * .3
# As in MagazinePackerRenderer.
LANE_Z, LANE_Y, PITCH, HEAD_X, BELT_X = .42, 1.12, .108, 1.328, -.45
ROLLERS = {"roller0": (BELT_X, 1.77, 1.0), "roller1": (BELT_X, 1.95, 1.0)}
SHIFT = np.array((-.5, 0, -.5))


def bench(m):
    b, z = "body", LANE_Z
    m.box(b, (-1, 1, 0), (3, 1.04, 2), DARK, plate)
    m.box(b, (-1, .97, -.02), (3, 1.04, 0), ORANGE, flat)
    m.box(b, (.0, 1.04, z - .13), (3, 1.12, z + .13), SLATE, ribs)
    for side in (z - .16, z + .13):
        m.box(b, (.0, 1.04, side), (3, 1.15, side + .03), STEEL, flat)
    for x in (.0, 2.94):
        m.box(b, (x, 1.04, z - .19), (x + .06, 1.17, z + .19), DARK, plate)
    m.box(b, (-.98, 1.035, z - .14), (-.1, 1.05, z + .14), SLATE, ribs)
    for side in (z - .19, z + .14):
        m.box(b, (-.98, 1.035, side), (-.1, 1.075, side + .05), YELLOW, stripes)
    # full magazines leave through the bench
    m.box(b, (2.62, 1.04, 1.0), (2.98, 1.42, 1.9), SLATE, vent)
    m.box(b, (.12, 1.04, 1.25), (.56, 1.3, 1.85), SLATE, plate)
    m.box(b, (.1, 1.3, 1.23), (.58, 1.33, 1.87), ORANGE, flat)


def feeders(m):
    """Magazines come and go through the dark mouths; depths as in MagazineLane."""
    b, z = "body", LANE_Z
    for lo, hi, face, top in ((.0, HEAD_X - 3.5 * PITCH, 1, 1.6), (HEAD_X + 10.5 * PITCH, 3, 0, 1.6), (-.99, -.72, 1, 1.56)):
        m.box(b, (lo, 1.04, z - .21), (hi, top, z + .21), BLUE, plate)
        m.box(b, (lo - .005, top - .1, z - .218), (hi + .005, top - .05, z + .218), YELLOW, stripes)
        m.box(b, (lo - .005, top, z - .22), (hi + .005, top + .03, z + .22), ORANGE, flat)
        if hi - lo > .4:
            m.box(b, (lo + .08, 1.16, z - .222), (hi - .08, top - .16, z - .2), SLATE, vent)
        x = hi if face else lo
        m.box(b, (x - .004, 1.05, z - .14), (x + .004, top - .13, z + .14), INK, flat)
    m.box(b, (BELT_X - .16, 1.05, .794), (BELT_X + .16, 1.52, .81), INK, flat)


def chain(m):
    for q in range(27):
        x = HEAD_X + (q - 12) * PITCH
        for d in (-.034, .022):
            m.box("chain", (x + d + .003, LANE_Y - .01, LANE_Z - .05), (x + d + .015, LANE_Y + .07, LANE_Z + .05), ORANGE, flat)


def head(m):
    b, x, z = "body", HEAD_X, LANE_Z
    m.box(b, (x - .3, 1.04, .78), (x + .3, 1.95, 1.05), BLUE, plate)
    m.box(b, (x - .3, 1.72, .2), (x + .3, 2.0, 1.05), BLUE, plate)
    m.box(b, (x - .31, 1.74, .19), (x + .31, 1.8, 1.06), YELLOW, stripes)
    # origin = mouth of the magazine; the stem reaches into the housing at any height
    n = "head"
    m.box(n, (x - .035, .17, z - .06), (x + .035, .2, z + .06), ORANGE, plate)
    for d in (-.0155, .0105):
        for side in (-.03, .018):
            m.box(n, (x + d, .012, z + side), (x + d + .005, .18, z + side + .012), STEEL, flat)
    cyl(m, n, (x, .2, z), (x, .52, z), .022, STEEL, flat, 8, flat)


def hopper(m):
    b, x, c = "body", HEAD_X, np.array((HEAD_X, 0, 1.45))
    m.box(b, (x - .4, 1.04, 1.05), (x + .4, 1.9, 1.9), SLATE, vent)
    m.prism(b, [(.2, 1.9), (.5, 2.3), (.5, 2.5)], ORANGE, plate, 12, at=c)
    m.prism(b, [(.5, 2.5), (.53, 2.5), (.53, 2.54), (.46, 2.54)], DARK, flat, 12, at=c)
    lining(m, b, [(.46, 2.34), (.46, 2.54)], ORANGE, plate, 12, c)
    lining(m, b, [(.1, 2.02), (.46, 2.34)], SLATE, flat, 12, c)
    m.prism(b, [(.1, 2.0), (.1, 2.02)], DARK, flat, 12, flat, at=c)
    r = np.random.default_rng(4)
    for _ in range(260):
        a, far, turn, lean = r.uniform(0, 6.28), .4 * np.sqrt(r.uniform()), r.uniform(0, 6.28), r.uniform(-.25, .25)
        p = c + (np.cos(a) * far, 2.352 + .1 * (1 - far / .4) + r.uniform(0, .02), np.sin(a) * far)
        d = np.array((np.cos(turn) * np.cos(lean), np.sin(lean), np.sin(turn) * np.cos(lean)))
        cyl(m, "pile", p - d * .028, p + d * .014, .006, BRASS, flat, 5, flat)
        cyl(m, "pile", p + d * .014, p + d * .03, .004, STEEL if _ % 5 else ORANGE, flat, 5, end=.001)
    m.prism("pile", [(.002, 2.35), (.465, 2.35), (.3, 2.39), (.002, 2.45)], BRASS, strand, 12, at=c)


def belt(m):
    b, x = "body", BELT_X
    m.box(b, (x - .3, 1.04, .8), (x + .3, 1.7, 1.5), BLUE, plate)
    m.box(b, (x - .31, 1.6, .79), (x + .31, 1.66, 1.51), YELLOW, stripes)
    # carries the monitor's arm
    m.box(b, (-1, 1.26, 1.4), (x - .3, 1.86, 1.94), DARK, plate)
    for d in (-.25, .2):
        m.box(b, (x + d, 1.7, .9), (x + d + .05, 2.05, 1.1), ORANGE, plate)
    for name, p in ROLLERS.items():
        cyl(m, name, np.array(p) - (.2, 0, 0), np.array(p) + (.2, 0, 0), .06, STEEL, strand, 12, hub)
    m.box(b, (x - .13, 1.7, 1.15), (x + .13, 1.8, 1.45), SLATE, vent)


def can(m):
    """Open ammunition can; origin = middle of its foot."""
    n, x, z, h, w = "can", .115, .17, .25, .014
    m.box(n, (-x, 0, -z), (x, w, z), OLIVE, flat)
    for s in (-1, 1):
        a, c = sorted((s * x, s * (x - w)))
        m.box(n, (a, w, -z), (c, h, z), OLIVE, plate)
        a, c = sorted((s * z, s * (z - w)))
        m.box(n, (-x + w, w, a), (x - w, h, c), OLIVE, plate)
        a, c = sorted((s * (z + .008), s * z))
        m.box(n, (-.06, .13, a), (.06, .18, c), YELLOW, flat)
        a, c = sorted((s * (x + .008), s * x))
        m.box(n, (a, .06, -z + .03), (c, .1, z - .03), YELLOW, flat)
    m.box("fill", (-x + w, -.012, -z + w), (x - w, 0, z - w), BRASS, strand)


def build():
    for tool in (research_lab_model, seismic_station_model):
        tool.PX = 32
    m = Mesh()
    for part in (bench, chain, head, hopper, belt, feeders, can):
        part(m)
    origin = {k: np.array(p) for k, p in ROLLERS.items()} | {"can": np.zeros(3), "fill": np.zeros(3)}
    faces = []
    for f in m.faces:
        f, o = list(f), origin.get(f[0], -SHIFT)
        f[2] = [np.array(c) - o for c in f[2]]
        if len(f) == 7:
            f[5] = np.array(f[5]) - o
        faces.append(tuple(f))
    m.faces = faces
    settle(m)
    return m


if __name__ == "__main__":
    page = write(build(), "magazine_packer", {}, {k: (np.array(p) + SHIFT).tolist() for k, p in ROLLERS.items()}, (0, 0, 0), {})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

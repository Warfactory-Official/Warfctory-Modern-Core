"""drill_rig.glb: tricone button bit under the tower. Origin = middle of the controller, front -Z.

Usage: drill_rig_model.py [preview.png]"""
import sys

import numpy as np

from assembly_line_models import BRONZE, DARK, SLATE, STEEL, flat, plate
from research_lab_model import Mesh, hub, pitch, quat, write, yaw

LOOP, FEED = 8.0, .04
FOOT = np.array((-1, -3.5, 0))
# Common apex on the bit axis; sin^2 = 3/7 => neighbours touch along a line and the bottom is flat.
HALF = np.arcsin(np.sqrt(3 / 7))
APEX, LENGTH, TOOTH = .15, 1.5, .13
BACK = LENGTH * np.cos(HALF)
# Slant distances from the apex; one cone owns each, the others are grooved there.
ROWS = ((1.28, 0), (1.11, 1), (.94, 2), (.77, 0), (.6, 1), (.43, 2), (.26, 0))
NOSE = (.13, .53, .365)
LAND, GROOVE = -.03, -.145
CARBIDE = np.clip(STEEL.mean(1, keepdims=True) * (1.3, 1.32, 1.36) + 62, 0, 236)
SECTOR, FACET = 2 * np.pi / 3, np.pi / 9


def times(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (aw * bx + ax * bw + ay * bz - az * by, aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw, aw * bw - ax * bx - ay * by - az * bz)


def bright(f, n):
    f.t[:] = 4.6
    f.t[0] = 6.4


def forged(f, n):
    f.t += .3
    f.bevel()
    f.wear(f.w * f.h // 24)


def thread(f, n):
    f.t[:] = 1.4
    f.t[::2] = 5.6


def stud(m, node, size, turn, at):
    """Button along local -Z."""
    m.box(node, (-size, -size, -size * .9), (size, size, size * .6), CARBIDE, bright, turn, at, skip=(4,))


def tooth(m, node, half, length, turn, at):
    """Chisel insert along local -Z, crest along X."""
    neck = length * .45
    m.box(node, (-half, -half, -neck), (half, half, .03), CARBIDE, bright, turn, at, skip=(4, 5))
    crest = np.array((.7, .3)) * half
    up = np.array((0, 0, -1.))
    for n in ((1, 0), (0, 1), (-1, 0), (0, -1)):
        n = np.array((*n, 0.))
        right = np.cross(up, n)
        a, b = abs(n[:2]) @ crest, abs(right[:2]) @ crest
        low, high = n * half + up * neck, n * a + up * length
        corners = [low - right * half, low + right * half, high + right * b, high - right * b]
        lean = n * (length - neck) + up * (half - a)
        m.face(node, 2 * half, np.linalg.norm(high - low), CARBIDE, bright, [turn @ c + at for c in corners],
               turn @ (lean / np.linalg.norm(lean)), cut=(half - b) / half / 2)
    x, y = crest
    m.face(node, 2 * x, 2 * y, CARBIDE, bright, [turn @ np.array(c) + at for c in ((x, -y, -length), (-x, -y, -length), (-x, y, -length), (x, y, -length))], turn @ up)


def wedge(m, k, section, ends):
    """One 20 degree facet of a lathe; section: (apothem, y) anticlockwise with the axis on the left."""
    def point(e, r, y):
        a = (k + e / 2) * FACET
        return np.array((-np.sin(a), 0, -np.cos(a))) * r / np.cos(FACET / 2) + (0, y, 0)

    a = k * FACET
    out = np.array((-np.sin(a), 0, -np.cos(a)))
    for (r0, y0), (r1, y1) in zip(section, section[1:] + section[:1]):
        rise = np.hypot(r1 - r0, y1 - y0)
        n = (out * (y1 - y0) + np.array((0, r0 - r1, 0))) / rise
        quad = [point(1, r0, y0), point(-1, r0, y0), point(-1, r1, y1), point(1, r1, y1)]
        w0, w1 = (2 * r * np.tan(FACET / 2) for r in (r0, r1))
        m.face("bit", max(w0, w1), rise, SLATE, forged, quad, n, cut=max(0, (w0 - w1) / w0 / 2))
    for e, quad in ends:
        a = (k + e / 2) * FACET
        n = np.array((-np.cos(a), 0, np.sin(a))) * e
        w, h = np.ptp(np.array(quad), 0)
        m.face("bit", w, h, SLATE, forged, [point(e, *q) for q in (quad if e < 0 else quad[::-1])], n)


def body(m):
    m.prism("bit", [(.5, 1.88), (.44, 2.06)], BRONZE, thread, 8, cap=flat)
    m.prism("bit", [(.5, 1.7), (.74, 1.72), (.74, 1.84), (.62, 1.9)], STEEL, plate, 8, cap=hub)
    for k in range(3):
        t = yaw(k * SECTOR)
        for side, foot in ((-1, .72), (0, .34), (1, .72)):
            ends = [(e, [(1.62, .34), (1.98, .34), (1.98, .72), (1.62, .72)]) for e in (-1, 1)] if side == 0 else \
                [(side, [(1.62, .72), (1.98, .72), (1.98, 1.3), (1.62, 1.3)]), (side, [(.7, 1.68), (1.62, 1.3), (1.98, 1.3), (.7, 1.8)])]
            wedge(m, k * 6 + side, [(1.62, foot), (1.98, foot), (1.98, 1.3), (.7, 1.8), (.7, 1.68), (1.62, 1.3)], ends)
            turn = yaw(k * SECTOR + side * FACET)
            for y in ((.88, 1.1) if side else (.5, .74, .98)):
                for x in ((0,) if side else (-.16, .16)):
                    stud(m, "bit", .05, turn, turn @ np.array((x, y, -1.98)))
        # Journal block between leg and cone.
        m.box("bit", (-.62, -.62, .03), (.62, .6, .5), DARK, forged, t @ pitch(HALF) @ yaw(np.pi), t @ np.array((0, *axial(BACK))))
        t = yaw((k + .5) * SECTOR)
        a, b = np.array((0, 1.42, -1.6)), np.array((0, 1.78, -.66))
        m.box("bit", (-.3, 0, 0), (.3, np.linalg.norm(b - a), .12), SLATE, forged, t @ pitch(np.arctan2(b[2] - a[2], b[1] - a[1])), t @ a)
        m.box("bit", (-.2, .8, -1.56), (.2, 1.42, -1.2), DARK, forged, t)
        m.box("bit", (-.11, .64, -1.49), (.11, .8, -1.27), BRONZE, flat, t, skip=(2,))


def axial(d):
    return APEX + d * np.sin(HALF), -d * np.cos(HALF)


def ring(rho, h):
    """Slant distance, height above the pitch cone -> (apothem, y) of the cone node."""
    return rho * np.sin(HALF) + h * np.cos(HALF), BACK - rho * np.cos(HALF) + h * np.sin(HALF)


def outline(k):
    line = [(LENGTH, -.16), (LENGTH - .11, -.05)]
    for rho, owner in ROWS:
        if rho > NOSE[k]:
            h = LAND if owner == k else GROOVE
            half = .094 if owner == k else .076
            line += [(rho + half, h), (max(rho - half, NOSE[k]), h)]
    if NOSE[k] < line[-1][0]:
        line.append((NOSE[k], line[-1][1]))
    return line


def cone(m, k):
    node = f"cone{k}"
    m.prism(node, [(.04, 0)] + [ring(*p) for p in outline(k)], STEEL, plate, 16, cap=flat)

    def row(rho, h, n, half, length, lean):
        r, y = ring(rho, h)
        for i in range(n):
            t = yaw((i + .5 * (k % 2)) * 2 * np.pi / n)
            tooth(m, node, half, length, t @ pitch(lean), t @ np.array((0, y, -r)))

    row(LENGTH - .055, -.105, 20, .055, .09, HALF - np.arctan2(.11, .11))
    for rho, owner in ROWS:
        if owner == k:
            row(rho, LAND, max(3, round(rho * np.sin(HALF) * 2 * np.pi / .27)), .062, TOOTH - LAND, HALF)


def seat(k):
    return times(quat((0, 1, 0), k * SECTOR), quat((1, 0, 0), np.pi / 2 + HALF))


def spot(k):
    return yaw(k * SECTOR) @ np.array((0, *axial(BACK)))


def animate():
    keys = np.linspace(0, LOOP, 65)
    tracks = [("bit", "rotation", keys, [quat((0, 1, 0), t / LOOP * 4 * np.pi) for t in keys]),
              ("bit", "translation", keys, [FOOT + (0, FEED * abs(np.sin(t / LOOP * 3 * np.pi)), 0) for t in keys])]
    for k in range(3):
        tracks.append((f"cone{k}", "rotation", keys, [times(seat(k), quat((0, 1, 0), t / LOOP * 6 * np.pi)) for t in keys]))
    return {"work_loop": tracks}


def build():
    m = Mesh()
    body(m)
    for k in range(3):
        cone(m, k)
    return m


if __name__ == "__main__":
    cones = [f"cone{k}" for k in range(3)]
    page = write(build(), "drill_rig", animate(), {n: spot(k).tolist() for k, n in enumerate(cones)}, FOOT.tolist(), {"bit": cones})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

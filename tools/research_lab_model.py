"""research_lab.glb: lab dome on the pad. Origin = foot of the controller, front -Z, dome axis at z = 4.

Usage: research_lab_model.py [preview.png]"""
import json
import os
import struct
import sys
import zlib

import numpy as np
from PIL import Image

from assembly_line_models import ASSETS, BRONZE, DARK, HAZARD, MV, PX, SIDES, SLATE, STEEL, Face, drum, fins, flat, plate, vent

NAME = "research_lab"
SIDES_N = 16
STEP = 2 * np.pi / SIDES_N
WALL = 4.28
DOME = [(4.12, 1.12), (4.0, 2.25), (3.42, 3.45), (2.35, 4.42), (1.0, 4.95)]
FLASKS = [(214, 58, 48), (84, 178, 70), (112, 120, 134), (66, 150, 222), (170, 84, 204), (236, 190, 62)]
CORE = np.array((126, 232, 255.))
GLASS = np.array((142, 196, 208.))
WHITE = np.array((214, 218, 216.))
LOOP = 6.0


def yaw(a):
    return np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])


def pitch(a):
    return np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])


def quat(axis, a):
    return (*(np.array(axis, float) * np.sin(a / 2)), np.cos(a / 2))


class Mesh:
    def __init__(self):
        self.faces, self.serial = [], 0

    def face(self, node, w, h, colours, paint, corners, n, glass=False, cut=0.0):
        """corners: from bottom left, anticlockwise; cut: share of the width missing at each end of the top edge."""
        f = Face(max(1, int(round(w * PX))), max(1, int(round(h * PX))), colours, zlib.crc32(f"{node}/{self.serial}".encode()))
        self.serial += 1
        f.glow = np.zeros((f.h, f.w))
        f.alpha = np.full((f.h, f.w), 255.0)
        paint(f, np.asarray(n, float))
        self.faces.append((node, f, [np.asarray(c, float) for c in corners], np.asarray(n, float), glass, cut))

    def box(self, node, lo, hi, colours, paint, turn=np.eye(3), at=(0, 0, 0), skip=()):
        lo, hi, at = (np.array(v, float) for v in (lo, hi, at))
        for s, axes in enumerate(SIDES):
            if s in skip:
                continue
            n, right, up = (np.array(a, float) for a in axes)
            size = hi - lo
            r, u = right * abs(size @ right) / 2, up * abs(size @ up) / 2
            mid = (lo + hi) / 2 + n * abs(size @ n) / 2
            corners = [turn @ (mid + r * i + u * j) + at for i, j in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
            self.face(node, abs(size @ right), abs(size @ up), colours, paint, corners, turn @ n)

    def prism(self, node, rings, colours, paint, sides=8, cap=None, glass=False, skip=(), at=(0, 0, 0)):
        """rings: (apothem, y) from the bottom up; facet 0 faces -Z."""
        half, at = np.pi / sides, np.array(at, float)

        def point(k, r, y):
            a = 2 * half * k
            return np.array((-np.sin(a) * r / np.cos(half), y, -np.cos(a) * r / np.cos(half))) + at

        for j, ((r0, y0), (r1, y1)) in enumerate(zip(rings, rings[1:])):
            w0, w1, rise = 2 * r0 * np.tan(half), 2 * r1 * np.tan(half), np.hypot(r1 - r0, y1 - y0)
            for k in range(sides):
                if (j, k) in skip:
                    continue
                a = 2 * half * k
                n = np.array((-np.sin(a) * (y1 - y0), r0 - r1, -np.cos(a) * (y1 - y0))) / rise
                # Seen from outside, left is the higher index.
                quad = [point(k + .5, r0, y0), point(k - .5, r0, y0), point(k - .5, r1, y1), point(k + .5, r1, y1)]
                if w1 > w0:
                    self.face(node, w1, rise, colours, paint, quad, n, glass)
                else:
                    self.face(node, w0, rise, colours, paint, quad, n, glass, (w0 - w1) / w0 / 2)
        if cap:
            r, y = rings[-1]
            size = 2 * r / np.cos(half)
            top = Face(max(1, int(round(size * PX))), max(1, int(round(size * PX))), colours, zlib.crc32(f"{node}/{self.serial}".encode()))
            self.serial += 1
            top.glow, top.alpha = np.zeros((top.h, top.w)), np.full((top.h, top.w), 255.0)
            cap(top, np.array((0, 1., 0)))
            rim = [point(k + .5, r, y) for k in range(sides)]
            self.faces.append((node, top, rim, np.array((0, 1., 0)), False, at + (0, y, 0), size))


# ---------------------------------------------------------------- paint


def shine(rgb, strength=1.0):
    def draw(f, n):
        f.rgb[:] = rgb
        f.rgb[0], f.glow[:] = np.minimum(255, np.array(rgb) * 1.25 + 20), strength
    return draw


def dull(rgb):
    def draw(f, n):
        f.rgb[:] = np.array(rgb) * 0.6
        f.rgb[0] = np.array(rgb) * 0.85
    return draw


def skirt(kind):
    def draw(f, n):
        if f.w < 20:
            return plate(f, n)
        f.bevel()
        f.bevel(0, 0, f.w, 3)
        f.bevel(0, f.h - 3, f.w, 3)
        if kind == 0:
            f.louvre(4, 5, f.w - 8, f.h - 9)
        elif kind == 1:
            f.bevel(3, 4, f.w - 6, f.h - 8, sunk=True)
            f.t[5:f.h - 5, 4:f.w - 4] = 1.4
            for x in range(6, f.w - 6, 5):
                f.set(x, 5, 1, f.h - 10, 5.8)
                f.set(x + 1, 5, 1, f.h - 10, 3.6)
                f.set(x + 2, 5, 1, f.h - 10, 1)
        elif kind == 2:
            for y in (5, 9):
                f.set(2, y, f.w - 4, 1, 6)
                f.set(2, y + 1, f.w - 4, 1, 3.6)
                f.set(2, y + 2, f.w - 4, 1, 0.6)
            for x in (6, f.w - 9):
                f.bevel(x, 4, 3, f.h - 7)
        else:
            f.bevel(5, 4, 9, f.h - 7, sunk=True)
            f.bevel(6, 5, 7, f.h - 9)
            f.hazard(f.w - 9, 5, 6, f.h - 10)
        for x in (1, f.w - 3):
            f.rivet(x, f.h - 3)
            f.rivet(x, 1)
        f.wear(f.w * f.h // 50)
    return draw


def pane(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    f.rgb[:] = GLASS
    f.alpha[:] = 46
    f.alpha[(x + y) % 23 < 5] = 74
    streak = ((x + y) % 23 == 7) & (y > 2) & (y < f.h - 3) & (y * 7 % 19 < 12)
    f.rgb[streak], f.alpha[streak] = (232, 246, 248), 190
    for a in (y == 0, y == f.h - 1):
        f.rgb[a], f.alpha[a] = GLASS * 0.72, 120


def hub(f, n):
    """Lid of the cap."""
    y, x = np.mgrid[0:f.h, 0:f.w]
    r = np.hypot(x + .5 - f.w / 2, y + .5 - f.h / 2) / (f.w / 2)
    f.t = np.select([r > .82, r > .74, r > .4, r > .32], [5.6, .8, f.t, .8], 4.6)
    for a in np.arange(8) * np.pi / 4:
        f.rivet(int(f.w / 2 + np.cos(a) * f.w * .29), int(f.h / 2 + np.sin(a) * f.h * .29))


def deck(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    dx, dy = x + .5 - f.w / 2, y + .5 - f.h / 2
    r = np.hypot(dx, dy) / PX
    f.t[:] = 2.6 + 0.9 * (f.rng.random((f.h, f.w)) - .5)
    tread = ((x + 2 * y) % 8 == 0) | ((2 * x - y) % 8 == 1)
    f.t[tread & (r > 2.35)] = 4.6
    f.t[(x % 16 == 0) | (y % 16 == 0)] = 0.8
    ring = (r > 2.12) & (r < 2.32)
    f.rgb[ring] = HAZARD[((np.degrees(np.arctan2(dy, dx))[ring] // 9) % 2).astype(int)]


def screen(on):
    def draw(f, n):
        plate(f, n)
        if min(f.w, f.h) < 7 or f.w < f.h:
            return
        ink = np.array((104, 232, 178.)) if on else np.array((30, 62, 54.))
        f.rgb[2:-2, 2:-2] = (14, 32, 34) if on else (12, 20, 22)
        line = np.cumsum(f.rng.integers(-1, 2, f.w)) + f.h // 2
        for x in range(3, f.w - 3):
            y = int(np.clip(line[x], 3, f.h - 4))
            f.rgb[y, x] = ink
            if on:
                f.glow[y, x] = 1
        if on:
            f.glow[2:-2, 2:-2] = np.maximum(f.glow[2:-2, 2:-2], .55)
    return draw


def keys(f, n):
    plate(f, n)
    if n[1] > .4 and f.w > 8:
        for y in range(2, f.h - 2, 2):
            for x in range(3, f.w - 3, 2):
                f.set(x, y, 1, 1, 6.6 if f.rng.random() < .8 else 0.5)


def bottle(f, n):
    f.rgb[:] = GLASS
    f.alpha[:] = 38
    if f.rng.random() < .3 and f.h > 3:
        f.rgb[1:-2, f.w // 2], f.alpha[1:-2, f.w // 2] = (236, 248, 250), 170


# ---------------------------------------------------------------- parts


def shell(m):
    skip = {(0, 0)}
    m.prism("shell", [(WALL + .1, 0), (WALL + .1, .12), (3.97, .12)], SLATE, flat, SIDES_N, skip=skip)
    for k in range(SIDES_N):
        if k:
            r, half = WALL, np.pi / SIDES_N
            wide = 2 * r * np.tan(half)
            t = yaw(k * STEP)
            panel = skirt((0, 1, 3, 2)[k % 4])
            m.box("shell", (-wide / 2, .12, -r), (wide / 2, .92, -r + .3), (STEEL, SLATE)[k % 2], lambda f, n: (flat if abs(n[1]) > .5 else panel)(f, n), t)
        t = yaw((k + .5) * STEP)
        edge = WALL / np.cos(np.pi / SIDES_N)
        m.box("shell", (-.1, 0, -edge - .08), (.1, 1.0, -edge + .16), STEEL, plate, t)
    m.prism("shell", [(WALL + .02, .92), (WALL + .12, .98), (WALL + .12, 1.08), (DOME[0][0] - .02, 1.14)], STEEL, flat, SIDES_N)
    m.prism("shell", [(3.9, 1.14), (3.98, .02)], DARK, vent, SIDES_N)
    for k in range(SIDES_N):
        for (r0, y0), (r1, y1) in zip(DOME, DOME[1:]):
            heavy = k % 2 == 0
            if not heavy and r1 < 2:
                continue
            w = .085 if heavy else .035
            a, b = (np.array((0, y, -r / np.cos(np.pi / SIDES_N))) for r, y in ((r0, y0), (r1, y1)))
            d = b - a
            tilt = yaw((k + .5) * STEP) @ pitch(np.arctan2(d[2], d[1]))
            m.box("shell", (-w, -.03, -w * .9), (w, np.linalg.norm(d) + .03, w * .9), STEEL if heavy else SLATE, flat, tilt, yaw((k + .5) * STEP) @ a)
    for r, y in DOME[1:4]:
        wide = 2 * (r + .03) * np.tan(np.pi / SIDES_N)
        for k in range(SIDES_N):
            m.box("shell", (-wide / 2, y - .05, -r - .05), (wide / 2, y + .05, -r + .05), STEEL, flat, yaw(k * STEP), skip=(0, 1))
    m.prism("shell", [(.002, 4.82), (1.1, 4.82), (1.16, 5.0), (1.16, 5.12), (.95, 5.24)], STEEL, flat, SIDES_N, cap=hub)
    m.prism("shell", [(.42, 5.24), (.42, 5.46), (.3, 5.54)], SLATE, vent, 8, cap=hub)
    m.prism("shell", [(.55, 4.3), (.95, 4.85)], SLATE, plate, 8, cap=plate)
    m.prism("shell", [(.002, 3.95), (.2, 3.95), (.2, 4.1), (.55, 4.3)], BRONZE, plate, 8)
    for k, a in enumerate((2, 6, 10, 14)):
        t = yaw(a * STEP)
        m.box("shell", (-.46, 0, -WALL - .5), (.46, .5, -WALL + .05), MV if k % 2 else SLATE, fins if k % 2 else vent, t)
        for x in (-.28, .16):
            m.box("shell", (x, .5, -WALL - .34), (x + .12, .8, -WALL - .22), BRONZE, flat, t)
            m.box("shell", (x, .68, -WALL - .24), (x + .12, .8, -WALL + .05), BRONZE, flat, t)
    m.prism("glass", DOME, STEEL, pane, SIDES_N, glass=True)
    for s in (-1, 1):
        m.box("shell", (s * .68 - .18, 0, -WALL - .06), (s * .68 + .18, 1.0, -WALL + .2), STEEL, plate)


def benches(m):
    for k, a in enumerate((3, 5.5, 8, 10.5, 13)):
        t = yaw(a * STEP)
        m.box("shell", (-.62, .02, -3.78), (.62, .62, -3.2), SLATE, vent, t)
        m.box("shell", (-.68, .62, -3.84), (.68, .7, -3.12), STEEL, flat, t)
        if k % 2 == 0:
            m.box("shell", (-.44, .7, -3.7), (.44, 1.26, -3.6), DARK, plate, t, skip=(4,))
            for node, on in (("off", False), ("on", True)):
                m.box(node, (-.44, .7, -3.601), (.44, 1.26, -3.6), DARK, screen(on), t, skip=(0, 1, 2, 3, 5))
            m.box("shell", (-.32, .7, -3.46), (.32, .75, -3.2), STEEL, keys, t)
        else:
            m.box("shell", (-.46, .7, -3.7), (-.1, 1.3, -3.34), MV, vent, t)
            m.box("shell", (.06, .7, -3.6), (.46, .86, -3.24), STEEL, plate, t)
            m.box("shell", (.2, .86, -3.5), (.3, 1.24, -3.4), DARK, flat, t)
            m.box("shell", (.08, 1.16, -3.54), (.42, 1.28, -3.22), STEEL, drum, t)


def middle(m):
    m.prism("shell", [(3.98, .02), (3.97, .03)], SLATE, flat, SIDES_N, cap=deck)
    m.prism("shell", [(1.12, .02), (1.12, .3), (1.0, .4)], SLATE, plate, 8, cap=hub)
    m.prism("shell", [(.62, .4), (.62, .72), (.42, .9)], STEEL, vent, 8, cap=hub)
    m.prism("carousel", [(.002, .34), (1.9, .34), (1.98, .42), (1.98, .5), (1.86, .56)], STEEL, flat, SIDES_N, cap=hub)
    for k, rgb in enumerate(FLASKS):
        a = k * np.pi / 3
        at = yaw(a) @ np.array((0, .56, -1.52))
        m.prism("carousel", [(.3, 0), (.3, .07)], DARK, flat, 8, cap=flat, at=at)
        for node, paint in (("carousel", dull(rgb)), (f"dose{k}", shine(rgb))):
            lit = node != "carousel"
            m.prism(node, [(.2 + .008 * lit, .07), (.2 + .008 * lit, .5 + .012 * lit)], STEEL, paint, 8, cap=paint, at=(0, 0, 0) if lit else at)
        m.prism("flask", [(.25, .07), (.25, .56), (.11, .78), (.11, .94)], STEEL, bottle, 8, glass=True, at=at)
        m.prism("carousel", [(.002, .94), (.14, .94), (.14, 1.03)], BRONZE, flat, 8, cap=flat, at=at)
    core = [(.002, -.44), (.12, -.44), (.36, -.22), (.42, 0), (.36, .22), (.12, .44)]
    m.prism("ember", core, STEEL, dull(CORE), 8, cap=dull(CORE))
    m.prism("core", [(r * 1.04, y * 1.04) for r, y in core], STEEL, shine(CORE), 8, cap=shine(CORE))
    m.prism("beam", [(.07, .4), (.07, 2.0)], STEEL, shine(CORE), 8)
    m.prism("beam", [(.1, -1.12), (.07, -.4)], STEEL, shine(CORE), 8)
    for node, r, colours, turned in (("ringa", .98, BRONZE, 0), ("ringb", .76, STEEL, np.pi / 2)):
        t, hoop = yaw(turned) @ np.array([[1, 0, 0], [0, 0, 1], [0, -1, 0]]), Mesh()
        hoop.serial = m.serial
        hoop.prism(node, [(r - .03, -.07), (r + .07, -.07), (r + .07, .07), (r - .03, .07), (r - .03, -.07)], colours, plate, SIDES_N)
        m.serial = hoop.serial
        m.faces += [(f[0], f[1], [t @ c for c in f[2]], t @ f[3], *f[4:]) for f in hoop.faces]
    lamp = shine((255, 214, 138))
    for node, paint in (("off", dull((255, 214, 138))), ("on", lamp)):
        for k in range(1, SIDES_N):
            m.box(node, (-.2, .99, -WALL - .15), (.2, 1.06, -WALL - .1), DARK, paint, yaw(k * STEP))
        m.prism(node, [(.002, 5.04), (1.18, 5.04), (1.18, 5.09), (.002, 5.09)], DARK, paint, SIDES_N)
        m.prism(node, [(.002, .31), (1.14, .31), (1.14, .36), (.002, .36)], DARK, dull(CORE) if node == "off" else shine(CORE), 8)


# ---------------------------------------------------------------- file


def animate():
    """clip -> [(node, path, times, values)]"""
    gone, full = (1e-3,) * 3, (1, 1, 1)
    turns = np.linspace(0, 1, 13)
    work = [("carousel", "rotation", turns * LOOP, [quat((0, 1, 0), v * 2 * np.pi) for v in turns]),
            ("ringa", "rotation", turns * LOOP, [quat((1, 0, 0), v * 4 * np.pi) for v in turns]),
            ("ringb", "rotation", turns * LOOP, [quat((0, 0, 1), -v * 4 * np.pi) for v in turns])]
    beat = np.linspace(0, LOOP, 25)
    work += [("core", "scale", beat, [(1.07 + .09 * np.sin(b * 2 * np.pi / 1.5),) * 3 for b in beat]),
             ("beam", "scale", beat, [(1 + .45 * np.sin(b * 2 * np.pi / .75 + .6), 1, 1 + .45 * np.sin(b * 2 * np.pi / .75 + .6)) for b in beat])]
    for k in range(6):
        t0 = k * LOOP / 6
        times, values = [0], [gone if k else full]
        if k:
            times += [t0 - .05, t0]
            values += [gone, full]
        end = t0 + 1.6 * LOOP / 6
        if end < LOOP:
            times += [end, end + .05, LOOP]
            values += [full, gone, gone]
        else:
            times += [LOOP]
            values += [full]
        if not k:
            times, values = [0, end, end + .05, LOOP - .05, LOOP], [full, full, gone, gone, full]
        work.append((f"dose{k}", "scale", times, values))
    still = [0, 1]
    idle = [(n, "scale", still, [gone, gone]) for n in ("on", "core", "beam", *(f"dose{k}" for k in range(6)))]
    idle += [(n, "scale", still, [full, full]) for n in ("off", "ember")]
    idle += [(n, "rotation", still, [(0, 0, 0, 1)] * 2) for n in ("carousel", "ringa", "ringb")]
    work += [(n, "scale", still[:1] + [LOOP], [gone, gone]) for n in ("off", "ember")]
    work += [("on", "scale", [0, LOOP], [full, full])]
    return {"idle_loop": idle, "work_loop": work}


def write(m, name, clips, places, axis, parents, see="BLEND"):
    """places: node -> origin, else axis; parents: node -> [children]"""
    faces = m.faces
    order = sorted(range(len(faces)), key=lambda i: -faces[i][1].h)
    area = sum((f[1].w + 2) * (f[1].h + 2) for f in faces)
    width = 2 ** int(np.ceil(np.log2(max(max(f[1].w for f in faces) + 2, np.sqrt(area)))))
    at, x, y, row = {}, 0, 0, 0
    for i in order:
        f = faces[i][1]
        if x + f.w + 2 > width:
            x, y, row = 0, y + row, 0
        at[i] = (x + 1, y + 1)
        x, row = x + f.w + 2, max(row, f.h + 2)
    height = 2 ** int(np.ceil(np.log2(y + row)))
    sheet, glow = np.zeros((height, width, 4), np.uint8), np.zeros((height, width, 3), np.uint8)
    for i, (x, y) in at.items():
        f = faces[i][1]
        rgb = f.image().clip(0, 255)
        area = slice(y - 1, y + f.h + 1), slice(x - 1, x + f.w + 1)
        sheet[area] = np.pad(np.dstack([rgb, f.alpha]), ((1, 1), (1, 1), (0, 0)), mode="edge")
        glow[area] = np.pad(rgb * f.glow[..., None], ((1, 1), (1, 1), (0, 0)), mode="edge")
    blob, views, accessors, meshes = bytearray(), [], [], []

    def accessor(values, kind, component=5126, target=34962):
        a = np.asarray(values, np.float32 if component == 5126 else np.uint16)
        while len(blob) % 4:
            blob.append(0)
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": a.nbytes, **({"target": target} if target else {})})
        blob.extend(a.tobytes())
        extra = {"min": np.atleast_1d(a.min(0)).tolist(), "max": np.atleast_1d(a.max(0)).tolist()} if kind == "VEC3" or not target else {}
        accessors.append({"bufferView": len(views) - 1, "componentType": component, "count": len(a), "type": kind, **extra})
        return len(accessors) - 1

    names, tris = list(dict.fromkeys(f[0] for f in faces)), 0
    for node in names:
        prims = []
        for glass in (False, True):
            pos, nor, uv, index = [], [], [], []
            for i, face in enumerate(faces):
                if face[0] != node or face[4] != glass:
                    continue
                f, corners, n, (x, y), k = face[1], face[2], face[3], at[i], len(pos)
                pos += corners
                nor += [n] * len(corners)
                if len(face) == 7:
                    middle, size = face[5], face[6]
                    uv += [((x + f.w * ((c - middle)[0] / size + .5)) / width, (y + f.h * ((c - middle)[2] / size + .5)) / height) for c in corners]
                elif len(face) == 8:
                    uv += [((x + u * f.w) / width, (y + v * f.h) / height) for u, v in face[5]]
                else:
                    c = face[5] * f.w
                    uv += [(x / width, (y + f.h) / height), ((x + f.w) / width, (y + f.h) / height), ((x + f.w - c) / width, y / height), ((x + c) / width, y / height)]
                for q in range(1, len(corners) - 1):
                    tri = [k, k + q, k + q + 1]
                    a, b, c = (pos[t] for t in tri)
                    index += tri if np.cross(b - a, c - a) @ n >= 0 else tri[::-1]
            if pos:
                tris += len(index) // 3
                prims.append({"attributes": {"POSITION": accessor(pos, "VEC3"), "NORMAL": accessor(nor, "VEC3"), "TEXCOORD_0": accessor(uv, "VEC2")},
                              "indices": accessor(index, "SCALAR", 5123, 34963), "material": int(glass)})
        meshes.append({"name": node, "primitives": prims})
    out = [{"name": n, "mesh": i, "translation": list(places.get(n, axis)), "rotation": [0, 0, 0, 1], "scale": [1, 1, 1]} for i, n in enumerate(names)]
    ride = []
    for parent, children in parents.items():
        out[names.index(parent)]["children"] = [names.index(c) for c in children]
        ride += out[names.index(parent)]["children"]
    animations = []
    for clip, tracks in clips.items():
        samplers, channels = [], []
        for node, path, times, values in tracks:
            channels.append({"sampler": len(samplers), "target": {"node": names.index(node), "path": path}})
            samplers.append({"input": accessor(times, "SCALAR", target=None), "output": accessor(values, "VEC4" if path == "rotation" else "VEC3", target=None),
                             "interpolation": "LINEAR"})
        animations.append({"name": clip, "samplers": samplers, "channels": channels})
    material = {"pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "metallicFactor": 0, "roughnessFactor": 1}}
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [i for i in range(len(out)) if i not in ride]}], "nodes": out, "meshes": meshes,
           "materials": [{"name": "body", **material, "emissiveTexture": {"index": 1}, "emissiveFactor": [1, 1, 1]},
                         {"name": "glass", **material, "alphaMode": see, "doubleSided": True}],
           "textures": [{"sampler": 0, "source": 0}, {"sampler": 0, "source": 1}],
           "samplers": [{"magFilter": 9728, "minFilter": 9728, "wrapS": 33071, "wrapT": 33071}],
           "images": [{"mimeType": "image/png", "extras": {"resourceLocation": f"wfcore:textures/model/{name}{s}.png"}} for s in ("", "_glow")],
           "animations": animations, "accessors": accessors, "bufferViews": views, "buffers": [{"byteLength": 0}]}
    while len(blob) % 4:
        blob.append(0)
    doc["buffers"][0]["byteLength"] = len(blob)
    text = json.dumps(doc, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    with open(os.path.join(ASSETS, f"model/{name}.glb"), "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(blob)))
        f.write(struct.pack("<I4s", len(text), b"JSON") + text + struct.pack("<I4s", len(blob), b"BIN\0") + blob)
    Image.fromarray(sheet).save(os.path.join(ASSETS, f"textures/model/{name}.png"), optimize=True)
    Image.fromarray(glow).save(os.path.join(ASSETS, f"textures/model/{name}_glow.png"), optimize=True)
    print(name, f"{width}x{height}", tris, "tris", len(names), "nodes")
    return Image.fromarray(sheet)


if __name__ == "__main__":
    from mesh_tidy import settle
    lab = Mesh()
    shell(lab)
    benches(lab)
    middle(lab)
    settle(lab)
    heart, doses = (0, 2.05, 4), [f"dose{k}" for k in range(6)]
    spots = {n: heart for n in ("core", "ember", "beam", "ringa", "ringb")} | {"flask": (0, 0, 0)}
    spots |= {d: (yaw(k * np.pi / 3) @ np.array((0, .56, -1.52))).tolist() for k, d in enumerate(doses)}
    page = write(lab, NAME, animate(), spots, (0, 0, 4), {"carousel": ["flask", *doses]})
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

"""assembly_engine(_tank).glb + icons of vehicle_engine_*: stand-in engines of the vehicle factories, in the look of the CombinedAssault vehicle sheets
(base colour only, shading baked in, 190 px a block). x right, y up, belts at +z; about the middle of the bounds.

Usage: engine_models.py"""
import json
import os
import shutil
import struct
import tempfile
from multiprocessing import Process

import numpy as np
from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/wfcore")
PX = 190
VOXEL = 0.012

#            colour           speckle brushed  wear  grime
LOOK = {
    "iron": ((74, 77, 71), .10, 0, .30, .75),
    "alloy": ((136, 134, 127), .06, .05, .15, .65),
    "steel": ((112, 111, 107), .04, .10, .20, .60),
    "cover": ((128, 52, 40), .04, 0, .55, .60),
    "rust": ((108, 76, 56), .20, 0, .10, .70),
    "rubber": ((40, 39, 38), .05, 0, .12, .35),
    "ochre": ((158, 118, 50), .03, 0, .45, .60),
    "olive": ((88, 92, 70), .04, 0, .50, .65),
    "black": ((30, 30, 30), .05, 0, .25, .40),
}


def unit(v):
    v = np.asarray(v, float)
    return v / max(np.linalg.norm(v), 1e-12)


def about(axis, degrees):
    a = np.radians(degrees)
    c, s, (i, j) = np.cos(a), np.sin(a), {0: (1, 2), 1: (2, 0), 2: (0, 1)}[axis]
    m = np.eye(3)
    m[i, i], m[i, j], m[j, i], m[j, j] = c, -s, s, c
    return m


class Engine:
    def __init__(self):
        self.islands = []
        self.turn, self.pivot, self.shift = np.eye(3), np.zeros(3), np.zeros(3)

    def leaning(self, axis, degrees, pivot):
        self.turn, self.pivot = about(axis, degrees), np.array(pivot, float)

    def upright(self):
        self.turn, self.pivot = np.eye(3), np.zeros(3)

    def island(self, look, edge=False, bolts=(), lines=(), frame=0.0):
        """bolts (u, v, r), lines (u0, v0, u1, v1), blocks; frame = dark seam this far inside the rim, 0 = none."""
        self.islands.append(dict(look=look, edge=edge, bolts=list(bolts), lines=list(lines), frame=frame, tris=[]))
        return self.islands[-1]["tris"]

    def face(self, to, points, normals, uv):
        p = [self.pivot + self.turn @ (np.asarray(q, float) - self.pivot) + self.shift for q in points]
        n = [self.turn @ unit(q) for q in normals]
        for k in range(1, len(p) - 1):
            t = [0, k, k + 1]
            g = np.cross(p[k] - p[0], p[k + 1] - p[0])
            if np.linalg.norm(g) < 1e-9:
                continue
            if g @ sum(n[i] for i in t) < 0:
                t = [0, k + 1, k]
            to.append(([p[i] for i in t], [n[i] for i in t], [uv[i] for i in t]))

    def box(self, lo, hi, look, bevel=.012, bolts=0.0, frame=0.0, ribs=0.0):
        """bolts, ribs: spacing along each side big enough, 0 = none."""
        lo, hi = np.array(lo, float), np.array(hi, float)
        size, mid = hi - lo, (lo + hi) / 2
        b = 0 if size.min() < .035 else min(bevel, size.min() * .4)
        h = size / 2
        for a in range(3):
            i, j = (a + 1) % 3, (a + 2) % 3
            for s in (-1, 1):
                n = np.eye(3)[a] * s
                wi, wj = h[i] - b, h[j] - b
                spots, marks = [], []
                if bolts and min(wi, wj) > .035:
                    for u in np.linspace(-wi + .018, wi - .018, max(2, int(2 * wi / bolts) + 1)):
                        spots += [(u, -wj + .018, .0085), (u, wj - .018, .0085)]
                    for v in np.linspace(-wj + .018, wj - .018, max(2, int(2 * wj / bolts) + 1))[1:-1]:
                        spots += [(-wi + .018, v, .0085), (wi - .018, v, .0085)]
                if ribs and min(wi, wj) > .04:
                    long = wi >= wj
                    for u in np.arange(-max(wi, wj) + ribs, max(wi, wj) - ribs * .5, ribs):
                        e = min(wi, wj) - .03
                        marks.append((u, -e, u, e) if long else (-e, u, e, u))
                to = self.island(look, bolts=spots, lines=marks, frame=frame)
                q = []
                for x, y in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                    c = n * h[a]
                    c[i], c[j] = x * wi, y * wj
                    q.append((mid + c, (x * wi, y * wj)))
                self.face(to, [p for p, _ in q], [n] * 4, [t for _, t in q])
        if not b:
            return
        for a in range(3):
            i, j = (a + 1) % 3, (a + 2) % 3
            for x in (-1, 1):
                for y in (-1, 1):
                    p, m = [], []
                    for z, (di, dj) in ((-1, (0, b)), (1, (0, b)), (1, (b, 0)), (-1, (b, 0))):
                        c = np.zeros(3)
                        c[a], c[i], c[j] = z * (h[a] - b), x * (h[i] - di), y * (h[j] - dj)
                        p.append(mid + c)
                        o = np.zeros(3)
                        o[i if di == 0 else j] = x if di == 0 else y
                        m.append(o)
                    w = h[a] - b
                    self.face(self.island(look, edge=b < .025), p, m, [(-w, 0), (w, 0), (w, b * 1.41), (-w, b * 1.41)])
        corner = self.island(look, edge=True)
        for k in range(8):
            s = np.array([1 if k >> i & 1 else -1 for i in range(3)], float)
            p = [mid + s * (h - b * (1 - np.eye(3)[i])) for i in range(3)]
            self.face(corner, p, [np.eye(3)[i] * s for i in range(3)], [(k * .02, 0), (k * .02 + b, 0), (k * .02, b)])

    def lathe(self, at, axis, profile, look, steps=16, caps=True, bolts=0, smooth=.75):
        """profile [(distance along axis, radius)]; every sharp step in it starts a new patch."""
        at, a = np.array(at, float), unit(axis)
        e1 = unit(np.cross(a, (0, 1, 0) if abs(a[1]) < .9 else (1, 0, 0)))
        e2 = np.cross(a, e1)
        ring = [(np.cos(t), np.sin(t)) for t in np.linspace(0, 2 * np.pi, steps + 1)]
        out = [unit((-(r1 - r0), d1 - d0)) for (d0, r0), (d1, r1) in zip(profile, profile[1:])]
        for k, ((d0, r0), (d1, r1)) in enumerate(zip(profile, profile[1:])):
            n0 = unit(out[k] + out[k - 1]) if k and out[k] @ out[k - 1] > smooth else out[k]
            n1 = unit(out[k] + out[k + 1]) if k + 1 < len(out) and out[k] @ out[k + 1] > smooth else out[k]
            flat = abs(d1 - d0) < 1e-6 or abs(r1 - r0) > 3 * abs(d1 - d0)
            big = max(r0, r1)
            spots = [(np.cos(t) * (r0 + r1) / 2, np.sin(t) * (r0 + r1) / 2, .008) for t in np.linspace(0, 2 * np.pi, bolts, endpoint=False)] if flat and bolts else []
            to = self.island(look, bolts=spots, edge=not flat and abs(d1 - d0) < .014)
            wide = np.hypot(d1 - d0, r1 - r0)
            for (c0, s0), (c1, s1), i in zip(ring, ring[1:], range(steps)):
                w0, w1 = e1 * c0 + e2 * s0, e1 * c1 + e2 * s1
                p = [at + a * d0 + w0 * r0, at + a * d0 + w1 * r0, at + a * d1 + w1 * r1, at + a * d1 + w0 * r1]
                m = [a * n0[0] + w0 * n0[1], a * n0[0] + w1 * n0[1], a * n1[0] + w1 * n1[1], a * n1[0] + w0 * n1[1]]
                if flat:
                    uv = [(c0 * r0, s0 * r0), (c1 * r0, s1 * r0), (c1 * r1, s1 * r1), (c0 * r1, s0 * r1)]
                else:
                    u = 2 * np.pi * big / steps
                    uv = [(i * u, 0), (i * u + u, 0), (i * u + u, wide), (i * u, wide)]
                self.face(to, p, m, uv)
        for (d, r), s in ((profile[0], -1), (profile[-1], 1)) if caps else ():
            if r > 1e-4:
                spots = [(np.cos(t) * r * .78, np.sin(t) * r * .78, .008) for t in np.linspace(0, 2 * np.pi, bolts, endpoint=False)] if bolts else []
                to = self.island(look, bolts=spots)
                self.face(to, [at + a * d + (e1 * c + e2 * q) * r for c, q in ring[:-1]], [a * s] * steps, [(c * r, q * r) for c, q in ring[:-1]])

    def tube(self, path, r, look, sides=8, bend=3, caps=True):
        """Through the points, corners rounded; r a number or one a point."""
        path = [np.array(p, float) for p in path]
        r = [r] * len(path) if np.isscalar(r) else list(r)
        at, wide = [path[0]], [r[0]]
        for k in range(1, len(path) - 1):
            a, b = path[k - 1] - path[k], path[k + 1] - path[k]
            cut = min(np.linalg.norm(a), np.linalg.norm(b)) * .45
            a, b = path[k] + unit(a) * cut, path[k] + unit(b) * cut
            for t in np.linspace(0, 1, bend + 1):
                at.append(a * (1 - t) ** 2 + path[k] * 2 * t * (1 - t) + b * t * t)
                wide.append(r[k])
        at.append(path[-1])
        wide.append(r[-1])
        way = [unit(at[min(i + 1, len(at) - 1)] - at[max(i - 1, 0)]) for i in range(len(at))]
        e = unit(np.cross(way[0], (0, 1, 0) if abs(way[0][1]) < .9 else (1, 0, 0)))
        to, along, last = self.island(look), 0, None
        turn = np.linspace(0, 2 * np.pi, sides + 1)
        for p, w, q in zip(at, way, wide):
            e = unit(e - w * (e @ w))
            f = np.cross(w, e)
            ring = [(p + (e * np.cos(t) + f * np.sin(t)) * q, e * np.cos(t) + f * np.sin(t)) for t in turn]
            if last:
                step = np.linalg.norm(p - last[1])
                u = 2 * np.pi * max(wide) / sides
                for i in range(sides):
                    c = (last[0][i], last[0][i + 1], ring[i + 1], ring[i])
                    self.face(to, [x[0] for x in c], [x[1] for x in c], [(along, i * u), (along, i * u + u), (along + step, i * u + u), (along + step, i * u)])
                along += step
            elif caps:
                self.face(self.island(look), [x[0] for x in ring[:-1]], [-w] * sides, [(np.cos(t) * q, np.sin(t) * q) for t in turn[:-1]])
            last = ring, p
        if caps:
            self.face(self.island(look), [x[0] for x in ring[:-1]], [w] * sides, [(np.cos(t) * q, np.sin(t) * q) for t in turn[:-1]])

    def belt(self, wheels, z, half, thick=.009):
        """Taut round the wheels (x, y, r): the hull of their rims."""
        pts = np.array([(x + r * np.cos(t), y + r * np.sin(t)) for x, y, r in wheels for t in np.linspace(0, 2 * np.pi, 24, endpoint=False)])
        pts = pts[np.lexsort((pts[:, 1], pts[:, 0]))]

        def chain(side):
            out = []
            for p in side:
                while len(out) > 1 and np.cross([*(out[-1] - out[-2]), 0], [*(p - out[-2]), 0])[2] <= 0:
                    out.pop()
                out.append(p)
            return out[:-1]
        loop = np.array(chain(pts) + chain(pts[::-1]))
        d = np.roll(loop, -1, 0) - np.roll(loop, 1, 0)
        n = np.stack([d[:, 1], -d[:, 0]], 1) / np.linalg.norm(d, axis=1)[:, None]
        skin, back, sides = self.island("rubber"), self.island("rubber"), self.island("rubber", edge=True)
        along = 0
        for i in range(len(loop)):
            j = (i + 1) % len(loop)
            step = np.linalg.norm(loop[j] - loop[i])
            v3 = lambda q, m, s, out: (*(q + m * out), z + s * half)
            self.face(skin, [v3(loop[i], n[i], -1, thick), v3(loop[j], n[j], -1, thick), v3(loop[j], n[j], 1, thick), v3(loop[i], n[i], 1, thick)],
                      [(*n[i], 0), (*n[j], 0), (*n[j], 0), (*n[i], 0)], [(along, 0), (along + step, 0), (along + step, half * 2), (along, half * 2)])
            self.face(back, [v3(loop[i], n[i], -1, 0), v3(loop[j], n[j], -1, 0), v3(loop[j], n[j], 1, 0), v3(loop[i], n[i], 1, 0)],
                      [(*-n[i], 0), (*-n[j], 0), (*-n[j], 0), (*-n[i], 0)], [(along, 0), (along + step, 0), (along + step, half * 2), (along, half * 2)])
            for s in (-1, 1):
                self.face(sides, [v3(loop[i], n[i], s, 0), v3(loop[j], n[j], s, 0), v3(loop[j], n[j], s, thick), v3(loop[i], n[i], s, thick)], [(0, 0, s)] * 4,
                          [(along, s * .02), (along + step, s * .02), (along + step, s * .02 + thick), (along, s * .02 + thick)])
            along += step


def motor(e, half, cylinders):
    """V engine, block `half` long either way."""
    ports = np.linspace(-half + .1, half - .1, cylinders)
    e.box((-.2, -.46, -half + .06), (.2, -.33, half * .3), "black", .03)
    e.box((-.17, -.39, half * .2), (.17, -.33, half - .06), "black", .02)
    e.box((-.235, -.335, -half + .02), (.235, -.305, half - .02), "iron", .006, bolts=.09)
    e.box((-.215, -.31, -half), (.215, .06, half), "iron", .016)
    e.box((-.12, .03, -half + .02), (.12, .21, half - .02), "iron", .02)
    for s in (-1, 1):
        for z in ports:                                       # cylinder barrels standing out of the block, core plugs between
            e.lathe((s * .165, -.12, z), (0, 1, 0), [(-.13, .066), (.15, .066)], "iron", 14)
        for z in (ports[:-1] + ports[1:]) / 2:
            e.lathe((s * .212, -.2, z), (s, 0, 0), [(0, .03), (.012, .03), (.012, .02), (.005, .018)], "steel", 10)
        e.leaning(2, -32 * s, (s * .17, .06, 0))
        x0, x1 = sorted((s * .07, s * .29))
        e.box((x0, .0, -half + .01), (x1, .19, half - .01), "alloy", .014, bolts=.11)
        c0, c1 = sorted((s * .085, s * .275))
        e.box((c0, .188, -half + .03), (c1, .206, half - .03), "steel", .004)
        e.box((c0 + .008, .2, -half + .04), (c1 - .008, .29, half - .04), "cover", .034)
        for x in (.135, .18, .225):
            e.box((s * x - .007, .28, -half + .09), (s * x + .007, .299, half - .09), "cover", .005)
        for z in np.linspace(-half + .1, half - .1, 4):
            for x in (.098, .262):
                e.lathe((s * x, .205, z), (0, 1, 0), [(0, .013), (.022, .012)], "steel", 6)
        e.lathe((s * .18, .285, half - .13 if s > 0 else -half + .14), (0, 1, 0), [(0, .034), (.03, .034), (.036, .026)], "black", 16)
        e.upright()
        for z in ports:
            e.box((s * .33 - .012, -.045, z - .045), (s * .33 + .012, .055, z + .045), "steel", .004, bolts=.06)
            e.tube([(s * .31, .01, z), (s * .37, .01, z), (s * .41, -.05, z)], .031, "rust", 7, 2)
            e.tube([(s * .05, .33, z), (s * .14, .33, z), (s * .2, .22, z)], .032, "alloy", 7, 2)
        e.tube([(s * .41, -.06, half - .06), (s * .41, -.06, -half + .02)], .044, "rust", 14)
    e.box((-.085, .23, -half + .08), (.085, .4, half - .14), "alloy", .035, bolts=.12)
    for z in np.linspace(-half + .15, half - .22, 5):
        e.box((-.075, .385, z - .008), (.075, .408, z + .008), "alloy", .005)
    f = half + .055
    e.box((-.2, -.3, half - .01), (.2, .12, half + .022), "alloy", .01, bolts=.085)
    crank, pump, idler, charger = (0, -.2, .115), (0, .1, .085), (-.25, .04, .055), (.31, .12, .058)
    for (x, y, r), look in ((crank, "iron"), (pump, "steel"), (idler, "steel"), (charger, "steel")):
        e.lathe((x, y, f), (0, 0, 1), [(-.024, r * .5), (-.022, r * 1.04), (-.016, r), (.016, r), (.022, r * 1.04), (.022, r * .78), (.008, r * .72),
                                       (.008, r * .34), (.03, r * .3)], look, 20 if r > .08 else 14, bolts=5 if r > .08 else 0)
        e.lathe((x, y, f + .028), (0, 0, 1), [(0, .018), (.014, .018)], "steel", 6)
    e.belt((crank, pump, idler, charger), f, .015)
    e.lathe((charger[0], charger[1], half - .1), (0, 0, 1), [(-.11, .06), (-.1, .085), (-.03, .094), (.06, .094), (.1, .08), (.125, .03)], "alloy", 22, bolts=8)
    e.box((.19, .02, half - .14), (.3, .06, half - .03), "iron", .008)
    e.box((-.25, .0, half - .03), (-.17, .075, half + .02), "iron", .008)
    e.lathe((-.3, -.12, half - .17), (0, 1, 0), [(-.21, .03), (-.205, .062), (-.19, .072), (-.01, .072), (.0, .05)], "ochre", 22)
    e.lathe((-.3, -.12, half - .17), (0, 1, 0), [(-.01, .056), (.03, .056), (.045, .03)], "iron", 18)
    e.box((-.31, -.11, half - .205), (-.2, -.07, half - .135), "iron", .01)
    e.lathe((.29, -.23, -half + .2), (0, 0, 1), [(-.19, .04), (-.18, .062), (.12, .062), (.15, .05), (.155, .02)], "steel", 20, bolts=4)
    e.lathe((.29, -.145, -half + .15), (0, 0, 1), [(-.09, .032), (.09, .032)], "black", 16)
    e.lathe((0, .33, half - .1), (0, 0, 1), [(-.06, .052), (.02, .052), (.05, .04)], "alloy", 18)
    e.tube([(0, .33, half - .06), (0, .33, half + .012), (0, .2, half + .012), (0, .14, half + .012)], .036, "rubber", 10)
    for at, axis in (((0, .19, half + .012), (0, 1, 0)), ((0, .33, half - .042), (0, 0, 1))):
        e.lathe(at, axis, [(-.007, .04), (.007, .04)], "steel", 16)
    e.tube([(.24, .115, half - .2), (.2, .3, half - .24), (.1, .31, half - .28), (.03, .39, half - .3)], .009, "rubber", 6)
    for s in (-1, 1):                                          # fuel rail and its pipes
        e.tube([(s * .115, .37, -half + .1), (s * .115, .37, half - .03)], .011, "steel", 6)
        for z in ports:
            e.tube([(s * .115, .37, z + .045), (s * .155, .36, z + .045), (s * .165, .17, z + .045)], .006, "steel", 5, 2)
    e.tube([(-.2, -.25, .05), (-.27, -.18, .07), (-.27, .12, .09), (-.24, .19, .09)], .008, "ochre", 6)


def truck():
    e, h = Engine(), .42
    motor(e, h, 4)
    t = -h - .03
    for s, look, hub in ((-1, "alloy", "steel"), (1, "rust", "iron")):
        ring = [(s * .085, .345 + .078 * np.sin(a), t + .078 * np.cos(a)) for a in np.linspace(-.5 * np.pi, 1.4 * np.pi, 11)]
        e.tube(ring, list(np.linspace(.05, .028, 11)), look, 9, 1)
        e.lathe((s * .085, .345, t), (s, 0, 0), [(-.045, .055), (-.03, .085), (.01, .08), (.04, .045), (.075, .042), (.08, .046), (.092, .046), (.092, .034), (.05, .03)], look, 22)
        e.lathe((s * .085, .345, t), (s, 0, 0), [(.045, .03), (.075, .008)], "steel", 10)
    e.lathe((0, .345, t), (1, 0, 0), [(-.05, .05), (-.03, .034), (.03, .034), (.05, .05)], "iron", 18)
    e.box((-.03, .2, t - .03), (.03, .32, t + .03), "iron", .008)
    e.tube([(.41, -.06, -h + .04), (.41, -.03, t - .06), (.32, .14, t - .07), (.13, .27, t - .03)], .036, "rust", 10)
    e.tube([(-.41, -.06, -h + .04), (-.41, -.03, t - .06), (-.3, .12, t - .07), (.02, .2, t - .07), (.1, .28, t - .03)], .034, "rust", 10)
    e.tube([(-.085, .28, t - .02), (-.13, .4, t + .07), (-.05, .41, -h + .1), (0, .37, -h + .12)], .032, "rubber", 10)
    e.lathe((0, -.1, -h), (0, 0, -1), [(-.01, .25), (.025, .25), (.025, .235), (.1, .215), (.16, .17)], "alloy", 24, bolts=12)
    e.box((-.15, -.26, -h - .4), (.15, .04, -h - .13), "alloy", .03, ribs=.055)
    e.box((-.17, -.28, -h - .29), (.17, .055, -h - .265), "alloy", .006, bolts=.09)
    e.box((-.12, -.3, -h - .38), (.12, -.255, -h - .16), "black", .012, bolts=.07)
    e.lathe((0, -.1, -h - .39), (0, 0, -1), [(0, .115), (.02, .115), (.05, .07), (.075, .06), (.075, .085), (.095, .085)], "steel", 22, bolts=6)
    e.lathe((.06, .04, -h - .22), (0, 1, 0), [(0, .035), (.03, .03), (.05, .018)], "black", 12)
    return e


def pack():
    e, h = Engine(), .55
    e.shift = np.array((0, 0, .35))
    motor(e, h, 6)
    e.shift = np.zeros(3)
    e.lathe((0, -.13, -.2), (0, 0, -1), [(-.01, .27), (.03, .27), (.03, .25), (.17, .3)], "alloy", 24, bolts=14)
    e.box((-.6, -.44, -.86), (.6, .08, -.36), "iron", .035, ribs=.1)
    e.box((-.625, -.2, -.875), (.625, -.17, -.345), "iron", .006, bolts=.1)
    e.box((-.52, .07, -.83), (.52, .1, -.39), "steel", .006, bolts=.1)
    for x in (-1, 1):
        e.lathe((x * .59, -.17, -.61), (x, 0, 0), [(0, .21), (.03, .21), (.03, .19), (.07, .17), (.07, .1), (.12, .095), (.12, .11), (.145, .11)], "steel", 24, bolts=10)
        c = x * .27
        e.box((c - .22, .1, -.835), (c + .22, .33, -.385), "olive", .018, bolts=.13)
        e.lathe((c, .33, -.61), (0, 1, 0), [(-.01, .205), (.04, .205), (.05, .2), (.05, .185), (-.0, .18)], "olive", 24)
        e.lathe((c, .33, -.61), (0, 1, 0), [(-.002, .181), (.004, .181)], "black", 24)
        e.lathe((c, .33, -.61), (0, 1, 0), [(.0, .05), (.036, .05), (.045, .03)], "steel", 18, bolts=4)
        for k in range(9):
            a = k * 2 * np.pi / 9
            r, w = np.array((np.cos(a), 0, np.sin(a))), np.array((-np.sin(a), 0, np.cos(a)))
            q = [np.array((c, .345, -.61)) + r * u + w * v + np.array((0, y, 0)) for u, v, y in ((.045, -.018, -.006), (.175, -.04, -.01), (.175, .035, .022), (.045, .018, .01))]
            n = np.cross(q[2] - q[0], q[1] - q[0])
            to = e.island("alloy", edge=True)
            e.face(to, q, [n if n[1] > 0 else -n] * 4, [(0, 0), (.13, -.02), (.13, .055), (0, .036)])
        look = "ochre" if x > 0 else "olive"
        e.lathe((x * .56, .1, .1), (0, 0, 1), [(-.25, .05), (-.24, .09), (-.225, .102), (.2, .102), (.205, .107), (.215, .107), (.22, .1), (.24, .06)], look, 20)
        e.lathe((x * .56, .1, .1), (0, 0, 1), [(-.1, .106), (-.08, .106)], "steel", 20)
        a, b = sorted((x * .46, x * .62))
        e.box((a, -.32, -.22), (b, -.05, .7), "iron", .02, ribs=.12)
        a, b = sorted((x * .2, x * .5))
        for z in (0, .5):
            e.box((a, -.3, z), (b, -.25, z + .06), "steel", .006)
        e.box((x * .54 - .06, -.055, -.02), (x * .54 + .06, .012, .2), "steel", .008)
        e.tube([(x * .56, .1, -.14), (x * .56, .14, -.25), (x * .36, .3, -.27), (x * .14, .34, -.17), (x * .05, .33, -.08)], .038, "rubber", 10)
        e.lathe((x * .56, .105, -.155), (0, 0, 1), [(-.007, .043), (.007, .043)], "steel", 16)
        e.tube([(x * .41, -.06, -.17), (x * .41, -.06, -.27), (x * .34, -.03, -.33), (x * .34, -.03, -.38)], .04, "rust", 10)
        e.tube([(x * .5, .02, -.5), (x * .54, .16, -.52), (x * .5, .2, -.56)], .016, "rubber", 8)
    return e


# Sheet

def noise(p, cell, seed):
    """Smooth value noise 0..1 on points."""
    q = p / cell + seed * 17.3
    i = np.floor(q).astype(np.int64)
    f = q - i
    f = f * f * (3 - 2 * f)
    out = 0
    for k in range(8):
        d = np.array([k & 1, k >> 1 & 1, k >> 2])
        h = (i + d) @ np.array([374761393, 668265263, 2147483647]) + seed * 974711
        h = (h ^ h >> 13) * 1274126177 & 0x7FFFFFFF
        out = out + (h ^ h >> 16) % 65536 / 65535 * np.prod(np.where(d, f, 1 - f), 1)
    return out


def solid(tris, lo):
    """Voxels the skin passes through."""
    shape = np.ceil((np.vstack([p for p in tris]).max(0) - lo) / VOXEL).astype(int) + 3
    grid = np.zeros(shape, bool)
    for p in tris:
        p = np.array(p)
        n = int(max(np.linalg.norm(p[1] - p[0]), np.linalg.norm(p[2] - p[0]), np.linalg.norm(p[2] - p[1])) / VOXEL * 1.5) + 1
        a, b = np.meshgrid(np.arange(n + 1) / n, np.arange(n + 1) / n)
        k = a + b <= 1
        q = p[0] + a[k][:, None] * (p[1] - p[0]) + b[k][:, None] * (p[2] - p[0])
        grid[tuple(((q - lo) / VOXEL).astype(int).T + 1)] = True
    return grid


def open_sky(pos, nor, grid, lo, rays=40, reach=.32):
    """Share of the half space over each texel that is clear, near things counting most."""
    rng = np.random.default_rng(4)
    g = (np.arange(rays) + .5) / rays
    t, z = np.arange(rays) * 2.39996, np.sqrt(1 - g)
    local = np.stack([np.sqrt(g) * np.cos(t), np.sqrt(g) * np.sin(t), z], 1)
    e = np.where(np.abs(nor[:, 1:2]) < .9, [[0, 1., 0]], [[1., 0, 0]])
    e1 = np.cross(nor, e)
    e1 /= np.linalg.norm(e1, axis=1, keepdims=True)
    e2 = np.cross(nor, e1)
    total = np.zeros(len(pos))
    steps = np.geomspace(VOXEL * 2.2, reach, 14)
    for a, b, c in local:
        d = e1 * a + e2 * b + nor * c
        hit = np.full(len(pos), 1.0)
        jitter = rng.random(len(pos)) * .25 + .9
        free = np.ones(len(pos), bool)
        for s in steps:
            q = ((pos + nor * VOXEL * 1.2 + d * (s * jitter)[:, None] - lo) / VOXEL).astype(int) + 1
            inside = ((q >= 0) & (q < grid.shape)).all(1) & free
            now = np.zeros(len(pos), bool)
            now[inside] = grid[tuple(q[inside].T)]
            hit[now] = (s / reach) ** .7 * .75
            free &= ~now
        total += hit
    return total / rays


def paint(i, uv, pos, nor, sky):
    colour, speckle, brushed, wear, grime = LOOK[i["look"]]
    c = np.tile(np.array(colour, float), (len(uv), 1))
    broad, mid, fine = noise(pos, .16, 1), noise(pos, .045, 2), noise(pos, .011, 3)
    c *= (1 + .16 * (broad - .5) + .14 * (mid - .5) + 2 * speckle * (fine - .5))[:, None]
    if brushed:
        c *= (1 + brushed * (noise(np.stack([uv[:, 0] / 12, uv[:, 1], uv[:, 0] * 0], 1), .005, 5) - .5) * 2)[:, None]
    if i["look"] == "rust":
        c = c * (1 - .35 * mid[:, None]) + np.array((92, 84, 80)) * .35 * mid[:, None]
    bare = np.array((150, 146, 138)) if i["look"] not in ("rubber", "black", "rust") else np.array(colour) * 1.7
    worn = np.clip((mid * .6 + fine * .6 - .52) * 5, 0, 1) if i["edge"] else np.clip((fine * .5 + mid * .5 - .8) * 6, 0, 1) * .5
    worn = np.minimum(1, worn * .8 + (.2 if i["edge"] else 0)) * wear
    c = c * (1 - worn[:, None]) + bare * worn[:, None]
    lo, hi = uv.min(0), uv.max(0)
    if i["frame"] or not i["edge"]:
        rim = np.minimum(uv - lo, hi - uv).min(1)
        c *= (1 - .3 * np.clip(1 - rim * PX / 1.6, 0, 1))[:, None]
    for u0, v0, u1, v1 in i["lines"]:
        a, d = np.array((u0, v0)), np.array((u1 - u0, v1 - v0))
        t = np.clip(((uv - a) @ d) / (d @ d), 0, 1)
        side = uv - a - t[:, None] * d
        r = np.linalg.norm(side, axis=1) * PX
        c *= (1 + .3 * np.clip(1.7 - r, 0, 1) * np.where(side.sum(1) < 0, 1, -1.5))[:, None]
    for u, v, r in i["bolts"]:
        d = uv - (u, v)
        q = np.linalg.norm(d, axis=1)
        c *= (1 - .5 * np.clip(1 - np.abs(q - r * 1.35) * PX / 1.1, 0, 1))[:, None]
        head = np.clip((r - q) * PX + .5, 0, 1)
        lit = np.array((126, 123, 116)) * (1 + .35 * np.clip((d[:, 1] - d[:, 0]) / r, -1, 1))[:, None]
        c = c * (1 - head[:, None] * .85) + lit * head[:, None] * .85
    dirt = np.clip((.82 - sky) * 1.7 + (broad - .5) * .5, 0, 1) * grime * (.55 + .45 * mid)
    c = c * (1 - dirt[:, None]) + np.array((44, 37, 29)) * dirt[:, None]
    dust = np.clip(nor[:, 1], 0, 1) ** 2 * np.clip(broad * 1.6 - .55, 0, 1) * .22 * sky
    c = c * (1 - dust[:, None]) + np.array((146, 130, 104)) * dust[:, None]
    return c * (.4 + .72 * np.clip(sky, 0, 1) ** .9)[:, None]


def write(name, e):
    islands = [i for i in e.islands if i["tris"]]
    every = np.array([p for i in islands for t in i["tris"] for p in t[0]])
    lo, hi = every.min(0), every.max(0)
    middle = (lo + hi) / 2
    for i in islands:
        uv = np.array([t[2] for t in i["tris"]])
        i["lo"] = uv.reshape(-1, 2).min(0)
        i["size"] = np.maximum(np.ceil((uv.reshape(-1, 2).max(0) - i["lo"]) * PX).astype(int), 2)
        i["turned"] = i["size"][1] > i["size"][0]
    pad = 2
    dims = [tuple(i["size"][::-1] if i["turned"] else i["size"]) for i in islands]
    order = sorted(range(len(islands)), key=lambda k: (-dims[k][1], -dims[k][0]))
    for width, height in ((512, 512), (1024, 512), (1024, 1024), (2048, 1024), (2048, 2048)):
        x = y = row = 0
        at = {}
        shelves = []
        for k in order:
            w, h = dims[k][0] + 2 * pad, dims[k][1] + 2 * pad
            for s in shelves:
                if s[2] >= h and s[0] + w <= width:
                    at[k] = (s[0] + pad, s[1] + pad)
                    s[0] += w
                    break
            else:
                if y + h > height or w > width:
                    break
                shelves.append([w, y, h])
                at[k] = (pad, y + pad)
                y += h
        if len(at) == len(islands):
            break
    else:
        raise SystemExit("sheet full")
    grid = solid([t[0] for i in islands for t in i["tris"]], lo)
    pos_of = np.zeros((height, width, 3))
    nor_of = np.zeros((height, width, 3))
    uv_of = np.zeros((height, width, 2))
    owner = np.full((height, width), -1)
    vertices = []
    for k, i in enumerate(islands):
        ox, oy = at[k]
        for p, n, t in i["tris"]:
            q = (np.array(t) - i["lo"]) * PX
            q = q[:, ::-1] if i["turned"] else q
            s = q + (ox, oy)
            vertices.append((p, n, s / (width, height)))
            x0, y0 = np.floor(s.min(0) - 1).astype(int).clip(0)
            x1, y1 = np.ceil(s.max(0) + 1).astype(int)
            gx, gy = np.meshgrid(np.arange(x0, min(x1, width - 1) + 1) + .5, np.arange(y0, min(y1, height - 1) + 1) + .5)
            m = np.array([[s[0][0], s[1][0], s[2][0]], [s[0][1], s[1][1], s[2][1]], [1, 1, 1]])
            if abs(np.linalg.det(m)) < 1e-9:
                continue
            b = np.einsum("ij,jkl->ikl", np.linalg.inv(m), np.stack([gx, gy, np.ones_like(gx)]))
            inside = b.min(0)
            here = np.s_[y0:y0 + gx.shape[0], x0:x0 + gx.shape[1]]
            ok = (inside >= -1e-6) | ((inside > -.9) & (owner[here] < 0) & (gx > ox - pad) & (gx < ox + dims[k][0] + pad) & (gy > oy - pad) & (gy < oy + dims[k][1] + pad))
            b = np.clip(b, 0, 1)
            b = b / b.sum(0)
            pos_of[here][ok] = np.einsum("ikl,ij->klj", b, np.array(p))[ok]
            nor_of[here][ok] = np.einsum("ikl,ij->klj", b, np.array(n))[ok]
            uv_of[here][ok] = np.einsum("ikl,ij->klj", b, np.array(t))[ok]
            owner[here] = np.where(ok, k, owner[here])
    used = owner >= 0
    normal = nor_of[used] / np.maximum(np.linalg.norm(nor_of[used], axis=1, keepdims=True), 1e-9)
    sky = np.zeros((height, width))
    sky[used] = open_sky(pos_of[used], normal, grid, lo)
    nor_of[used] = normal
    sheet = np.full((height, width, 3), 46.0)
    for k, i in enumerate(islands):
        x, y = at[k]
        here = np.s_[y - pad:y + dims[k][1] + pad, x - pad:x + dims[k][0] + pad]
        m = owner[here] == k
        sheet[here][m] = paint(i, uv_of[here][m], pos_of[here][m], nor_of[here][m], sky[here][m])
    Image.fromarray(sheet.clip(0, 255).astype(np.uint8)).save(os.path.join(ASSETS, f"textures/model/{name}.png"), optimize=True)

    table, index = {}, []
    for p, n, s in vertices:
        for v in range(3):
            key = tuple(np.round(np.concatenate([p[v] - middle, unit(n[v]), s[v]]), 5))
            index.append(table.setdefault(key, len(table)))
    data = np.array(list(table), np.float32)
    parts = [data[:, :3], data[:, 3:6], data[:, 6:], np.array(index, np.uint32)]
    blob, views, accessors = b"", [], []
    for a, kind in zip(parts, ("VEC3", "VEC3", "VEC2", "SCALAR")):
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": a.nbytes, "target": 34963 if kind == "SCALAR" else 34962})
        accessors.append({"bufferView": len(views) - 1, "componentType": 5125 if kind == "SCALAR" else 5126, "count": len(a), "type": kind,
                          **({"min": a.min(0).tolist(), "max": a.max(0).tolist()} if kind == "VEC3" else {})})
        blob += a.tobytes()
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"name": "engine", "mesh": 0}],
           "meshes": [{"name": "engine", "primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2}, "indices": 3, "material": 0}]}],
           "materials": [{"name": name, "pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "metallicFactor": 0, "roughnessFactor": 1}}],
           "textures": [{"source": 0}], "images": [{"mimeType": "image/png", "extras": {"resourceLocation": f"wfcore:textures/model/{name}.png"}}],
           "accessors": accessors, "bufferViews": views, "buffers": [{"byteLength": len(blob)}]}
    text = json.dumps(doc, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    with open(os.path.join(ASSETS, f"model/{name}.glb"), "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(blob)))
        f.write(struct.pack("<I4s", len(text), b"JSON") + text + struct.pack("<I4s", len(blob), b"BIN\0") + blob)
    print(name, "sheet", f"{width}x{height}", f"{used.mean():.0%} full,", len(index) // 3, "tris, size", (hi - lo).round(3))


def icon(name, item):
    import sys
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../CombinedAssault/tools"))
    import model_icon as m
    m.SIZE, m.OUTLINE_RADIUS, m.PACK = 128, 1, tempfile.mkdtemp()
    m.resource = lambda location: os.path.join(ASSETS, location.split(":")[1])
    m.vehicle_def = lambda rig: {"model": f"wfcore:model/{name}.glb"}
    out = os.path.join(m.PACK, "assets", m.NS, "textures/slot")
    os.makedirs(out)
    m.render(item)
    shutil.move(os.path.join(out, item + ".png"), os.path.join(ASSETS, "textures/item", item + ".png"))
    shutil.rmtree(m.PACK)


def make(name, engine, item):
    write(name, engine())
    icon(name, item)


if __name__ == "__main__":
    for job in (("assembly_engine", truck, "vehicle_engine_truck"), ("assembly_engine_tank", pack, "vehicle_engine_tank")):
        Process(target=make, args=job).start()

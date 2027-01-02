"""Machine models: overlapping coplanar faces (flicker), back faces in sight (hole), uncapped shells (open), parts nothing holds (floating),
parts run right through another, both ends out (through).

Usage: model_check.py [name[=MachineClass] ...]   none = every model of MACHINES; MachineClass: its SLICES / COLUMN instead of the blueprint."""
import json
import os
import re
import struct
import sys
from collections import Counter, defaultdict
from multiprocessing import Pool

import numpy as np

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main")
BLUEPRINTS = os.path.join(ROOT, "../../../mc-harness/showcase/blueprints.json")
NEAR, AREA, SPARE = .0015, 4e-4, "TF "
TOUCH = .01
KIND = {5120: "i1", 5121: "u1", 5122: "<i2", 5123: "<u2", 5125: "<u4", 5126: "<f4"}
WIDTH = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}
CLEAR = re.compile(r"_frame\b|glass|monitor\b|minecraft:air")
QUARTER = np.pi / 2


# ---------------------------------------------------------------- file


def trs(at=(0, 0, 0), q=(0, 0, 0, 1), size=(1, 1, 1)):
    x, y, z, w = np.array(q, float) / np.linalg.norm(q)
    m = np.eye(4)
    m[:3, :3] = np.array(((1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)),
                          (2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)),
                          (2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)))) * np.array(size)
    m[:3, 3] = at
    return m


class Model:
    def __init__(self, name):
        raw = open(f"{ROOT}/resources/assets/wfcore/model/{name}.glb", "rb").read()
        size, = struct.unpack("<I", raw[12:16])
        self.g, self.blob = json.loads(raw[20:20 + size]), raw[28 + size:]
        self.nodes = self.g["nodes"]
        self.names = [n.get("name", "?") for n in self.nodes]
        self.parts = [[(self.read(p["attributes"]["POSITION"])[self.read(p["indices"]).astype(int).reshape(-1, 3)],
                        self.g["materials"][p["material"]].get("doubleSided", False)) for p in self.g["meshes"][n["mesh"]]["primitives"]]
                      if "mesh" in n else [] for n in self.nodes]

    def read(self, i):
        a = self.g["accessors"][i]
        v = self.g["bufferViews"][a["bufferView"]]
        t, w = np.dtype(KIND[a["componentType"]]), WIDTH[a["type"]]
        at, step = v.get("byteOffset", 0) + a.get("byteOffset", 0), v.get("byteStride", t.itemsize * w)
        rows = np.lib.stride_tricks.as_strided(np.frombuffer(self.blob, "u1")[at:], (a["count"], t.itemsize * w), (step, 1))
        return np.ascontiguousarray(rows).view(t).reshape(a["count"], w).astype("f4")

    def rest(self, clip=None, share=0):
        """Node -> matrix."""
        local = [dict(at=n.get("translation", (0, 0, 0)), q=n.get("rotation", (0, 0, 0, 1)), size=n.get("scale", (1, 1, 1))) for n in self.nodes]
        for a in self.g.get("animations", ()):
            if a["name"] == clip:
                end = max(self.read(s["input"]).max() for s in a["samplers"])
                for c in a["channels"]:
                    s = a["samplers"][c["sampler"]]
                    t, v = self.read(s["input"])[:, 0], self.read(s["output"])
                    local[c["target"]["node"]][{"translation": "at", "rotation": "q", "scale": "size"}[c["target"]["path"]]] = \
                        [np.interp(share * end, t, v[:, k]) for k in range(v.shape[1])]
        out = {}

        def walk(i, up):
            n = self.nodes[i]
            out[self.names[i]] = m = up @ (np.array(n["matrix"], float).reshape(4, 4).T if "matrix" in n else trs(**local[i]))
            for c in n.get("children", ()):
                walk(c, m)
        for r in self.g["scenes"][self.g.get("scene", 0)]["nodes"]:
            walk(r, np.eye(4))
        return out

    def posed(self, places):
        """Triangles (n, 3, 3), node name and double-sidedness of each."""
        tris, names, both = [np.zeros((0, 3, 3))], [], []
        for name, parts in zip(self.names, self.parts):
            m = places.get(name)
            if m is None or abs(np.linalg.det(m[:3, :3])) < 1e-7:
                continue
            for t, double in parts:
                tris.append(t @ m[:3, :3].T + m[:3, 3])
                names += [name] * len(t)
                both += [double] * len(t)
        return np.concatenate(tris), np.array(names), np.array(both, bool)


def load(name):
    m = Model(name)
    return m.posed(m.rest())


# ---------------------------------------------------------------- poses, as the renderers


def move(x=0, y=0, z=0):
    return trs((x, y, z))


def spin(axis, a):
    return trs(q=(*(np.eye(3)[axis] * np.sin(a / 2)), np.cos(a / 2)))


def grow(x, y, z):
    return trs(size=(x, y, z))


def deep_scanner(rest):
    for name, up in (("down", 0), ("up", 5.2)):
        drum = move(0, 11.05, 3.7) @ spin(2, -QUARTER) @ spin(1, -up / .7)
        yield name, {"weight": move(0, .36 + up, 3), "rope": move(0, 3.11 + up, 3) @ grow(1, 7.94 - up, 1), "drum": drum, "flange_left": drum, "flange_right": drum, "lit": None}


def large_radar(rest):
    for name, turn, relay in (("ahead", 0, 0), ("turned", np.pi / 4, np.pi / 3), ("aside", QUARTER, np.pi)):
        p = {n: move(0, 37, 5) @ spin(1, turn) for n in ("rotor", "dark")} | {"lit": None}
        for k, (x, z) in enumerate(((-7, -2), (7, -2), (7, 12))):
            p |= {f"relay{k}": move(x, 20.9, z) @ spin(1, relay) @ spin(0, -QUARTER), f"alone{k}": move(x, 20.9, z), f"linked{k}": None}
        yield name, p


def radar_station(rest):
    for name, turn in (("ahead", 0), ("turned", np.pi / 4)):
        yield name, {n: move(0, 10.5, 3) @ spin(1, turn) for n in ("rotor", "dark")} | {"lit": None}


def thermal_station(rest):
    for name, yaw, tilt in (("ahead", 0, 0), ("low", .8, -.61), ("high", .8, .61)):
        head = move(0, 11.7, 2) @ spin(1, yaw)
        yield name, {"turret": head, "dark": head, "lit": None, "eyes": head @ spin(0, tilt)} | {
            n: head @ spin(0, tilt) @ move(x, 0, -.8) @ spin(0, QUARTER) for n, x in (("lens0", -2.45), ("lens1", 2.45))}


def seismic_station(rest):
    for name, out, grip in (("up", 0, 0), ("down", 5.6, 1)):
        hang, drum = 3.95 - out, move(-1.6, 1.15, .5) @ spin(0, QUARTER) @ spin(1, out / .62)
        z = .92 - abs((.42 + out / .62 / 8 / (2 * np.pi)) % 1.68 - .84)
        a, b = np.array((-1.15, 1.58, z)), np.array((1.28, 4.89, 1))
        d = b - a
        flat = np.hypot(d[0], d[1])
        p = {n: drum for n in ("drum", "flange_front", "flange_back", "axle")}
        p |= {"pulley": move(-1.6, 1.15, -.455) @ spin(0, QUARTER), "pinion": move(-3.05, .57, -.455) @ spin(0, QUARTER), "motor": move(-3.05, .57, .3) @ spin(0, QUARTER),
              "crown": move(1.58, 4.6, 1) @ spin(0, QUARTER), "rope": move(2, hang, 1) @ grow(1, 4.6 - hang, 1), "probe": move(2, hang, 1), "dark": move(2, hang, 1), "lit": None,
              "fleet": move(*a) @ spin(2, -np.arctan2(d[0], d[1])) @ spin(0, np.arctan2(d[2], flat)) @ grow(1, np.linalg.norm(d), 1)}
        p |= {f"arm{k}": move(2, hang, 1) @ spin(1, 2 * np.pi / 3 * k) @ grow(.5 + .5 * grip, 1, 1) for k in range(3)}
        yield name, p


def sonar_station(rest):
    yield "still", {"wave": None, "lit": None, "dim": None}


def network(rest):
    yield "still", {"lit": None}


def clips(*runs):
    def poses(rest):
        for clip, shares in runs:
            for s in shares:
                yield f"{clip} {s:.2f}", rest(clip, s)
    return poses


def basic_mill(rest):
    for name, slide, cross, quill, jaw in (("idle", 0, 0, .12, -.09), ("left", -.17, -.1125, -.03, 0), ("right", .17, .1125, -.03, 0)):
        table, r = move(slide, 0, cross), rest()
        yield name, {n: table @ r[n] for n in ("table", "feed_left", "feed_right")} | {"jaw": table @ move(0, 0, jaw), "screw": table @ move(0, 0, jaw) @ r["screw"],
                     "quill": move(0, quill), "cutter": move(0, quill) @ r["cutter"], "work": table if name != "idle" else None, "jet": None, "lit": None}


def magazine_packer(rest):
    for name, high in (("short", .1), ("tall", .35)):
        yield name, {"head": move(0, 1.12 + high)}


def precision_mill(rest):
    for name, door, tilt, wheel, x, y, z in (("open", -2.4, 0, 0, 0, 2.5, 1.5), ("left", 0, .45, .7, -.83, 2.11, 1.2), ("right", 0, -.45, .7, .83, 2.45, 1.8)):
        r, tip = rest(), move(x, y, z)
        yield name, {"door": move(door), "cradle": r["cradle"] @ spin(0, tilt), "wheel": r["wheel"] @ spin(2, wheel), "head": move(x, 3.15, z), "quill": tip, "cutter": tip,
                     "jet": None, "lit": None, "green": None, "amber": None, "red": None}


def gun_table(rest):
    stations, far = (2.2, .3, -1.6), 2
    for name, moved, reach in (("resting", 0, None), ("holding", 0, .3), ("moved", 1, None)):
        p = {"lit": None} | {f"pallet{k}": move(stations[k] - (0 if k == far else 1.9 * moved), -.5 * moved if k == far else 0) for k in range(3)}
        for k in range(6):
            x, side = stations[k // 2], 1 - k % 2 * 2
            base = np.array((x + side * .62, 1.04, .98))
            tip = np.array((base[0], 1.72, .62)) if reach is None else np.array((x + side * reach, 1.52, .15))
            dx, dz = tip[0] - base[0], tip[2] - base[2]
            out, rise = np.hypot(dx, dz), tip[1] - base[1]
            long = min(np.hypot(out, rise), .958)
            up = np.arctan2(rise, out)
            shoulder = up + np.arccos(np.clip((.25 + long ** 2 - .46 ** 2) / long, -1, 1))
            ey, ez, wy, wz = .2 + .5 * np.sin(shoulder), .5 * np.cos(shoulder), .2 + long * np.sin(up), long * np.cos(up)
            at = move(*base) @ spin(1, np.arctan2(dx, dz))
            p |= {f"arm{k}_base": at, f"arm{k}_upper": at @ move(0, .2) @ spin(0, QUARTER - shoulder),
                  f"arm{k}_fore": at @ move(0, ey, ez) @ spin(0, QUARTER - np.arctan2(wy - ey, wz - ez)), f"arm{k}_hand": at @ move(0, wy - .2, wz)}
        yield name, p


def server_rack(rest):
    px = 1 / 16

    def shelf(k, slide, tilt):
        hinge = 1 - (20 + 8 * k) * px
        return move(0, hinge, -.5) @ spin(0, -tilt) @ move(0, -hinge, .5 - slide * px)
    for name, slide, tilt in (("shut", 0, 0), ("out", 30, 0), ("tilted", 30, .7)):
        at = [shelf(k, slide if k == 0 else 0, tilt if k == 0 else 0) for k in range(4)]
        spot = lambda k, i: at[k] @ move(1.5 - (1 + 15 * i) * px, 1 - (18 + 8 * k) * px, -.5 + 29 * px)
        yield name, [("server_rack", {"cabinet": np.eye(4)}),
                     ("server_rack_shelves", {f"shelf{k}": at[k] for k in range(4)} | {f"stripe{k}_mv": at[k] for k in range(4)} | {f"rotor{i}_lv": move(1 - i, 1 + .6 * px) for i in range(3)}),
                     *(("server_rack_shelves", {"socket": spot(k, i)}) for k in range(4) for i in range(3) if (k, i) not in ((0, 0), (0, 1), (1, 0), (0, 2))),
                     *(("server_rack_cards", {n: spot(k, i)}) for k, i, n in ((0, 0, "cpu_mv"), (0, 1, "ram_mv"), (1, 0, "ai_ev"), (0, 2, "fan_mv"))),
                     ("server_rack_cards", {f"rotor{i}_mv": spot(0, 2) @ move(-7 * px, 3.6 * px, -(7 + 14 * i) * px) for i in range(2)})]


# model -> (blueprint, height of the controller's foot over the origin, poses)
MACHINES = {
    "deep_scanner": ("seismic_radar", 1, deep_scanner), "large_radar": ("radar", 1, large_radar), "radar_station": ("radar_station", 1, radar_station),
    "thermal_station": ("thermal_station", 1, thermal_station), "seismic_station": ("seismic_station", 1, seismic_station), "sonar_station": ("sonar_station", 1, sonar_station),
    "relay_mast": ("relay_mast", 1, network), "network_hub": ("network_hub", 1, network),
    "drill_rig": ("drill_rig", -.5, clips(("work_loop", (0, .17, .4)))), "drone_port": ("drone_port", 0, clips(("idle", (1,)), ("work", (.5, 1)))),
    "construction_depot": ("construction_depot", 0, clips(("idle_loop", (0,)), ("work_loop", (.15, .4, .5)))),
    "research_lab": ("research_unit", 0, clips(("idle_loop", (0,)), ("work_loop", (.05, .3, .6)))), "server_rack": ("server_rack", 0, server_rack),
    "basic_mill": ("basic_mill", 0, basic_mill), "magazine_packer": ("magazine_packer", 0, magazine_packer), "precision_mill": ("precision_mill", 0, precision_mill),
    "gun_table": ("gun_table", 0, gun_table)}


# getHiddenBlocks()
HIDDEN = {"drone_port": r"steel_gearbox|mv_machine_casing|steel_pipe_casing", "construction_depot": r"steel_gearbox|steel_pipe_casing",
          "research_lab": r"steel_pipe_casing|tempered_glass|_frame\b|coil_block|steel_gearbox", "basic_mill": r"solid_machine_casing|_frame\b",
          "precision_mill": r"solid_machine_casing|_frame\b", "magazine_packer": r"^\S+ [12] \S+ gtceu:solid_machine_casing", "server_rack": r"^\S+ \S+ 0 "}
# levitate
FREE = {"research_lab": {"ringa", "ringb", "ember", "core"}}


def scenes(name):
    """(pose, triangles, names, double-sided) from the rest pose on."""
    if name not in MACHINES:
        yield ("rest", *load(name))
        return
    models = {}

    def of(file):
        if file not in models:
            models[file] = Model(file)
        return models[file]
    for pose, places in MACHINES[name][2](of(name).rest):
        layers = places if isinstance(places, list) else [(name, of(name).rest() | places)]
        got = [of(file).posed(p) for file, p in layers]
        yield pose, *(np.concatenate(c) for c in zip(*got))


# ---------------------------------------------------------------- blocks


def cells(name, cls=None):
    """Low corners of the structure's blocks, see-through or not."""
    if cls:
        src = open(f"{ROOT}/java/com/norwood/wfcore/gunworks/{cls}.java").read()
        body = src[src.index("SLICES = {") + 10:]
        slices = [re.findall(r'"([^"]*)"', s) for s in re.findall(r"\{([^{}]*)\}", body[:body.index("};")])]
        column = int(re.search(r"COLUMN = (\d+)", src).group(1))
        found = [((x - column - .5, y, z - .5), c == "F") for z, rows in enumerate(slices) for y, row in enumerate(rows) for x, c in enumerate(row) if c not in "T "]
    elif name in MACHINES:
        machine, foot, _ = MACHINES[name]
        blocks = json.load(open(BLUEPRINTS))["machines"][machine]["north"]
        cx, cy, cz = next(b[:3] for b in blocks if re.match(rf"wfcore:{machine}\b", b[3]))
        hidden = re.compile(HIDDEN.get(name, r"$^"))
        head = next((b[:3] for b in blocks if "drill_head" in b[3]), None)
        found = [((x - cx - .5, y - cy + foot, z - cz - .5), bool(CLEAR.search(b))) for x, y, z, b in blocks
                 if not hidden.search(f"{x} {y} {z} {b}") and not (head and [x, z] == [head[0], head[2]] and y - head[1] in (0, 1))]
    else:
        found = []
    return np.array([c for c, _ in found]).reshape(-1, 3), np.array([s for _, s in found], bool)


def cube(lo, hi):
    p = np.array([[(lo, hi)[i >> a & 1][a] for a in range(3)] for i in range(8)])
    quads = ((0, 4, 6, 2), (1, 3, 7, 5), (0, 1, 5, 4), (2, 6, 7, 3), (0, 2, 3, 1), (4, 5, 7, 6))
    return np.array([p[list(t)] for a, b, c, d in quads for t in ((a, b, c), (a, c, d))])


def shells(corners):
    """Faces between two blocks left out."""
    have = {tuple(np.round(c * 2).astype(int)) for c in corners}
    out = [np.zeros((0, 3, 3))]
    for c in corners:
        t = cube(c, c + 1)
        n = np.round(np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0])).astype(int)
        out.append(t[[tuple(np.round(c * 2).astype(int) + 2 * m) not in have for m in n]])
    return np.concatenate(out)


# ---------------------------------------------------------------- geometry


LEAF, BRANCH = 8, 16


def dot(a, b):
    return (a * b).sum(-1)


def cast(tri, start, way):
    """Nearest hit: distance, triangle, seen from behind."""
    start, way = start.astype("f4"), way.astype("f4")
    far, hit = np.full(len(start), np.inf, "f4"), np.full(len(start), -1)
    if not len(tri):
        return far, hit, np.zeros(len(start), bool)
    mid = tri.mean(1)
    cell = ((mid - mid.min(0)) / max(np.ptp(mid, 0).max(), 1e-6) * 1023).astype(np.int64)
    key = sum(((cell[:, a] >> b) & 1) << (3 * b + a) for a in range(3) for b in range(10))
    order = np.argsort(key)
    order = np.concatenate((order, np.repeat(order[-1], -len(order) % (LEAF * BRANCH))))
    t = tri[order].astype("f4")
    a, e1, e2 = t[:, 0], t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]
    leaves = t.reshape(-1, LEAF * 3, 3)
    lo, hi = leaves.min(1) - 1e-4, leaves.max(1) + 1e-4
    low, high = lo.reshape(-1, BRANCH, 3).min(1), hi.reshape(-1, BRANCH, 3).max(1)
    safe = np.where(np.abs(way) < 1e-7, 1e-7, way)
    for k in range(0, len(start), 512):
        o, d = start[k:k + 512, None], 1 / safe[k:k + 512, None]
        p, q = (low - o) * d, (high - o) * d
        r, leaf = np.nonzero(np.maximum(np.minimum(p, q).max(-1), 0) <= np.maximum(p, q).min(-1))
        r, leaf = np.repeat(r, BRANCH), (leaf[:, None] * BRANCH + np.arange(BRANCH)).ravel()
        p, q = (lo[leaf] - o[r, 0]) * d[r, 0], (hi[leaf] - o[r, 0]) * d[r, 0]
        hits = np.maximum(np.minimum(p, q).max(-1), 0) <= np.maximum(p, q).min(-1)
        r, leaf = r[hits], leaf[hits]
        r, i = np.repeat(r, LEAF), (leaf[:, None] * LEAF + np.arange(LEAF)).ravel()
        o, d = start[k + r], way[k + r]
        h = np.cross(d, e2[i])
        det = dot(e1[i], h)
        with np.errstate(all="ignore"):
            g = o - a[i]
            u, c = dot(g, h) / det, np.cross(g, e1[i])
            v, s = dot(d, c) / det, dot(e2[i], c) / det
            ok = np.flatnonzero((np.abs(det) > 1e-12) & (u >= 0) & (v >= 0) & (u + v <= 1) & (s > 1e-5))
        ok = ok[np.lexsort((s[ok], r[ok]))]
        rays, first = np.unique(r[ok], return_index=True)
        far[k + rays], hit[k + rays] = s[ok[first]], order[i[ok[first]]]
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    return far, hit, (hit >= 0) & (dot(n[hit], way) > 0)


def clip(a, b):
    for i in range(3):
        p, q = b[i], b[(i + 1) % 3]
        side = lambda c: (q[0] - p[0]) * (c[1] - p[1]) - (q[1] - p[1]) * (c[0] - p[0])
        out = []
        for j, c in enumerate(a):
            d = a[j - 1]
            sc, sd = side(c), side(d)
            if (sc > 0) != (sd > 0):
                out.append(d + (c - d) * sd / (sd - sc))
            if sc > 0:
                out.append(c)
        a = out
        if len(a) < 3:
            return 0, None
    a = np.array(a)
    x, y = a.T
    return abs(x @ np.roll(y, 1) - y @ np.roll(x, 1)) / 2, a.mean(0)


class Union:
    def __init__(self, n):
        self.up = np.arange(n)

    def roots(self):
        while True:
            up = self.up[self.up]
            if (up == self.up).all():
                return up
            self.up = up

    def join(self, pairs):
        for a, b in pairs:
            a, b = self.find(a), self.find(b)
            self.up[max(a, b)] = min(a, b)

    def find(self, a):
        while self.up[a] != a:
            a = self.up[a]
        return a


def pieces(tri, node):
    """Welded shell of each triangle."""
    ids = np.unique(node, return_inverse=True)[1]
    corner = np.unique(np.column_stack((np.repeat(ids, 3), np.round(tri.reshape(-1, 3) * 5e3).astype(int))), axis=0, return_inverse=True)[1].reshape(-1, 3)
    u = Union(corner.max() + 1)
    u.join(np.unique(np.concatenate((corner[:, :2], corner[:, 1:])), axis=0))
    return np.unique(u.roots()[corner[:, 0]], return_inverse=True)[1], corner


def point_gap(p, t):
    """Points to triangles, squared; only over the face, edges come with edge_gap."""
    e1, e2, d = t[:, 1] - t[:, 0], t[:, 2] - t[:, 0], p - t[:, 0]
    n = np.cross(e1, e2)
    nn = np.maximum(dot(n, n), 1e-20)
    u, v = dot(np.cross(d, e2), n) / nn, dot(np.cross(e1, d), n) / nn
    return np.where((u >= 0) & (v >= 0) & (u + v <= 1), dot(d, n) ** 2 / nn, np.inf)


def edge_gap(p, q, r, s):
    """Segments p-q to r-s, squared."""
    a, b, c = q - p, s - r, p - r
    aa, bb, ab, ac, bc = np.maximum(dot(a, a), 1e-20), np.maximum(dot(b, b), 1e-20), dot(a, b), dot(a, c), dot(b, c)
    den = aa * bb - ab * ab
    x = np.clip(np.where(den > 1e-12 * aa * bb, (ab * bc - ac * bb) / np.maximum(den, 1e-20), 0), 0, 1)
    y = np.clip((ab * x + bc) / bb, 0, 1)
    x = np.clip((ab * y - ac) / aa, 0, 1)
    d = c + a * x[:, None] - b * y[:, None]
    return dot(d, d)


def pierced(p, q, t):
    e1, e2, d = t[:, 1] - t[:, 0], t[:, 2] - t[:, 0], q - p
    h = np.cross(d, e2)
    det = dot(e1, h)
    with np.errstate(all="ignore"):
        o = p - t[:, 0]
        u, k = dot(o, h) / det, np.cross(o, e1)
        v, s = dot(d, k) / det, dot(e2, k) / det
        return (np.abs(det) > 1e-14) & (u >= 0) & (v >= 0) & (u + v <= 1) & (s >= 0) & (s <= 1)


def touching(a, b):
    near = np.zeros(len(a), bool)
    for k in range(3):
        for s, t in ((a, b), (b, a)):
            near |= pierced(s[:, k], s[:, k - 1], t) | (point_gap(s[:, k], t) < TOUCH ** 2)
        for j in range(3):
            near |= edge_gap(a[:, k], a[:, k - 1], b[:, j], b[:, j - 1]) < TOUCH ** 2
    return near


def on_blocks(tri, corners):
    """Triangles within TOUCH of a block, separating axes."""
    out = np.zeros(len(tri), bool)
    lo, hi, half = tri.min(1), tri.max(1), .5 + TOUCH
    for k in range(0, len(corners), 64):
        c = corners[k:k + 64]
        i, j = np.nonzero((lo[:, None] < c + 1 + TOUCH).all(-1) & (hi[:, None] > c - TOUCH).all(-1))
        t = tri[i] - (c[j] + .5)[:, None]
        e = np.roll(t, -1, 1) - t
        hit = np.ones(len(i), bool)
        for axis in [np.cross(e[:, 0], e[:, 1])] + [np.cross(e[:, q], np.eye(3)[w]) for q in range(3) for w in range(3)]:
            s = np.einsum("nij,nj->ni", t, axis)
            r = half * np.abs(axis).sum(-1) + 1e-12
            hit &= (s.min(1) <= r) & (s.max(1) >= -r)
        out[i[hit]] = True
    return out


def close(tri, piece):
    """Pairs of triangles of two shells, boxes within TOUCH."""
    lo, hi = tri.min(1) - TOUCH / 2, tri.max(1) + TOUCH / 2
    pairs = []
    for k in range(0, len(tri), 256):
        i, j = np.nonzero((lo[k:k + 256, None] < hi).all(-1) & (hi[k:k + 256, None] > lo).all(-1))
        ok = piece[i + k] < piece[j]
        pairs.append(np.column_stack((i[ok] + k, j[ok])))
    return np.concatenate(pairs)


def through(tri, node, out=.06):
    """[(nodes, low, high)] of shells whose long edges enter and leave another shell."""
    piece, corner = pieces(tri, node)
    pairs = close(tri, piece)
    pairs = np.concatenate((pairs, pairs[:, ::-1]))
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    n /= np.linalg.norm(n, axis=1)[:, None]
    # resting on each other is not crossing
    mid = np.stack([(np.array([tri[piece == p][..., a].min() for p in range(piece.max() + 1)]) + [tri[piece == p][..., a].max() for p in range(piece.max() + 1)]) / 2 for a in range(3)], 1)
    less = tri - np.clip((tri - mid[piece][:, None]) * .2, -.005, .005)
    met = defaultdict(list)
    for k in range(3):
        a, b = less[pairs[:, 0], k - 1], less[pairs[:, 0], k]
        hit = pierced(a, b, tri[pairs[:, 1]])
        for i, j, p, q in zip(*pairs[hit].T, a[hit], b[hit]):
            s = (tri[j, 0] - p) @ n[j] / ((q - p) @ n[j])
            u, v = corner[i, k - 1], corner[i, k]
            met[min(u, v), max(u, v), piece[i], piece[j]].append((s if u < v else 1 - s, np.linalg.norm(q - p), p + (q - p) * s, i, j))
    found = {}
    for (*_, a, b), hits in met.items():
        shares = [h[0] for h in hits]
        long = hits[0][1]
        if min(shares) * long > out and (1 - max(shares)) * long > out and (max(shares) - min(shares)) * long > .02:
            at = np.array([h[2] for h in hits])
            found[a, b] = (f"{node[hits[0][3]]}>{node[hits[0][4]]}", at.min(0), at.max(0))
    return list(found.values())


def floating(tri, node, corners):
    """[(nodes, low, high)] of the groups that reach neither a block nor the ground."""
    piece, _ = pieces(tri, node)
    n = piece.max() + 1
    u = Union(n + 1)
    held = on_blocks(tri, corners) | (tri[:, :, 1].min(1) < (corners[:, 1].min() if len(corners) else tri[:, :, 1].min()) + TOUCH)
    u.join((n, p) for p in np.unique(piece[held]))
    pairs = np.random.default_rng(1).permutation(close(tri, piece))
    for k in range(0, len(pairs), 40000):
        q, root = pairs[k:k + 40000], u.roots()
        q = q[root[piece[q[:, 0]]] != root[piece[q[:, 1]]]]
        if len(q):
            q = q[touching(tri[q[:, 0]], tri[q[:, 1]])]
            u.join(np.unique(piece[q], axis=0))
    # inside another shell
    root = u.roots()
    loose = np.flatnonzero(root[:n] != root[n])
    if len(loose):
        ways = np.random.default_rng(2).normal(size=(5, 3))
        ways /= np.linalg.norm(ways, axis=1)[:, None]
        one = np.array([np.argmax(piece == p) for p in loose])
        out = np.cross(tri[one, 1] - tri[one, 0], tri[one, 2] - tri[one, 0])
        start = tri[one].mean(1) + out / np.linalg.norm(out, axis=1)[:, None] * .002
        far, hit, back = cast(tri, np.repeat(start, 5, 0), np.tile(ways, (len(loose), 1)))
        for p, around, inside in zip(loose, piece[hit].reshape(-1, 5), (np.isfinite(far) & back).reshape(-1, 5)):
            if inside.sum() >= 4:
                u.join([(p, np.bincount(around[inside]).argmax())])
    root = u.roots()
    out = []
    for r in set(root[:n]) - {root[n]}:
        mine = root[piece] == r
        out.append((",".join(sorted(set(node[mine]))), tri[mine].min((0, 1)), tri[mine].max((0, 1))))
    return sorted(out, key=lambda f: -np.linalg.norm(f[2] - f[1]))


def ends(tri, node, both, world, double):
    """Uncapped ends of shells that let a back face be seen: {(node, size): [place]}."""
    piece, corner = pieces(tri, node)
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    n /= np.linalg.norm(n, axis=1)[:, None]
    bent = np.array([len(np.unique(np.round(n[piece == p], 1), axis=0)) > 1 for p in range(piece.max() + 1)])
    place = np.zeros((corner.max() + 1, 3))
    place[corner.reshape(-1)] = tri.reshape(-1, 3)
    edges = Counter()
    for (a, b, c), p, twice in zip(corner, piece, both):
        if bent[p] and not twice:
            for e in ((a, b), (b, c), (c, a)):
                edges[tuple(sorted(e))] += 1
    single = np.array([e for e, k in edges.items() if k == 1])
    if not len(single):
        return []
    u = Union(corner.max() + 1)
    u.join(single)
    root, name = u.roots(), dict(zip(corner.reshape(-1), np.repeat(node, 3)))
    loops = defaultdict(list)
    for e in single:
        loops[root[e[0]]].append(e)
    ways = np.random.default_rng(1).normal(size=(20, 3))
    ways /= np.linalg.norm(ways, axis=1)[:, None]
    spots, owner = [], []
    for key, loop in loops.items():
        p = place[np.array(loop)]
        if np.linalg.svd(p.reshape(-1, 3) - p.mean((0, 1)), compute_uv=False)[1] < .01:
            continue
        mid = p.mean((0, 1))
        for s in (.3, .8):
            for q in p.mean(1)[::max(1, -(-len(loop) // 3))]:
                spots.append(mid + (q - mid) * s)
                owner.append(key)
    spots, owner = np.array(spots), np.array(owner)
    start, way = np.repeat(spots, len(ways), 0), np.tile(ways, (len(spots), 1))
    # a step back: a cap may lie on another part
    far, hit, back = cast(world, start - way * .02, way)
    free = ~np.isfinite(far) | (far > .4) & ~back
    i = np.flatnonzero(free)
    far, hit, back = cast(world, start[i], -way[i])
    bad = np.isfinite(far) & back & ~double[hit] & (hit < len(tri))
    seen = Counter(np.repeat(owner, len(ways))[i[bad]])
    out = []
    for key, k in seen.items():
        if k >= 2:
            p = place[np.unique(np.array(loops[key]))]
            out.append((name[loops[key][0][0]], p.min(0), p.max(0)))
    return sorted(out, key=lambda f: -np.linalg.norm(f[2] - f[1]))


# ---------------------------------------------------------------- check


def tidy(tri, node, both):
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    size = np.linalg.norm(n, axis=1)
    keep = size > 1e-9
    return tri[keep], node[keep], both[keep], n[keep] / size[keep, None], size[keep]


def listed(found, kind, most=24):
    groups = defaultdict(list)
    for node, lo, hi, *pose in found:
        groups[(re.sub(r"\d+", "#", node)[:60], *np.round(np.sort(hi - lo), 2), *pose)].append(((lo + hi) / 2, hi - lo))
    out = []
    for (node, *key), spots in sorted(groups.items(), key=lambda g: -np.linalg.norm(g[1][0][1]) * len(g[1]) ** .5)[:most]:
        pose = f"({key[3]})" if key[3:] else ""
        out.append(f"  {kind} x{len(spots):<3} {node} {pose} size {np.round(spots[0][1], 2)} at {' '.join(str(np.round(s[0], 2)) for s in spots[:3])}")
    return out


def check(name, cls=None):
    stills = [(pose, *tidy(*rest)) for pose, *rest in scenes(name)]
    corners, clear = cells(name, cls)
    loose, known = [], set()
    for pose, tri, node, *_ in stills:
        for found, lo, hi in floating(tri, node, corners):
            key = found, *np.round((hi - lo) * 5)
            if key not in known and not set(found.split(",")) <= FREE.get(name, set()):
                known.add(key)
                loose.append((found, lo, hi, pose))
    _, tri, node, both, n, size = stills[0]
    skewers = through(tri, node)
    rng = np.random.default_rng(1)
    ways = rng.normal(size=(24, 3))
    ways /= np.linalg.norm(ways, axis=1)[:, None]
    blocks = shells(corners[~clear])
    world = np.concatenate((tri, blocks)).astype("f4")
    double = np.concatenate((both, np.zeros(len(blocks), bool)))

    def seen(p, m):
        w = ways * np.sign(ways @ m)[:, None]
        return (cast(world, np.repeat([p + m * .004], len(w), 0), w)[0] > .5).sum() >= 2

    ground = corners[:, 1].min() if len(corners) else 0
    planes = defaultdict(list)
    for i, (m, d) in enumerate(zip(n, (n * tri[:, 0]).sum(1))):
        planes[tuple(np.round(m, 2) + 0.)].append((d, i))
    fights = defaultdict(lambda: [0, None])
    for m, faces in planes.items():
        faces.sort()
        axis = np.argmax(np.abs(m))
        flat = [k for k in range(3) if k != axis]
        for a, (d, i) in enumerate(faces):
            for e, j in faces[a + 1:]:
                if e - d > NEAR:
                    break
                p, q = tri[i][:, flat], tri[j][:, flat]
                if (p.max(0) <= q.min(0) + 1e-4).any() or (q.max(0) <= p.min(0) + 1e-4).any():
                    continue
                if np.linalg.det((q[1] - q[0], q[2] - q[0])) < 0:
                    q = q[::-1]
                area, mid = clip(list(p), q)
                area /= abs(n[i][axis])
                if area > AREA and not (n[i][1] < -.9 and tri[i][:, 1].min() < ground + .003):
                    at = np.zeros(3)
                    at[flat] = mid
                    at[axis] = (d - at @ n[i]) / n[i][axis]
                    key = (node[i], node[j], *np.round(at * 2) / 2)
                    if seen(at, n[i]):
                        fights[key][0] += area
                        fights[key][1] = at
    # view points: up to 2 m off random spots, not buried
    weight = size ** .5
    pick = rng.choice(len(tri), 3500, p=weight / weight.sum())
    r = np.sort(rng.random((len(pick), 2)), axis=1)
    spot = (tri[pick] * np.stack((r[:, 0], r[:, 1] - r[:, 0], 1 - r[:, 1]), 1)[:, :, None]).sum(1)
    way = rng.normal(size=spot.shape)
    way /= np.linalg.norm(way, axis=1)[:, None]
    eye = spot + way * rng.uniform(.15, 2, (len(way), 1))
    eye = eye[eye[:, 1] > (corners[:, 1].min() if name in MACHINES else 0) + .2]
    behind = np.zeros(len(eye))
    for w in ways[:10]:
        far, hit, back = cast(world, eye, np.repeat([w], len(eye), 0))
        behind += np.isfinite(far) & back & ~double[hit]
    eye = eye[behind <= 2]
    holes = defaultdict(list)
    for turn in range(3):
        aim = spot[rng.integers(len(spot), size=len(eye))]
        way = aim - eye
        way /= np.linalg.norm(way, axis=1)[:, None]
        far, hit, back = cast(world, eye, way)
        for i in np.flatnonzero(np.isfinite(far) & back & (hit < len(tri))):
            if not double[hit[i]]:
                p = eye[i] + way[i] * far[i]
                holes[(node[hit[i]], *np.round(p * 2) / 2)].append((eye[i], p))
    uncapped = ends(tri, node, both, world, double)
    out = [f"== {name}: {len(tri)} triangles, {len(fights)} flicker spots, {len(holes)} hole spots of {len(eye) * 3} views, "
           f"{len(uncapped)} open ends, {len(loose)} floating parts in {len(stills)} poses, {len(skewers)} run through"]
    out += listed(loose, "floating") + listed(uncapped, "open") + listed(skewers, "through", 12)
    for (a, b, *_), (area, at) in sorted(fights.items(), key=lambda f: -f[1][0])[:16]:
        out.append(f"  flicker {area * 1e4:7.0f} cm2 {a}/{b} at {np.round(at, 3)}")
    for (a, *_), views in sorted(holes.items(), key=lambda h: -len(h[1]))[:16]:
        out.append(f"  hole x{len(views):<4} {a} at {np.round(views[0][1], 2)} from {np.round(views[0][0], 2)}")
    return "\n".join(out)


if __name__ == "__main__":
    with Pool(8) as pool:
        for text in pool.starmap(check, [arg.split("=") for arg in sys.argv[1:] or MACHINES], 1):
            print(text, flush=True)

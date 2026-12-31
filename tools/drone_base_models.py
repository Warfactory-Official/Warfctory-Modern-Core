"""drone_port.glb, construction_depot.glb. Boxes and faces as assembly_line_models.py; origin = foot of the controller, front -Z.

Usage: drone_base_models.py [preview.png]"""
import json
import os
import struct
import sys

import numpy as np
from PIL import Image

import assembly_line_models as lib
from assembly_line_models import (BRONZE, DARK, HAZARD, MV, SLATE, STEEL, boom, build, drum, fins, flat, plate, stripes, vent)

YELLOW, WHITE, BLUE, INK = HAZARD[1], np.array((206, 208, 204.)), np.array((38, 74, 132.)), np.array((150, 184, 224.))
WOOD = np.array([(70, 50, 30), (84, 61, 37), (97, 71, 43), (110, 82, 50), (122, 92, 57), (134, 103, 65), (147, 114, 74), (160, 127, 85)], float)
GLYPHS = {"1": ("010", "110", "010", "010", "111"), "2": ("110", "001", "010", "100", "111"),
          "3": ("110", "001", "010", "001", "110"), "4": ("101", "101", "111", "001", "001")}


def shutter(f, n):
    if abs(n[2]) < 0.5 or f.h < 12:
        return plate(f, n)
    for y in range(f.h):
        f.t[y] += (1.8, 0.4, -0.4, -2.2)[y % 4]
    for x in (0, f.w - 2):
        f.bevel(x, 0, 2, f.h)
    f.hazard(2, f.h - 4, f.w - 4, 3)
    f.set(f.w // 2 - 3, f.h - 8, 6, 2, 0.4)
    f.set(f.w // 2 - 3, f.h - 6, 6, 1, 6.4)


def landing(f, n):
    if n[1] < 0.5:
        return stripes(f, n) if abs(n[1]) < 0.5 else plate(f, n)
    f.bevel()
    y, x = np.mgrid[0:f.h, 0:f.w]
    dx, dy = np.abs(x + 0.5 - f.w / 2), np.abs(y + 0.5 - f.h / 2)
    r = np.hypot(dx, dy)
    f.rgb[(r > f.w * 0.40) & (r < f.w * 0.45)] = YELLOW
    f.rgb[(dx > 5) & (dx < 8) & (dy < 10) | (dx <= 5) & (dy < 1.5)] = WHITE
    for a in (f.w // 3, 2 * f.w // 3):
        f.seam(a, 1, f.h - 2, down=True)
    for a in (3, f.w - 5):
        for b in (3, f.h - 5):
            f.rivet(a, b)
    worn = f.rng.random((f.h, f.w)) < 0.12
    f.rgb[worn] = np.nan
    f.wear(60)


def pad(number):
    def draw(f, n):
        if n[1] < 0.5:
            return flat(f, n)
        f.bevel()
        k = 7
        for y in (1, f.h - 3):
            f.hazard(1, y, k, 2)
            f.hazard(f.w - 1 - k, y, k, 2)
        for x in (1, f.w - 3):
            f.hazard(x, 1, 2, k)
            f.hazard(x, f.h - 1 - k, 2, k)
        for j, line in enumerate(GLYPHS[number]):
            for i, on in enumerate(line):
                if on == "1":
                    f.rgb[f.h // 2 - 7 + j * 3:f.h // 2 - 4 + j * 3, f.w // 2 - 4 + i * 3:f.w // 2 - 1 + i * 3] = WHITE
        f.rgb[f.rng.random((f.h, f.w)) < 0.1] = np.nan
        f.wear(30)
    return draw


def crate(f, n):
    f.bevel()
    if min(f.w, f.h) < 6:
        return
    for x in range(3, f.w - 2, 4):
        f.set(x, 1, 1, f.h - 2, 1)
    if abs(n[1]) < 0.5:
        f.bevel(0, 0, f.w, 2)
        f.bevel(0, f.h - 2, f.w, 2)
        f.rgb[f.h // 2 - 1:f.h // 2 + 1, f.w // 2 - 2:f.w // 2 + 2] = DARK[2]


def bars(f, n):
    """Bundle of billets."""
    if abs(n[2]) > 0.5:
        for y in range(0, f.h, 3):
            for x in range(0, f.w, 3):
                f.bevel(x, y, 3, 3)
    else:
        for y in range(0, f.h, 3):
            f.set(0, y, f.w, 1, 6)
            f.set(0, y + 2, f.w, 1, 0.8)


def drawing(f, n):
    if n[1] < 0.5:
        return plate(f, n)
    f.rgb[:] = BLUE
    f.rgb[1:-1:4, 1:-1] = BLUE * 1.18
    f.rgb[1:-1, 1:-1:4] = BLUE * 1.18
    for x, y, w, h in ((4, 3, 14, 9), (4, 7, 7, 5), (22, 2, 8, 11), (24, 4, 4, 3)):
        w, h = min(w, f.w - x - 1), min(h, f.h - y - 1)
        if w > 1 and h > 1:
            f.rgb[y, x:x + w] = f.rgb[y + h - 1, x:x + w] = INK
            f.rgb[y:y + h, x] = f.rgb[y:y + h, x + w - 1] = INK
    f.rgb[0], f.rgb[-1] = WHITE, WHITE


def screen(f, n):
    plate(f, n)
    if abs(n[2]) > 0.5 and min(f.w, f.h) > 6:
        f.rgb[2:-2, 2:-2] = (18, 34, 30)
        for y in range(3, f.h - 3, 2):
            f.rgb[y, 3:3 + int(f.rng.integers(3, max(4, f.w - 6)))] = (92, 190, 120)


def lamp(f, n):
    f.rgb[:] = (236, 196, 96)
    f.rgb[0] = (252, 232, 170)


def slotted(f, n):
    plate(f, n)
    if n[1] > 0.5:
        f.bevel(2, 2, f.w - 4, f.h - 4, sunk=True)
        f.t[3:-3, 3:-3] = 0
        for y in range(3, f.h - 3, 4):
            f.set(3, y, f.w - 6, 1, 3)


def turn(axis, degrees):
    a = np.radians(degrees) / 2
    q = np.zeros(4)
    q[axis], q[3] = np.sin(a), np.cos(a)
    return q


def rig(name, places, clips):
    """places: node -> (parent, translation, rotation); clips: name -> [(node, path, times, values)]."""
    path = os.path.join(lib.ASSETS, f"model/{name}.glb")
    raw = open(path, "rb").read()
    n = struct.unpack("<I", raw[12:16])[0]
    doc, blob = json.loads(raw[20:20 + n]), bytearray(raw[28 + n:])
    index = {node["name"]: i for i, node in enumerate(doc["nodes"])}
    roots = set(index.values())
    for node, (parent, at, rotation) in places.items():
        doc["nodes"][index[node]].update({"translation": [float(v) for v in at], "rotation": [float(v) for v in rotation]})
        if parent:
            doc["nodes"][index[parent]].setdefault("children", []).append(index[node])
            roots.discard(index[node])
    doc["scenes"][0]["nodes"] = sorted(roots)

    def accessor(values, kind):
        a = np.asarray(values, np.float32)
        doc["bufferViews"].append({"buffer": 0, "byteOffset": len(blob), "byteLength": a.nbytes})
        blob.extend(a.tobytes())
        extra = {"min": [float(a.min())], "max": [float(a.max())]} if kind == "SCALAR" else {}
        doc["accessors"].append({"bufferView": len(doc["bufferViews"]) - 1, "componentType": 5126, "count": len(a), "type": kind, **extra})
        return len(doc["accessors"]) - 1

    doc["animations"] = []
    for clip, tracks in clips.items():
        samplers, channels = [], []
        for node, what, times, values in tracks:
            channels.append({"sampler": len(samplers), "target": {"node": index[node], "path": what}})
            samplers.append({"input": accessor(times, "SCALAR"), "output": accessor(values, "VEC4" if what == "rotation" else "VEC3"),
                             "interpolation": "LINEAR"})
        doc["animations"].append({"name": clip, "samplers": samplers, "channels": channels})
    doc["buffers"][0]["byteLength"] = len(blob)
    text = json.dumps(doc, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    with open(path, "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(blob)))
        f.write(struct.pack("<I4s", len(text), b"JSON") + text + struct.pack("<I4s", len(blob), b"BIN\0") + blob)


def eased(a, b, seconds, start=0.0, steps=8):
    t = np.linspace(0, 1, steps + 1)
    s = t * t * (3 - 2 * t)
    return [start + seconds * v for v in t], [a + (b - a) * v for v in s]


def port():
    nodes, places, work, idle = {}, {}, [], []
    house = []
    for side in (-1, 1):
        x0, x1 = sorted((side * .5, side * 3.5))
        house += [(x0 + .08, .004, -.34, x1 - .08, 1.86, -.16, SLATE, shutter), (x0, 1.7, -.5, x1, 2, .1, STEEL, boom),
                  (x0, 0, -.5, x0 + .16, 1.7, -.1, STEEL, plate), (x1 - .16, 0, -.5, x1, 1.7, -.1, STEEL, plate)]
        m = side * 4
        house += [(m - .3, 6, 7.7, m + .3, 6.22, 8.3, STEEL, plate), (m - .12, 6.22, 7.88, m + .12, 6.8, 8.12, SLATE, plate),
                  (m - .45, 6.4, 7.66, m + .45, 6.78, 7.89, MV, vent), (m - .38, 6.46, 7.6, m + .38, 6.72, 7.66, DARK, lamp)]
    house += [(-.35, 0, 3.65, .35, 2.5, 4.35, STEEL, drum), (-1.5, 2.5, 2.5, 1.5, 3, 5.5, MV, landing)]
    for x in (-2.6, 2.6):
        for z in (1.4, 4, 6.6):
            house += [(x - .11, 3, z - .11, x + .11, 3.05, z + .11, DARK, flat), (x - .07, 3.05, z - .07, x + .07, 3.11, z + .07, DARK, lamp)]
    house += [(-4.5, 2, 2.5, -3.5, 2.72, 5.5, STEEL, slotted), (-4.5, 2.72, 2.5, -4.34, 3, 5.5, STEEL, stripes), (-3.66, 2.72, 2.5, -3.5, 3, 5.5, STEEL, stripes),
              (-4.34, 2.72, 2.5, -3.66, 3, 2.66, SLATE, plate), (-4.34, 2.72, 5.34, -3.66, 3, 5.5, SLATE, plate)]
    nodes["house"] = house
    nodes["crate"] = [(-.31, 0, -.42, .31, .6, .42, WOOD, crate), (-.33, .1, -.44, .33, .16, .44, STEEL, flat), (-.33, .44, -.44, .33, .5, .44, STEEL, flat)]
    low, high = (-4, 2.2, 3.3), (-4, 2.74, 3.3)
    far = (-4, 2.74, 4.7)
    places["crate"] = (None, low, (0, 0, 0, 1))
    work.append(("crate", "translation", [0, .7, 1.1, 2.2], [low, high, high, far]))
    idle.append(("crate", "translation", [0, .6, 1.2], [far, (-4, 2.2, 4.7), low]))
    for k, (x, z) in enumerate(((-3, 1), (3, 1), (3, 7), (-3, 7))):
        yaw = np.degrees(np.arctan2(-x, 4 - z))
        nodes[f"base{k}"] = [(-.4, -.55, -.4, .4, -.35, .4, SLATE, stripes), (-.3, -.35, -.3, .3, -.12, .3, STEEL, plate),
                             (-.28, -.12, -.16, -.16, .16, .16, MV, plate), (.16, -.12, -.16, .28, .16, .16, MV, plate),
                             (-.14, -.12, -.36, .14, .1, -.18, SLATE, fins)]
        nodes[f"upper{k}"] = [(-.16, -.14, -.14, .16, .14, .14, STEEL, drum), (-.11, .12, -.12, .11, 1.42, .12, MV, boom),
                              (-.05, .3, -.2, .05, 1.2, -.12, DARK, flat)]
        nodes[f"fore{k}"] = [(-.15, -.12, -.12, .15, .12, .12, STEEL, drum), (-.08, .1, -.09, .08, 1.02, .09, BRONZE, boom),
                             (-.12, 1.02, -.12, .12, 1.2, .12, STEEL, stripes), (-.07, 1.2, -.07, .07, 1.32, .07, BRONZE, plate),
                             (-.04, 1.32, -.04, -.01, 1.4, .02, DARK, flat), (.01, 1.32, -.04, .04, 1.4, .02, DARK, flat)]
        places[f"base{k}"] = (None, (x, 3.55, z), turn(1, yaw))
        places[f"upper{k}"] = (f"base{k}", (0, .02, 0), turn(0, -8))
        places[f"fore{k}"] = (f"upper{k}", (0, 1.5, 0), turn(0, 172))
        late = .12 * k
        for node, rest, out in ((f"upper{k}", -8, 60), (f"fore{k}", 172, 48)):
            for clip, a, b in ((work, rest, out), (idle, out, rest)):
                times, angles = eased(a, b, 1.3, late)
                clip.append((node, "rotation", times, [turn(0, v) for v in angles]))
    sheet = build("drone_port", nodes)
    rig("drone_port", places, {"idle": idle, "work": work})
    return sheet


def depot():
    nodes, places = {}, {}
    house = []
    for k, (x, z) in enumerate(((-2, 5), (-2, 9), (2, 5), (2, 9))):
        house += [(x - 1.35, 0, z - 1.35, x + 1.35, .05, z + 1.35, SLATE, pad(str(k + 1)))]
        house += [(x + i * 1.42 - .07, 0, z + j * 1.42 - .07, x + i * 1.42 + .07, .12, z + j * 1.42 + .07, DARK, lamp) for i in (-1, 1) for j in (-1, 1)]
    for side in (-1, 1):
        x0, x1 = sorted((side * 2.52, side * 4.48))
        for x in (x0, x1 - .12):
            for z in (.52, 2.36):
                house += [(x, 0, z, x + .12, 3, z + .12, STEEL, boom)]
        for y in (.12, 1.08, 2.04, 2.88):
            house += [(x0 + .02, y, .56, x1 - .02, y + .1, 2.44, SLATE, plate)]
        mid = (x0 + x1) / 2
        shelf = [(x0 + .2, .22, .7, x0 + .95, .9, 1.45, WOOD, crate), (x1 - .85, .22, .75, x1 - .2, .8, 1.4, WOOD, crate),
                 (x0 + .25, .22, 1.6, x1 - .25, .62, 2.3, STEEL, bars),
                 (x0 + .2, 1.18, .7, x0 + 1.0, 1.55, 2.25, BRONZE, bars), (x1 - .8, 1.18, .7, x1 - .2, 1.8, 1.3, MV, vent),
                 (x1 - .78, 1.18, 1.5, x1 - .24, 1.7, 2.2, WOOD, crate),
                 (mid - .7, 2.14, .75, mid - .1, 2.7, 1.35, WOOD, crate), (mid + .1, 2.14, .8, mid + .75, 2.6, 2.2, SLATE, bars),
                 (mid - .65, 2.14, 1.55, mid - .15, 2.74, 2.05, BRONZE, drum)]
        house += shelf
    house += [(-1.5, 0, .55, -1.3, .78, 1.45, STEEL, plate), (1.3, 0, .55, 1.5, .78, 1.45, STEEL, plate), (-1.3, .2, .6, 1.3, .62, .75, SLATE, vent),
              (-1.5, .78, .5, 1.5, .88, 1.5, STEEL, plate), (-1.2, .88, .62, .7, .9, 1.42, STEEL, drawing),
              (.85, .88, .6, 1.4, 1.36, .72, SLATE, screen), (1.05, .88, .8, 1.35, .94, 1.3, DARK, fins),
              (-1.41, .88, .61, -1.34, 1.49, .68, DARK, flat), (-1.42, 1.44, .6, -1.0, 1.5, .8, MV, plate), (-1.36, 1.41, .64, -1.06, 1.44, .78, DARK, lamp)]
    house += [(-2.5, 2.86, .86, 2.5, 3, 1.02, STEEL, boom), (-2.5, 2.86, 1.98, 2.5, 3, 2.14, STEEL, boom)]
    nodes["house"] = house
    nodes["trolley"] = [(-.42, -.3, -.72, .42, -.14, .72, MV, stripes), (-.25, -.52, -.3, .25, -.3, .3, SLATE, fins)]
    nodes["hook"] = [(-.02, .1, -.02, .02, .9, .02, DARK, flat), (-.3, 0, -.05, .3, .1, .05, STEEL, stripes),
                     (-.27, -.56, -.27, .27, -.04, .27, WOOD, crate), (-.29, -.58, -.045, .29, 0, .045, STEEL, flat)]
    up, down = (0, -.72, 0), (0, -.9, 0)
    places["trolley"] = (None, (-1.8, 3, 1.5), (0, 0, 0, 1))
    places["hook"] = ("trolley", up, (0, 0, 0, 1))
    left, right = (-1.8, 3, 1.5), (1.8, 3, 1.5)
    out, xs = eased(-1.8, 1.8, 2.4, .8)
    back, xb = eased(1.8, -1.8, 2.4, 4.8)
    run = [("trolley", "translation", [0, *out, *back, 7.2 + .8], [left, *[(x, 3, 1.5) for x in xs], *[(x, 3, 1.5) for x in xb], left]),
           ("hook", "translation", [0, .7, 3.3, 4, 4.7, 7.3, 8], [down, up, up, down, up, up, down])]
    still = [("trolley", "translation", [0, 1], [left, left]), ("hook", "translation", [0, 1], [down, down])]
    sheet = build("construction_depot", nodes)
    rig("construction_depot", places, {"idle_loop": still, "work_loop": run})
    return sheet


if __name__ == "__main__":
    sheets = [port(), depot()]
    if len(sys.argv) > 1:
        page = Image.new("RGB", (sum(s.width for s in sheets) * 2, max(s.height for s in sheets) * 2), (90, 0, 90))
        x = 0
        for s in sheets:
            page.paste(s.resize((s.width * 2, s.height * 2), 0), (x, 0), s.resize((s.width * 2, s.height * 2), 0))
            x += s.width * 2
        page.save(sys.argv[1])

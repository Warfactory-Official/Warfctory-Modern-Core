"""assembly_*.glb of the vehicle factories: boxes, one drawing a face, 16 px a block, GregTech's colour ramps.

Usage: assembly_line_models.py [preview.png]"""
import json
import os
import struct
import sys
import zlib

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
GT = os.path.join(HERE, "../../GregTech-Modern/src/main/resources/assets/gtceu/textures/block/casings")
ASSETS = os.path.join(HERE, "../src/main/resources/assets/wfcore")
PX = 16


def ramp(path, keep=8, box=(0, 0, 16, 16)):
    a = np.asarray(Image.open(os.path.join(GT, path)).convert("RGB").crop(box), float).reshape(-1, 3)
    a = a[np.argsort(a @ (0.3, 0.59, 0.11))]
    return np.array([c.mean(0) for c in np.array_split(a, keep)])


STEEL = ramp("steam/steel/side.png")
MV = ramp("voltage/mv/side.png")
BRONZE = ramp("steam/bronze/side.png")
SLATE = ramp("solid/machine_casing_solid_steel_ctm.png", box=(1, 1, 15, 15))
DARK = SLATE * 0.6
CASINGS = os.path.join(ASSETS, "textures/block/casings")
BLACK = ramp(os.path.join(CASINGS, "machine_casing_turbine_titanium.png"))
ALUMINIUM = ramp(os.path.join(CASINGS, "aluminium_sheet_casing.png"))
# Casing -> body, frame, dark parts.
KITS = {"steel": (STEEL, SLATE, DARK), "titanium": (BLACK, ALUMINIUM, SLATE)}
HAZARD = np.array([(44, 40, 34), (196, 148, 44)], float)
YELLOW = HAZARD[1] * np.linspace(0.4, 1.2, 8)[:, None]


class Face:
    """Row 0 = top."""

    def __init__(self, w, h, colours, seed):
        self.w, self.h, self.c = w, h, colours
        self.rng = np.random.default_rng(seed)
        y, x = np.mgrid[0:h, 0:w]
        band = np.interp((x + y) % 4096, np.arange(0, 4097, 5), self.rng.random(820))
        self.t = 3.6 + 1.1 * (band - 0.5) + 0.7 * (self.rng.random((h, w)) - 0.5)
        self.rgb = np.full((h, w, 3), np.nan)

    def set(self, x, y, w, h, to):
        self.t[max(0, y):max(0, y + h), max(0, x):max(0, x + w)] = to

    def bevel(self, x=0, y=0, w=None, h=None, sunk=False):
        w, h = self.w if w is None else w, self.h if h is None else h
        a, b = (0.6, 6.4) if sunk else (6.4, 0.8)
        self.set(x, y, w, 1, a)
        self.set(x, y, 1, h, a)
        self.set(x, y + h - 1, w, 1, b)
        self.set(x + w - 1, y, 1, h, b)

    def rivet(self, x, y):
        self.set(x, y, 1, 1, 7)
        self.set(x + 1, y + 1, 1, 1, 0.4)

    def seam(self, x, y, n, down=False):
        self.set(x, y, *((1, n) if down else (n, 1)), 0.5)
        self.set(x + down, y + (not down), *((1, n) if down else (n, 1)), 5.4)

    def louvre(self, x, y, w, h):
        self.bevel(x, y, w, h, sunk=True)
        for k in range(1, h - 1):
            self.set(x + 1, y + k, w - 2, 1, (0, 5.2, 3)[(k - 1) % 3])

    def hazard(self, x, y, w, h):
        r, k = np.mgrid[y:y + h, x:x + w]
        self.rgb[y:y + h, x:x + w] = HAZARD[((k + r) // 3) % 2]

    def wear(self, n):
        for _ in range(n):
            x, y = self.rng.integers(1, max(2, self.w - 1)), self.rng.integers(1, max(2, self.h - 1))
            for q in range(self.rng.integers(2, 4)):
                if y + q < self.h - 1 and x - q > 0:
                    self.t[y + q, x - q] += 1.4

    def image(self):
        at = np.clip(np.round(self.t), 0, len(self.c) - 1).astype(int)
        return np.where(np.isnan(self.rgb), self.c[at], self.rgb)


def plate(f, n):
    if min(f.w, f.h) < 3:
        return
    f.bevel()
    if min(f.w, f.h) >= 7:
        for x in (2, f.w - 4):
            for y in (2, f.h - 4):
                f.rivet(x, y)
    f.wear(f.w * f.h // 60)


def vent(f, n):
    plate(f, n)
    if abs(n[1]) < 0.5 and min(f.w, f.h) >= 7:
        f.louvre(2, 3, f.w - 4, f.h - 5)


def boom(f, n):
    """Long side: webs of uneven pitch, a recess, a hazard band near the far end."""
    if max(f.w, f.h) < 20:
        return plate(f, n)
    f.bevel()
    if f.h < f.w:
        for x in np.cumsum([11, 17, 9, 15, 21, 12, 18, 10, 16, 14, 19, 13]):
            if x < f.w - 3:
                f.seam(int(x), 1, f.h - 2, down=True)
        f.wear(f.w // 6)
        return
    y = 3
    for k, step in enumerate((9, 7, 12, 6, 10, 8)):
        if y + step > f.h - 9:
            break
        if k % 2 == 0 and f.w >= 5:
            f.bevel(1, y, f.w - 2, step, sunk=True)
            f.t[y + 1:y + step - 1, 2:f.w - 2] = 1.6
        else:
            f.rivet(f.w // 2 - 1, y + step // 2)
        y += step + 1
    f.hazard(0, 2, f.w, 4)
    f.wear(f.h // 8)


def drum(f, n):
    if min(f.w, f.h) < 5:
        return plate(f, n)
    if abs(n[0]) > 0.5:
        y, x = np.mgrid[0:f.h, 0:f.w]
        r = np.hypot((x + 0.5) / f.w - 0.5, (y + 0.5) / f.h - 0.5) * 2
        f.t = np.select([r > 1, r > 0.72, r > 0.42], [2.2, np.where(x + y < f.w, 6.2, 3), 1], 4.8)
    else:
        f.bevel()


def stripes(f, n):
    if abs(n[1]) < 0.5:
        f.hazard(0, 0, f.w, f.h)
    else:
        plate(f, n)


def flat(f, n):
    f.t[:] = 3.4
    if f.h > 2:
        f.t[0], f.t[-1] = 5.4, 1.4


def slot(f, n):
    plate(f, n)
    if n[1] > 0.5:
        f.bevel(2, 2, f.w - 4, f.h - 4, sunk=True)
        f.t[3:-3, 3:-3] = 0
        f.hazard(2, 1, f.w - 4, 1)


def fins(f, n):
    if min(f.w, f.h) < 5 or abs(n[1]) > 0.5:
        return plate(f, n)
    f.bevel()
    for x in range(2, f.w - 1, 3):
        f.set(x, 1, 1, f.h - 2, 0.6)
        f.set(x + 1, 1, 1, f.h - 2, 5.6)


def tilt(degrees):
    a = np.radians(degrees)
    return np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])


def arm(body=STEEL, frame=SLATE, dark=DARK):
    tools = []
    for k, tool in enumerate((
            [(-.05, .1, -.05, .05, .47, .05, frame, plate), (-.2, .46, -.2, .2, .53, .2, body, plate)]
            + [(x - .05, .53, z - .05, x + .05, .65, z + .05, dark, flat) for x in (-.14, .14) for z in (-.14, .14)],
            [(-.07, .1, -.07, .07, .36, .07, frame, plate), (-.045, .36, -.045, .045, .55, .045, BRONZE, plate),
             (-.02, .55, -.02, .02, .65, .02, dark, flat)],
            [(-.09, .1, -.09, .09, .42, .09, body, plate), (-.15, .2, .09, .15, .42, .24, BRONZE, drum),
             (-.04, .42, -.04, .04, .58, .04, frame, plate), (-.075, .58, -.03, .075, .65, .03, dark, flat)],
            [(-.1, .1, -.1, .1, .38, .1, YELLOW, plate), (-.07, .2, .1, .07, .36, .26, dark, fins), (-.06, .38, -.06, .06, .5, .06, frame, drum),
             (-.04, .5, -.04, .04, .65, .04, dark, flat)])):
        tools += [(*box, tilt((0, 90, 180, -90)[k])) for box in tool]
    return {
        "base": [(-.47, 0, -.47, .47, .22, .47, frame, plate), (-.36, .22, -.36, .36, .8, .36, body, vent),
                 (-.41, .8, -.41, .41, .93, .41, frame, stripes)],
        "column": [(-.33, -.22, -.33, .33, -.08, .33, frame, plate), (-.36, -.08, -.22, -.21, .27, .22, body, drum),
                   (.21, -.08, -.22, .36, .27, .22, body, drum), (-.19, -.08, -.6, .19, .24, -.23, dark, fins)],
        "upper": [(-.2, -.2, -.2, .2, .2, .2, frame, drum), (-.15, .18, -.17, .15, 2.84, .17, body, boom),
                  (-.07, .35, -.31, .07, 1.35, -.18, dark, plate), (-.035, 1.35, -.275, .035, 2.45, -.205, frame, flat),
                  (-.09, 2.4, -.32, .09, 2.62, -.17, frame, plate)],
        "fore": [(-.27, -.2, -.2, .27, .2, .2, frame, drum), (-.11, .18, -.12, .11, 2.56, .12, body, boom),
                 (-.16, .02, -.52, .16, .34, -.2, dark, fins), (-.05, .34, -.19, .05, 2.3, -.12, dark, flat)],
        "head": [(-.13, -.13, -.13, .13, .13, .13, frame, drum), *tools],
    }


def crane(side, half, body=STEEL, frame=SLATE, dark=DARK, over=0):
    beams = []
    for x in (-side, side):
        beams += [(x - .12, -.25, -half, x + .12, 0, half, frame, boom)]
        beams += [(x - .17, -.3, z - .14, x + .17, .02, z + .14, dark, plate) for z in np.linspace(-half + .3, half - .3, 5)]
    s = side + .16 + over
    return {
        "runway": beams,
        "bridge": [(-s, -.62, -.17, s, -.27, .17, body, boom), (-side - .2, -.5, -.45, -side + .2, -.24, .45, frame, stripes),
                   (side - .2, -.5, -.45, side + .2, -.24, .45, frame, stripes)],
        "trolley": [(-.36, -.72, -.32, .36, -.36, -.18, frame, plate), (-.36, -.72, .18, .36, -.36, .32, frame, plate),
                    (-.3, -.98, -.26, .3, -.64, .26, body, vent), (.3, -.94, -.18, .58, -.66, .18, dark, fins)],
        "cable": [(x - .02, 0, z - .02, x + .02, 1, z + .02, dark, flat) for x in (-.16, .16) for z in (-.1, .1)],
        "magnet": [(-.38, 0, -.38, .38, .14, .38, dark, plate), (-.34, .14, -.34, .34, .3, .34, frame, stripes),
                   (-.22, .3, -.16, .22, .48, .16, body, plate)],
    }


def stand(body=STEEL, frame=SLATE, dark=DARK):
    return {"foot": [(-.3, 0, -.3, .3, .07, .3, frame, plate), (-.11, .07, -.11, .11, .26, .11, body, plate),
                  *[(min(x * .11, x * .2) - .03, .07, min(z * .11, z * .2) - .03, max(x * .11, x * .2) + .03, .15, max(z * .11, z * .2) + .03,
                     dark, flat) for x in (-1, 1) for z in (-1, 1)]],
         "head": [(-.065, -1.5, -.065, .065, -.07, .065, frame, flat), (-.15, -.07, -.15, .15, 0, .15, frame, stripes),
                  (-.19, -.09, -.05, -.15, .05, .05, frame, flat), (.15, -.09, -.05, .19, .05, .05, frame, flat)]}


def feeder(body=STEEL, frame=SLATE, dark=DARK):
    return {"feeder": [(-.45, 0, -.45, .45, .3, .45, frame, slot)]}


def tracks(side, half, body=STEEL, frame=SLATE, dark=DARK):
    sleepers = np.linspace(-half + .2, half - .2, 12)
    return {
        "rails": [(x * side + o - .05, .05, -half, x * side + o + .05, .16, half, frame, flat) for x in (-1, 1) for o in (-.3, .3)]
        + [(x * side - .42, 0, z - .09, x * side + .42, .05, z + .09, dark, plate) for x in (-1, 1) for z in sleepers],
        "carriage": [(-.47, .2, -.6, .47, .3, .6, body, stripes),
                     *[(o - .07, .1, z - .12, o + .07, .24, z + .12, dark, plate) for o in (-.3, .3) for z in (-.42, .42)]],
    }


SIDES = (((1, 0, 0), (0, 0, -1), (0, 1, 0)), ((-1, 0, 0), (0, 0, 1), (0, 1, 0)), ((0, 1, 0), (1, 0, 0), (0, 0, -1)),
         ((0, -1, 0), (1, 0, 0), (0, 0, 1)), ((0, 0, 1), (1, 0, 0), (0, 1, 0)), ((0, 0, -1), (-1, 0, 0), (0, 1, 0)))


def build(name, nodes):
    faces = []
    for node, boxes in nodes.items():
        for b, box in enumerate(boxes):
            lo, hi = np.array(box[:3], float), np.array(box[3:6], float)
            turn = box[8] if len(box) > 8 else np.eye(3)
            for s, axes in enumerate(SIDES):
                n, right, up = (np.array(a, float) for a in axes)
                size = hi - lo
                w, h = (max(1, int(round(abs(size @ a) * PX))) for a in (right, up))
                f = Face(w, h, box[6], zlib.crc32(f"{name}/{node}/{b}/{s}".encode()))
                box[7](f, n)
                mid = (lo + hi) / 2 + n * abs(size @ n) / 2
                r, u = right * abs(size @ right) / 2, up * abs(size @ up) / 2
                faces.append((node, f, [turn @ (mid + r * i + u * j) for i, j in ((-1, -1), (1, -1), (1, 1), (-1, 1))], turn @ n))
    order = sorted(range(len(faces)), key=lambda i: -faces[i][1].h)
    width = 2 ** int(np.ceil(np.log2(max(max(f[1].w for f in faces) + 2, np.sqrt(sum((f[1].w + 2) * (f[1].h + 2) for f in faces))))))
    at, x, y, row = {}, 0, 0, 0
    for i in order:
        f = faces[i][1]
        if x + f.w + 2 > width:
            x, y, row = 0, y + row, 0
        at[i] = (x + 1, y + 1)
        x, row = x + f.w + 2, max(row, f.h + 2)
    height = 2 ** int(np.ceil(np.log2(y + row)))
    sheet = np.zeros((height, width, 4), np.uint8)
    for i, (x, y) in at.items():
        img = np.pad(faces[i][1].image(), ((1, 1), (1, 1), (0, 0)), mode="edge")
        sheet[y - 1:y - 1 + img.shape[0], x - 1:x - 1 + img.shape[1]] = np.dstack([img.clip(0, 255), np.full(img.shape[:2], 255)])

    blob, views, accessors, out_nodes, meshes = bytearray(), [], [], [], []

    def view(data, target=None):
        while len(blob) % 4:
            blob.append(0)
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": len(data), **({"target": target} if target else {})})
        blob.extend(data)
        return len(views) - 1

    def accessor(a, kind, component):
        a = np.asarray(a, np.float32 if component == 5126 else np.uint16)
        extra = {"min": a.min(0).tolist(), "max": a.max(0).tolist()} if kind == "VEC3" else {}
        accessors.append({"bufferView": view(a.tobytes(), 34963 if kind == "SCALAR" else 34962), "componentType": component,
                          "count": len(a), "type": kind, **extra})
        return len(accessors) - 1

    for node in nodes:
        pos, nor, uv, index = [], [], [], []
        for i, (owner, f, corners, n) in enumerate(faces):
            if owner != node:
                continue
            k, (x, y) = len(pos), at[i]
            pos += corners
            nor += [n] * 4
            uv += [(x / width, (y + f.h) / height), ((x + f.w) / width, (y + f.h) / height), ((x + f.w) / width, y / height), (x / width, y / height)]
            index += [k, k + 1, k + 2, k, k + 2, k + 3]
        meshes.append({"name": node, "primitives": [{"attributes": {
            "POSITION": accessor(pos, "VEC3", 5126), "NORMAL": accessor(nor, "VEC3", 5126), "TEXCOORD_0": accessor(uv, "VEC2", 5126)},
            "indices": accessor(index, "SCALAR", 5123), "material": 0}]})
        out_nodes.append({"name": node, "mesh": len(meshes) - 1})
    os.makedirs(os.path.join(ASSETS, "textures/model"), exist_ok=True)
    Image.fromarray(sheet).save(os.path.join(ASSETS, f"textures/model/{name}.png"), optimize=True)
    while len(blob) % 4:
        blob.append(0)
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": list(range(len(out_nodes)))}], "nodes": out_nodes, "meshes": meshes,
           "materials": [{"name": name, "pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "metallicFactor": 0, "roughnessFactor": 1}}],
           "textures": [{"sampler": 0, "source": 0}], "samplers": [{"magFilter": 9728, "minFilter": 9728, "wrapS": 33071, "wrapT": 33071}],
           "images": [{"mimeType": "image/png", "extras": {"resourceLocation": f"wfcore:textures/model/{name}.png"}}], "accessors": accessors, "bufferViews": views,
           "buffers": [{"byteLength": len(blob)}]}
    text = json.dumps(doc, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    with open(os.path.join(ASSETS, f"model/{name}.glb"), "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(blob)))
        f.write(struct.pack("<I4s", len(text), b"JSON") + text + struct.pack("<I4s", len(blob), b"BIN\0") + blob)
    print(name, f"{width}x{height}", len(faces) * 2, "tris")
    return Image.fromarray(sheet)


if __name__ == "__main__":
    sheets = [build(f"assembly_{part.__name__}_{casing}", part(*kit)) for casing, kit in KITS.items() for part in (arm, stand, feeder)]
    sheets += [build("assembly_crane_light", crane(3.37, 5.5, *KITS["steel"])), build("assembly_crane_tank", crane(2.0, 7.0, *KITS["titanium"])),
               build("assembly_crane_depot", crane(1.0, 8.4, *KITS["titanium"], over=1.6)),
               build("assembly_tracks_depot", tracks(5.0, 8.2, *KITS["titanium"]))]
    if len(sys.argv) > 1:
        big = [s.resize((s.width * 3, s.height * 3), 0) for s in sheets]
        page = Image.new("RGB", (max(s.width for s in big), sum(s.height + 8 for s in big)), (90, 0, 90))
        y = 0
        for s in big:
            page.paste(s, (0, y), s)
            y += s.height + 8
        page.save(sys.argv[1])

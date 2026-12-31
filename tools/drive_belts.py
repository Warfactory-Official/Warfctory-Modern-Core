"""press_belt.glb, seismic_belt.glb: closed leather belts in the frame of their machine's model.

The sheet holds three periods; DriveBelt shifts it by up to one. Prints the period, blocks.
Usage: drive_belts.py"""
import json
import os
import struct

import numpy as np
from PIL import Image

from gunworks_models import MOTOR, SHAFT
from research_lab_model import ASSETS
from seismic_station_model import DRUM, MOTOR_X

PX, DEEP, ARC = 32, .03, np.radians(9)
HIDE, DARK_HIDE, THREAD, LACE = (np.array(c, float) for c in ((134, 90, 52), (84, 54, 32), (206, 170, 112), (168, 172, 176)))


def loop(a, ra, b, rb):
    """Counterclockwise in its plane, from wheel a's far side: points, normals, way."""
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    lean, along = np.arccos((ra - rb) / np.linalg.norm(d)), np.arctan2(d[1], d[0])
    points, normals = [], []
    for mid, r, t0, t1 in ((a, ra, along + lean, along + 2 * np.pi - lean), (b, rb, along - lean, along + lean)):
        for t in np.linspace(t0, t1, int(np.ceil((t1 - t0) / ARC)) + 1):
            n = np.array((np.cos(t), np.sin(t)))
            points.append(mid + r * n)
            normals.append(n)
    points.append(points[0])
    normals.append(normals[0])
    way = np.concatenate(([0], np.cumsum([np.linalg.norm(q - p) for p, q in zip(points, points[1:])])))
    return points, normals, way


def sheet(period, wide, rng):
    """Rows: outside, inside, edge; a pixel of padding round each."""
    h, k = max(4, round(wide * PX)), period
    out = np.empty((h, k, 3))
    out[:] = HIDE
    grain = rng.random((h, k))[..., None]
    out *= .86 + .22 * np.round(grain * 3) / 3
    for x in range(0, k, 8):
        out[:, x:x + 4] *= .9
        out[:, x] *= .82
    out[(0, -1), :] = DARK_HIDE
    if h > 4:
        out[(1, -2), :] = np.where(np.arange(k)[:, None] % 4 < 2, THREAD, out[1])
    # the joint: two plates and a pin
    out[:, 2:8] = DARK_HIDE * .7
    out[1:-1, 2:4] = LACE
    out[1:-1, 6:8] = LACE
    out[1:-1:2, 4:6] = LACE * .75
    inside = out.copy()
    inside[1:-1] = inside[1:-1] * .3 + DARK_HIDE * .55
    edge = np.empty((2, k, 3))
    edge[:] = DARK_HIDE * .9
    edge[:, ::4] = DARK_HIDE * .65
    edge[:, 2:8] = LACE * .6
    rows, at, y = [], [], 0
    for part in (out, inside, edge):
        rows.append(np.pad(part, ((1, 1), (0, 0), (0, 0)), mode="edge"))
        at.append((y + 1, part.shape[0]))
        y += part.shape[0] + 2
    page = np.concatenate(rows)
    return np.tile(page, (1, 3, 1)).clip(0, 255).astype(np.uint8), at


def belt(name, a, ra, b, rb, side, wide, period, place, seed):
    """place(plane point, along the axle) -> model."""
    points, normals, way = loop(a, ra, b, rb)
    period = way[-1] / max(1, round(way[-1] / period))
    pixels = round(period * PX)
    page, rows = sheet(pixels, wide, np.random.default_rng(seed))
    high = page.shape[0]
    pos, nor, uv, index = [], [], [], []

    def quad(corners, flats, us, row):
        y, h = rows[row]
        k = len(pos)
        pos.extend(corners)
        nor.extend(flats)
        uv.extend((u / period / 3, v / high) for u, v in zip(us, (y, y, y + h, y + h)))
        n = np.cross(corners[1] - corners[0], corners[2] - corners[0])
        index.extend((k, k + 1, k + 2, k, k + 2, k + 3) if n @ flats[0] > 0 else (k, k + 2, k + 1, k, k + 3, k + 2))

    for i in range(len(points) - 1):
        cuts = np.linspace(0, 1, int(np.ceil((way[i + 1] - way[i]) / (period / 2))) + 1)
        for c0, c1 in zip(cuts, cuts[1:]):
            p, q = (points[i] + (points[i + 1] - points[i]) * c for c in (c0, c1))
            m, n = (normals[i] + (normals[i + 1] - normals[i]) * c for c in (c0, c1))
            s0, s1 = (way[i] + (way[i + 1] - way[i]) * c for c in (c0, c1))
            s0, s1 = s0 % period, s0 % period + s1 - s0
            lift = lambda v: place(v, 0) - place(np.zeros(2), 0)
            for row, up, sign in ((0, DEEP / 2, 1), (1, -DEEP / 2, -1)):
                e, f = p + m * up, q + n * up
                quad([place(e, side - wide / 2), place(f, side - wide / 2), place(f, side + wide / 2), place(e, side + wide / 2)],
                     [lift(m) * sign, lift(n) * sign, lift(n) * sign, lift(m) * sign], (s0, s1, s1, s0), row)
            for s in (-1, 1):
                x = side + s * wide / 2
                out = place(np.zeros(2), s) - place(np.zeros(2), 0)
                quad([place(p + m * DEEP / 2, x), place(q + n * DEEP / 2, x), place(q - n * DEEP / 2, x), place(p - m * DEEP / 2, x)],
                     [out] * 4, (s0, s1, s1, s0), 2)
    save(name, page, pos, nor, uv, index)
    print(name, f"period {period:.4f}, {len(index) // 3} tris, sheet {page.shape[1]}x{high}")


def save(name, page, pos, nor, uv, index):
    blob, views, accessors = bytearray(), [], []
    for a, kind, component, target in ((np.asarray(pos, np.float32), "VEC3", 5126, 34962), (np.asarray(nor, np.float32), "VEC3", 5126, 34962),
                                       (np.asarray(uv, np.float32), "VEC2", 5126, 34962), (np.asarray(index, np.uint16), "SCALAR", 5123, 34963)):
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": a.nbytes, "target": target})
        blob.extend(a.tobytes() + b"\0" * (-a.nbytes % 4))
        accessors.append({"bufferView": len(views) - 1, "componentType": component, "count": len(a), "type": kind,
                          **({"min": a.min(0).tolist(), "max": a.max(0).tolist()} if kind == "VEC3" else {})})
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"name": "belt", "mesh": 0}],
           "meshes": [{"name": "belt", "primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2}, "indices": 3, "material": 0}]}],
           "materials": [{"name": "belt", "pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "metallicFactor": 0, "roughnessFactor": 1}}],
           "textures": [{"sampler": 0, "source": 0}], "samplers": [{"magFilter": 9728, "minFilter": 9728, "wrapS": 10497, "wrapT": 33071}],
           "images": [{"mimeType": "image/png", "extras": {"resourceLocation": f"wfcore:textures/model/{name}.png"}}],
           "accessors": accessors, "bufferViews": views, "buffers": [{"byteLength": len(blob)}]}
    text = json.dumps(doc, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    with open(os.path.join(ASSETS, f"model/{name}.glb"), "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(blob)))
        f.write(struct.pack("<I4s", len(text), b"JSON") + text + struct.pack("<I4s", len(blob), b"BIN\0") + blob)
    Image.fromarray(page).save(os.path.join(ASSETS, f"textures/model/{name}.png"), optimize=True)


if __name__ == "__main__":
    belt("press_belt", SHAFT[::-1], 1.52, MOTOR[::-1], .18, 1.95, .24, 2.1, lambda p, x: np.array((x, p[1], p[0])), 3)
    belt("seismic_belt", DRUM[:2], .415, (MOTOR_X, .57), .205, -.455, .125, 1.1, lambda p, z: np.array((p[0], p[1], z)), 4)

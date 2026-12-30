"""NTM OBJ -> GLB. One node per OBJ group, origin kept, textures referenced by resource location.

ntm_reactor_models.py --obj in.obj --out out.glb --texture wfcore:textures/model/reactor/x.png [--glow ...] [--group-texture GROUP=LOC ...]
"""
import argparse
import json
import struct

import numpy as np


def parse(path):
    v, vt, vn, groups, name = [], [], [], {}, "main"
    for line in open(path):
        t = line.split()
        if not t:
            continue
        if t[0] == "v":
            v.append([float(x) for x in t[1:4]])
        elif t[0] == "vt":
            vt.append([float(t[1]), 1 - float(t[2])])
        elif t[0] == "vn":
            vn.append([float(x) for x in t[1:4]])
        elif t[0] in "og" and len(t) > 1:
            name = t[1]
        elif t[0] == "f":
            face = [[int(i) if i else 0 for i in c.split("/")] + [0, 0] for c in t[1:]]
            for k in range(1, len(face) - 1):
                groups.setdefault(name, []).append((face[0], face[k], face[k + 1]))
    return np.array(v), vt, vn, groups


def resolve(i, n):
    return i - 1 if i > 0 else n + i


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--obj", required=True)
    a.add_argument("--out", required=True)
    a.add_argument("--texture", required=True)
    a.add_argument("--glow")
    a.add_argument("--group-texture", action="append", default=[])
    a = a.parse_args()
    v, vt, vn, groups = parse(a.obj)
    own = dict(x.split("=", 1) for x in a.group_texture)
    blob, views, accessors, meshes, nodes = bytearray(), [], [], [], []
    images, materials = [], []

    def image(loc):
        images.append({"mimeType": "image/png", "extras": {"resourceLocation": loc}})
        return {"index": len(images) - 1}

    def material(loc, glow=None):
        m = {"name": loc.rsplit("/", 1)[-1][:-4], "doubleSided": True, "alphaMode": "MASK",
             "pbrMetallicRoughness": {"baseColorTexture": image(loc), "metallicFactor": 0, "roughnessFactor": 1}}
        if glow:
            m |= {"emissiveTexture": image(glow), "emissiveFactor": [1, 1, 1]}
        materials.append(m)
        return len(materials) - 1

    shared = material(a.texture, a.glow)
    own = {g: material(loc) for g, loc in own.items()}

    def push(data, kind, comp, target):
        while len(blob) % 4:
            blob.append(0)
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": data.nbytes, "target": target})
        blob.extend(data.tobytes())
        acc = {"bufferView": len(views) - 1, "componentType": comp, "count": len(data), "type": kind}
        if kind == "VEC3":
            acc |= {"min": data.min(0).tolist(), "max": data.max(0).tolist()}
        accessors.append(acc)
        return len(accessors) - 1

    for name, tris in groups.items():
        seen, pos, nor, uv, idx = {}, [], [], [], []
        for tri in tris:
            p = [v[resolve(c[0], len(v))] for c in tri]
            flat = np.cross(p[1] - p[0], p[2] - p[0])
            size = np.linalg.norm(flat)
            if size == 0:
                continue
            flat /= size
            for c, at in zip(tri, p):
                n = vn[resolve(c[2], len(vn))] if c[2] else flat.tolist()
                key = (*c[:2], *n)
                if key not in seen:
                    seen[key] = len(pos)
                    pos.append(at)
                    nor.append(n)
                    uv.append(vt[resolve(c[1], len(vt))] if c[1] else [0, 0])
                idx.append(seen[key])
        f = lambda x: np.array(x, np.float32)
        prim = {"attributes": {"POSITION": push(f(pos), "VEC3", 5126, 34962), "NORMAL": push(f(nor), "VEC3", 5126, 34962),
                               "TEXCOORD_0": push(f(uv), "VEC2", 5126, 34962)},
                "indices": push(np.array(idx, np.uint32), "SCALAR", 5125, 34963), "material": own.get(name, shared)}
        meshes.append({"name": name, "primitives": [prim]})
        nodes.append({"name": name, "mesh": len(meshes) - 1})
        print(name, len(tris), "min", np.min(pos, 0).round(3).tolist(), "max", np.max(pos, 0).round(3).tolist())
    while len(blob) % 4:
        blob.append(0)
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": list(range(len(nodes)))}], "nodes": nodes,
           "meshes": meshes, "materials": materials, "images": images, "accessors": accessors, "bufferViews": views,
           "textures": [{"sampler": 0, "source": i} for i in range(len(images))],
           "samplers": [{"magFilter": 9728, "minFilter": 9728, "wrapS": 10497, "wrapT": 10497}],
           "buffers": [{"byteLength": len(blob)}]}
    head = json.dumps(doc, separators=(",", ":")).encode()
    head += b" " * (-len(head) % 4)
    with open(a.out, "wb") as out:
        out.write(struct.pack("<4sII", b"glTF", 2, 28 + len(head) + len(blob)))
        out.write(struct.pack("<I4s", len(head), b"JSON") + head + struct.pack("<I4s", len(blob), b"BIN\0") + blob)


main()

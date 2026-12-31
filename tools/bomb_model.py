#!/usr/bin/env python3
"""Bomb casing + bomb core, in the ordnance style: hull and sheet code imported from ../WF-Ballistics/art/missiles."""
import json
import sys
import tempfile
from math import cos, pi, radians, sin
from pathlib import Path
from types import ModuleType

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/wfcore'
sys.dont_write_bytecode = True
sys.path.insert(0, str(ROOT.parent / 'WF-Ballistics/art/missiles'))


class Vector(np.ndarray):
    def __new__(cls, xyz=(0, 0, 0)):
        return np.asarray(xyz, float).view(cls)


for name in ('bpy', 'bmesh', 'mathutils'):
    sys.modules[name] = ModuleType(name)
sys.modules['mathutils'].Vector = Vector
from build import ALLOY, BAND, BASE, BLACK, BLUE, EDGE, GLINT, IRON, SEAL, SHADOW, WHITE, Hull  # noqa: E402
from catalogue import Store  # noqa: E402
import paint as sheet  # noqa: E402

sheet.density = lambda s: 32
RED, GREEN = BLUE, GLINT
SIDE = pi / 2
LABELS = dict(nuclear_bomb=((37, 56), (60, 71)), bomb_core=((16, 29),))


def store(name, length, diameter, span, paint, code):
    return Store(name, length, diameter, span, 'bomb', 'nuclear', paint, code, name, name, Path(tempfile.gettempdir()))


def box(h, lo, hi, color):
    """x, y in blocks from the axis, z in blocks from the tail."""
    v = [h.vertex((x, y, z)) for z in (lo[2], hi[2]) for x, y in ((lo[0], lo[1]), (hi[0], lo[1]), (hi[0], hi[1]), (lo[0], hi[1]))]
    for f, c in (([0, 3, 2, 1], color), ((4, 5, 6, 7), color), ((0, 1, 5, 4), SHADOW), ((2, 3, 7, 6), EDGE if color == BASE else color),
                 ((1, 2, 6, 5), color), ((3, 0, 4, 7), color)):
        h.face([v[i] for i in f], c)


NOSE = [(.8, 1, None), (.862, .955, None), (.915, .83, None), (.958, .62, None), (.985, .4, None), (1, .22, IRON)]
BODY = [(.03, .3, IRON), (.05, .4, None), (.16, .66, None), (.27, .88, None), (.36, 1, None), (.58, 1, None)]


def bomb(stage, bare=False):
    s = store('nuclear_bomb', 3, 1.08, 1.5, 'olive', 'BC-1')
    h = Hull(s)
    if stage in ('empty', 'tuning'):
        h.turn(BODY + [(.8, 1, SHADOW), (.8, .84, BLACK), (.62, .82, BLACK)], 20, phase=SIDE)
        for i in range(8):
            a = 2 * pi * i / 8
            h.turn([(.797, .035, ALLOY), (.812, .035, ALLOY)], 6, (.92 * h.r * cos(a), .92 * h.r * sin(a)))
        if stage == 'tuning':
            h.turn([(.63, .5, IRON), (.7, .56, BASE), (.76, .56, BAND), (.785, .56, BASE), (.83, .5, IRON), (.845, .3, SEAL)], 16)
    else:
        h.turn(BODY + NOSE, 20, phase=SIDE)
        h.collar(.802, 1.02, IRON, .012, 20)
    for t in (.37, .61):
        h.collar(t, 1.025, SEAL, .013, 20)
    h.fins(4, s.span / 2, (.012, .0, .1, .29), phase=pi / 4, root=.42, thick=.1)
    h.turn([(.0, 1.24, SEAL), (.085, 1.3, EDGE), (.085, 1.24, SHADOW), (.0, 1.18, SHADOW)], 20, hollow=True)
    if bare:
        return s, h
    for t in (.43, .53):
        z = t * s.length
        box(h, (-.05, .5, z - .05), (.05, .62, z + .05), IRON)
    r = s.diameter / 2
    box(h, (-.13, r - .04, 1.98), (.13, r + .1, 2.24), IRON)
    box(h, (-.05, r + .1, 2.06), (.05, r + .15, 2.16), dict(empty=BLACK, tuning=BAND, ready=GREEN, armed=RED)[stage])
    floor = -.8
    for z in (1.02, 1.98):
        box(h, (-.52, floor + .1, z - .09), (.52, floor + .3, z + .09), SHADOW)
        for x in (-1, 1):
            box(h, (min(x * .52, x * .36), floor + .3, z - .09), (max(x * .52, x * .36), floor + .52, z + .09), SHADOW)
    for x in (-.5, .36):
        box(h, (x, floor, .55), (x + .14, floor + .1, 2.45), IRON)
    # Gauge at the nose, dial at the tail.
    box(h, (.3, floor + .1, 2.26), (.36 + .14, floor + .62, 2.42), SEAL)
    box(h, (.33, floor + .38, 2.42), (.47, floor + .54, 2.43), WHITE)
    box(h, (.39, floor + .39, 2.43), (.41, floor + .52, 2.436), RED)
    box(h, (.3, floor + .1, .58), (.5, floor + .62, .74), SEAL)
    h.turn([(.571 / 3, .1, ALLOY), (.548 / 3, .085, BLACK)][::-1], 10, (.4, floor + .47))
    return s, h


def core(bare=False):
    s = store('bomb_core', .62, .39, .46, 'slate', 'C-1')
    h = Hull(s)
    h.turn([(0, .62, IRON), (.05, .8, None), (.14, 1, None), (.5, 1, None), (.84, 1, None), (.93, .8, None), (1, .5, IRON)], 16, phase=SIDE)
    for t in (.16, .82):
        h.collar(t, 1.09, SEAL, .05)
    for a in range(0 if bare else 4):
        h.panel(pi / 4 + a * pi / 2, .95 * h.r, 1.16 * h.r, .2, .24, .74, .78, .22 * h.r, IRON)
    return s, h


def normals(h):
    """Hull.smooth without Blender."""
    pts = [np.array(v, float) for v in h.vertices]
    face = []
    for f in h.faces:
        p = [pts[i] for i in f]
        face.append(sum(np.cross(p[i] - p[0], p[i + 1] - p[0]) for i in range(1, len(p) - 1)) / 2)
    unit = [n / np.linalg.norm(n) for n in face]
    around = {}
    for i, f in enumerate(h.faces):
        for v in f:
            around.setdefault(v, []).append(i)
    out = []
    for i, f in enumerate(h.faces):
        row = []
        for v in f:
            n = sum(face[q] for q in around[v] if q == i or h.rings[i] is not None and h.rings[q] is not None
                    and (h.rings[i] == h.rings[q] or unit[i] @ unit[q] > cos(radians(40))))
            row.append(n / np.linalg.norm(n))
        out.append(row)
    return out


def outward(h):
    """Closed shells wound outward."""
    edges = {}
    for i, f in enumerate(h.faces):
        for v, w in zip(f, f[1:] + f[:1]):
            edges.setdefault(frozenset((v, w)), []).append((i, v))
    flip = {}
    for start in range(len(h.faces)):
        if start in flip:
            continue
        flip[start], shell = False, [start]
        for i in shell:
            f = h.faces[i]
            for v, w in zip(f, f[1:] + f[:1]):
                for j, u in edges[frozenset((v, w))]:
                    if j not in flip:
                        flip[j] = flip[i] ^ (u == v)
                        shell.append(j)
        volume = 0
        for i in shell:
            q = [np.array(h.vertices[v], float) for v in h.faces[i]]
            volume += (-1 if flip[i] else 1) * sum(q[0] @ np.cross(q[k], q[k + 1]) for k in range(1, len(q) - 1))
        if volume < 0:
            for i in shell:
                flip[i] = not flip[i]
    at = 0
    for i, f in enumerate(h.faces):
        n = len(f)
        if flip[i]:
            h.faces[i] = list(f)[::-1]
            h.uv[at:at + n] = h.uv[at:at + n][::-1]
        at += n


def write(h, path, place, turn):
    lines, at = ['mtllib ordnance.mtl', 'o ' + path.stem], 0
    lines += ['v %.5f %.5f %.5f' % tuple(place(np.array(v, float))) for v in h.vertices]
    lines += ['vt %.6f %.6f' % uv for uv in h.uv]
    vn = [n for row in normals(h) for n in row]
    lines += ['vn %.4f %.4f %.4f' % tuple(turn(n)) for n in vn] + ['usemtl ordnance']
    for f in h.faces:
        lines.append('f ' + ' '.join(f'{v + 1}/{at + i + 1}/{at + i + 1}' for i, v in enumerate(f)))
        at += len(f)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text('\n'.join(lines) + '\n')


def dump(path, data):
    path.write_text(json.dumps(data, indent=2) + '\n')


def skin(s, h):
    raw = s.assets / 'raw_models/missiles' / (s.mesh + '.obj')
    write(h, raw, lambda v: (v[0], v[2], -v[1]), lambda v: (v[0], v[2], -v[1]))
    image = sheet.paint(s)
    raw.unlink()
    # Lying nose-first, the sheet's second label row reads upside down.
    n = image.height * 3 // 4
    for x0, x1 in LABELS[s.mesh]:
        spot = (x0, 3 * n // 4 - 6, x1, 3 * n // 4 + 6)
        image.paste(image.crop(spot).transpose(Image.Transpose.ROTATE_180), spot)
    w, hgt = image.size
    for cell, color in ((RED, (196, 40, 32)), (GREEN, (92, 196, 84))):
        x, y = round((cell % 6 * 52) * w / 512), round((192 + cell // 6 * 32) * hgt / 256)
        image.paste(color, (x, y, round((cell % 6 * 52 + 52) * w / 512), round((224 + cell // 6 * 32) * hgt / 256)))
    image.save(ASSETS / 'textures/block' / (s.skin + '.png'))


def model(name, obj, texture, **extra):
    dump(ASSETS / 'models' / (name + '.json'), dict(
        loader='neoforge:obj', model=f'wfcore:models/block/{obj}.obj', flip_v=True, automatic_culling=False,
        textures=dict(ordnance=f'wfcore:block/{texture}', particle=f'wfcore:block/{texture}'), **extra))


def pose(scale, lift=0):
    turned = dict(rotation=[0, 90, 0], translation=[0, lift, 0], scale=[scale] * 3)
    return dict(display=dict(gui=dict(rotation=[25, 215, 0], translation=[0, -1.2 * (scale < 1), 0], scale=[(.34 if scale < 1 else 1.5)] * 3),
                             ground=turned, fixed=turned, thirdperson_righthand=turned, thirdperson_lefthand=turned,
                             firstperson_righthand=turned, firstperson_lefthand=turned))


def main():
    blocks = ASSETS / 'models/block'
    (blocks / 'ordnance.mtl').write_text('newmtl ordnance\nKa 1 1 1\nKd 1 1 1\nd 1\nillum 1\nmap_Kd #ordnance\n')
    lying = (lambda v: (.5 - v[0], .8 + v[1], 2 - v[2])), (lambda v: (-v[0], v[1], -v[2]))
    for stage in ('empty', 'tuning', 'ready', 'armed'):
        s, h = bomb(stage)
        outward(h)
        if stage == 'ready':
            skin(*bomb(stage, True))
        write(h, blocks / f'bomb_casing_{stage}.obj', *lying)
        model(f'block/bomb_casing_{stage}', f'bomb_casing_{stage}', s.skin, ambientocclusion=False)
    model('item/bomb_casing', 'bomb_casing_empty', 'nuclear_bomb', **pose(.45))
    model('item/nuclear_bomb', 'bomb_casing_ready', 'nuclear_bomb', **pose(.45))
    s, h = core()
    outward(h)
    skin(*core(True))
    write(h, blocks / 'bomb_core.obj', lambda v: (.5 - v[0], .5 + v[1], .81 - v[2]), lying[1])
    model('item/bomb_core', 'bomb_core', 'bomb_core', **pose(1))
    lean = radians(38)
    tip = lambda v: np.array((-v[0], v[1] * cos(lean) + v[2] * sin(lean), v[1] * sin(lean) - v[2] * cos(lean)))
    write(h, blocks / 'fallen_core.obj', lambda v: tip(v - (0, 0, .31)) + (.5, .2, .5), tip)
    model('block/fallen_core', 'fallen_core', 'bomb_core', ambientocclusion=False)


if __name__ == '__main__':
    main()

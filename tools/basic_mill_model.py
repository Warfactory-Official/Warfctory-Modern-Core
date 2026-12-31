"""basic_mill.glb + its casing, monitor and cutter textures. Origin = foot of the controller, front -Z.

Usage: basic_mill_model.py [preview.png]"""
import os
import sys

import numpy as np
from PIL import Image

import research_lab_model
import seismic_station_model
from assembly_line_models import ASSETS, DARK, SLATE, STEEL, fins, flat, plate, vent
from mesh_tidy import settle
from research_lab_model import Mesh, hub, shine, write
from seismic_station_model import collar, disc, mouth, ribs, strand
from thermal_station_model import tube

STEPS = np.array([.4, .54, .68, .84, .96, 1.08, 1.2, 1.3])[:, None]
PAINT, YELLOW, RED = (np.array(c, float) * STEPS for c in ((86, 112, 96), (206, 160, 44), (178, 52, 44)))
BRASS, WOOD = (np.array(c, float) * STEPS for c in ((206, 160, 72), (150, 112, 70)))
LAMP = (255, 236, 200)
CREAM = (206, 198, 172)
# Drawn space -> blocks.
SCALE, SHIFT = 1.5, np.array((-.75, -.5, -.5))
# Places as in MillPose.
SPINDLE = (.5, 2.2, .2)
PIVOTS = {"cutter": SPINDLE, "feed_left": (-1.0, 1.5, .24), "feed_right": (2.0, 1.5, .24), "knee": (.5, 1.17, -.05),
          "capstan": (.92, 2.62, .8), "screw": (.5, 1.75, -.09)}
# Billet, as in BasicMillRenderer.
WORK = .34 / SCALE


def at(p):
    return np.array(p, float) * SCALE + SHIFT


def cyl(m, node, a, b, r, colours, paint, sides=12, cap=None, end=None):
    a, b = np.array(a, float), np.array(b, float)
    long = np.linalg.norm(b - a)
    up = (b - a) / long
    side = np.cross(up, (0, 0, 1.) if abs(up[2]) < .9 else (1., 0, 0))
    side /= np.linalg.norm(side)
    turn = np.column_stack((side, up, np.cross(side, up)))
    q = Mesh()
    q.serial = m.serial
    q.prism(node, [(r, 0), (r if end is None else end, long)], colours, paint, sides)
    if cap:
        disc(q, node, 0, r, False, colours, cap, sides)
        disc(q, node, long, r if end is None else end, True, colours, cap, sides)
    for f in q.faces:
        corners = [turn @ c + a for c in f[2]]
        if len(f) == 7:
            uv = [((c - f[5])[0] / f[6] + .5, (c - f[5])[2] / f[6] + .5) for c in f[2]]
            m.faces.append((f[0], f[1], corners, turn @ f[3], f[4], uv, 0, 0))
        else:
            m.faces.append((f[0], f[1], corners, turn @ f[3], f[4], f[5]))
    m.serial = q.serial


def slots(f, n):
    plate(f, n)
    if n[1] > .5:
        for y in range(2, f.h - 1, 3):
            f.t[y] = 1.2


def swarf(m, node, x0, x1, z0, z1, y, count, seed=3):
    r = np.random.default_rng(seed)
    for k in range(count):
        a, long = r.uniform(0, 6), r.uniform(.03, .1)
        turn = np.array(((np.cos(a), 0, np.sin(a)), (0, 1, 0), (-np.sin(a), 0, np.cos(a))))
        m.box(node, (-long, 0, -.018), (long, .03, .018), (STEEL, BRASS)[k % 2], flat, turn,
              (r.uniform(x0, x1), y + r.uniform(-.008, -.002), r.uniform(z0, z1)))


def dial(f, n):
    f.t[:] = 5.6
    f.t[-1] = 1.2
    f.t[:max(1, f.h // 2), ::2] = .4


def round_on(axis):
    a = np.array(axis, float)
    u = np.cross(a, (0, 1., 0))
    u /= np.linalg.norm(u)
    return a, u, np.cross(a, u)


def knob(m, node, p, axis, r, colours):
    p, a = np.array(p, float), np.array(axis, float)
    cyl(m, node, p - a * r, p - a * r * .4, r * .55, colours, flat, 8, flat, end=r)
    cyl(m, node, p - a * r * .4, p + a * r * .4, r, colours, flat, 8)
    cyl(m, node, p + a * r * .4, p + a * r, r, colours, flat, 8, flat, end=r * .55)


def handwheel(m, still, node, axis, r=.22, sides=20):
    """Dial on the machine; rim, spokes, nut and crank turn."""
    p = np.array(PIVOTS[node], float)
    a, u, v = round_on(axis)
    cyl(m, still, p, p + a * .03, .085, DARK, flat, 12, flat)
    cyl(m, still, p + a * .03, p + a * .07, .07, STEEL, dial, 16, flat)
    m.box(still, (-.01, .07, .03), (.01, .1, .06), RED, flat, np.column_stack((u, v, a)), p)
    near, far, inner = .085, .125, r - .035
    ring = [(np.cos(t), np.sin(t)) for t in np.arange(sides + 1) * 2 * np.pi / sides]
    for k, ((c0, s0), (c1, s1)) in enumerate(zip(ring, ring[1:])):
        d0, d1 = u * c0 + v * s0, u * c1 + v * s1
        out, w = (d0 + d1) / np.linalg.norm(d0 + d1), 2 * r * np.sin(np.pi / sides)
        o0, o1, i0, i1 = d0 * r, d1 * r, d0 * inner, d1 * inner
        for corners, n, h in (((o0 + a * near, o1 + a * near, o1 + a * far, o0 + a * far), out, far - near),
                              ((i1 + a * near, i0 + a * near, i0 + a * far, i1 + a * far), -out, far - near),
                              ((i0 + a * far, o0 + a * far, o1 + a * far, i1 + a * far), a, r - inner),
                              ((i1 + a * near, o1 + a * near, o0 + a * near, i0 + a * near), -a, r - inner)):
            if np.dot(np.cross(corners[1] - corners[0], corners[2] - corners[0]), n) < 0:
                corners = corners[::-1]
            m.face(node, w, h, (STEEL, PAINT)[k % 5 == 0], flat, [c + p for c in corners], n)
    for k in range(3):
        t = 2 * np.pi * (k + .25) / 3
        d = u * np.cos(t) + v * np.sin(t)
        m.box(node, (-.016, .03, -.012), (.016, inner + .004, .012), PAINT, flat, np.column_stack((np.cross(d, a), d, a)), p + a * .105)
    cyl(m, node, p + a * .07, p + a * .135, .05, PAINT, flat, 10, flat)
    cyl(m, node, p + a * .135, p + a * .16, .028, STEEL, flat, 6, flat)
    grip = p + u * (r - .02)
    cyl(m, node, grip + a * far, grip + a * (far + .02), .026, STEEL, flat, 8, flat)
    cyl(m, node, grip + a * (far + .02), grip + a * (far + .075), .02, DARK, flat, 8, end=.031)
    cyl(m, node, grip + a * (far + .075), grip + a * (far + .125), .031, DARK, flat, 8, flat, end=.022)


def capstan(m):
    p = np.array(PIVOTS["capstan"], float)
    a, u, v = round_on((1, 0, 0))
    cyl(m, "body", p, p + a * .05, .13, DARK, collar, 12, flat)
    cyl(m, "body", p + a * .05, p + a * .09, .11, STEEL, dial, 16, flat)
    cyl(m, "capstan", p + a * .09, p + a * .17, .065, PAINT, flat, 10, flat)
    cyl(m, "capstan", p + a * .17, p + a * .2, .032, STEEL, flat, 6, flat)
    for k in range(3):
        t = 2 * np.pi * k / 3 + .4
        d = u * np.cos(t) + v * np.sin(t) + a * .12
        d /= np.linalg.norm(d)
        cyl(m, "capstan", p + a * .13 + d * .05, p + a * .13 + d * .23, .015, STEEL, flat, 6)
        knob(m, "capstan", p + a * .13 + d * .25, d, .036, RED)


def body(m):
    b = "body"
    m.box(b, (.0, 1, .95), (1, 2.5, 1.85), PAINT, plate)
    m.box(b, (-.1, 1, .85), (1.1, 1.14, 1.95), DARK, plate)
    m.box(b, (.2, 1.3, .9), (.8, 2.1, .96), STEEL, ribs)
    m.box(b, (.08, 2.5, -.25), (.92, 3.05, 1.9), PAINT, plate)
    m.box(b, (.04, 2.72, -.29), (.96, 2.8, 1.94), YELLOW, flat)
    m.box(b, (.3, 3.05, .7), (.7, 3.12, 1.7), DARK, flat)
    m.prism(b, [(.3, 3.05), (.3, 3.6), (.2, 3.72)], SLATE, ribs, 12, mouth, at=(.5, 0, .2))
    m.box(b, (.36, 3.05, .45), (.64, 3.35, 1.4), DARK, vent)
    cyl(m, b, (.5, 2.5, .2), (.5, 2.26, .2), .2, STEEL, collar, 12, flat)
    m.box(b, (.12, 1, -.05), (.88, 1.36, .95), PAINT, vent)
    m.box(b, (.02, 1.28, -.1), (.98, 1.37, .7), SLATE, plate)
    handwheel(m, b, "knee", (0, 0, -1), .155)
    capstan(m)
    tube(m, b, [(1, 2.35, 1.2), (1.35, 2.75, .9), (1.3, 2.6, .5)], .025)
    cyl(m, b, (1.3, 2.66, .5), (1.12, 2.44, .36), .1, DARK, flat, 10, flat, end=.13)
    tube(m, b, [(.9, 2.56, .5), (1.12, 2.3, .34), (.72, 2.06, .24)], .03)
    swarf(m, b, -.9, 1.9, .05, .6, 1.0, 60, 5)
    m.box(b, (1.05, 1, 1.0), (2.1, 2, 1.98), SLATE, fins)
    tools(m)
    lens = Mesh()
    cyl(lens, "lit", (1.125, 2.446, .364), (1.118, 2.437, .358), .1, DARK, shine(LAMP), 10, shine(LAMP))
    m.faces += lens.faces


def pegs(f, n):
    if abs(n[2]) > .5:
        f.t[2::3, 2::3] = 1.2


def enamel(f, n):
    f.t[:] = 3.2
    f.bevel()


GT_TOOLS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../GregTech-Modern/src/main/resources/assets/gtceu/textures/item/tools")
METAL, BRONZE = (168, 176, 190), (214, 150, 84)
WHITE = (255, 255, 255)
HUNG = [[("handle_hammer", WHITE), ("hammer", METAL), ("hammer_overlay", WHITE)], [("wrench", METAL), ("wrench_overlay", WHITE)],
        [("handle_screwdriver", WHITE), ("screwdriver", METAL)], [("handle_saw", WHITE), ("saw", METAL), ("saw_overlay", WHITE)],
        [("handle_file", WHITE), ("file", BRONZE), ("file_overlay", WHITE)], [("wire_cutter_base", (200, 70, 60)), ("wire_cutter", METAL), ("wire_cutter_overlay", WHITE)]]


def sprite(layers):
    out = Image.new("RGBA", (16, 16))
    for name, tint in layers:
        a = np.array(Image.open(os.path.join(GT_TOOLS, name + ".png")).convert("RGBA")).astype(float)
        a[..., :3] *= np.array(tint) / 255
        out.alpha_composite(Image.fromarray(a.astype(np.uint8)))
    return np.array(out).astype(float)


def hang(m, node, layers, x, y, z, half=.14, shells=8, gap=.004):
    """Item picture as a stack of cut-out shells, towards -Z."""
    a = sprite(layers)
    for k in range(shells):
        shade = 1 if k == shells - 1 else .5 + .3 * k / shells

        def draw(f, n):
            f.rgb[:] = a[..., :3] * shade
            f.alpha[:] = np.where(a[..., 3] > 100, 255, 0)
        front = z - gap * k
        m.face(node, 16 / research_lab_model.PX, 16 / research_lab_model.PX, STEEL, draw,
               [(x + half, y - half, front), (x - half, y - half, front), (x - half, y + half, front), (x + half, y + half, front)], (0, 0, -1), True)


def tools(m):
    b = "body"
    m.box(b, (1.08, 2.0, 1.74), (1.92, 2.94, 1.79), WOOD, pegs)
    for lo, hi in (((1.04, 2.0), (1.09, 2.98)), ((1.91, 2.0), (1.96, 2.98)), ((1.09, 2.93), (1.91, 2.98))):
        m.box(b, (*lo, 1.71), (*hi, 1.8), DARK, flat)
    for k, layers in enumerate(HUNG):
        hang(m, b, layers, 1.77 - .27 * (k % 3), 2.79 - .285 * (k // 3), 1.738)
    # Chest: tray on top, three drawers, the middle one left open.
    x0, x1, z0, z1 = 1.1, 1.9, 1.2, 1.6
    m.box(b, (x0, 2.0, z0), (x1, 2.25, z1), RED, enamel)
    for lo, hi in (((x0, z0), (x1, z0 + .025)), ((x0, z1 - .025), (x1, z1)), ((x0, z0 + .025), (x0 + .025, z1 - .025)), ((x1 - .025, z0 + .025), (x1, z1 - .025))):
        m.box(b, (lo[0], 2.25, lo[1]), (hi[0], 2.31, hi[1]), RED, flat)
    m.box(b, (x0 + .025, 2.25, z0 + .025), (x1 - .025, 2.255, z1 - .025), DARK, flat)
    for k, (y, out) in enumerate(((2.02, .015), (2.1, .15), (2.175, .015))):
        front = z0 - out
        m.box(b, (x0 + .04, y, front), (x1 - .04, y + .065, front + .015), RED * 1.08, enamel)
        m.box(b, (1.36, y + .025, front - .025), (1.64, y + .04, front - .012), STEEL, flat)
        for x in (1.37, 1.61):
            m.box(b, (x, y + .025, front - .013), (x + .02, y + .04, front), STEEL, flat)
        if out > .1:
            m.box(b, (x0 + .05, y, front + .015), (x1 - .05, y + .012, z0), DARK, flat)
            for x in (x0 + .05, x1 - .065):
                m.box(b, (x, y + .012, front + .015), (x + .015, y + .05, z0), RED, flat)
            for q in range(7):
                x = x0 + .13 + q * .09
                cyl(m, b, (x, y + .024, front + .03), (x, y + .024, z0 - .01), .012, (STEEL, BRASS)[q % 3 == 1], strand, 6, flat)
    # In the tray: cutters in a block, oil can, rag.
    m.box(b, (1.15, 2.255, 1.42), (1.5, 2.31, 1.55), WOOD, flat)
    for q in range(6):
        x, zz, high = 1.185 + q * .056, 1.455 + .06 * (q % 2), .07 + .02 * (q % 3)
        cyl(m, b, (x, 2.31, zz), (x, 2.31 + high * .5, zz), .012, DARK, flat, 6)
        cyl(m, b, (x, 2.31 + high * .5, zz), (x, 2.31 + high, zz), .015, (STEEL, BRASS)[q % 2], strand, 6, flat)
    cyl(m, b, (1.75, 2.255, 1.47), (1.75, 2.35, 1.47), .06, PAINT, flat, 12, flat)
    cyl(m, b, (1.75, 2.35, 1.47), (1.75, 2.4, 1.47), .06, PAINT, flat, 12, flat, end=.018)
    cyl(m, b, (1.75, 2.39, 1.47), (1.66, 2.48, 1.42), .008, BRASS, flat, 6, flat)
    m.box(b, (1.2, 2.255, 1.25), (1.42, 2.275, 1.38), YELLOW * .8, flat)
    m.box(b, (1.24, 2.275, 1.27), (1.4, 2.29, 1.36), YELLOW * .9, flat)


def table(m):
    t = "table"
    m.box(t, (-1.0, 1.42, -.12), (2.0, 1.6, .6), STEEL, slots)
    m.box(t, (-1.02, 1.36, -.14), (2.02, 1.44, .62), DARK, flat)
    m.box(t, (.1, 1.6, -.02), (.9, 1.68, .44), SLATE, plate)
    m.box(t, (.18, 1.68, .3), (.82, 1.84, .4), SLATE, plate)
    m.box(t, (.18, 1.68, .02), (.82, 1.7, .3), STEEL, flat)
    m.box(t, (.44, 1.68, -.02), (.56, 1.78, .02), DARK, flat)
    handwheel(m, t, "feed_right", (1, 0, 0))
    handwheel(m, t, "feed_left", (-1, 0, 0))
    swarf(m, t, -.9, .0, -.05, .55, 1.6, 20)
    swarf(m, t, 1.0, 1.9, -.05, .55, 1.6, 20, 4)
    m.box("jaw", (.18, 1.702, .06), (.82, 1.836, .13), SLATE, plate)
    cyl(m, "jaw", (.5, 1.75, -.1), (.5, 1.75, .07), .025, STEEL, strand, 8, flat)
    cyl(m, "screw", (.5, 1.75, -.12), (.5, 1.75, -.06), .032, DARK, flat, 8, flat)
    cyl(m, "screw", (.39, 1.75, -.095), (.61, 1.75, -.095), .01, STEEL, flat, 6)
    for x in (.385, .615):
        knob(m, "screw", (x, 1.75, -.095), (1, 0, 0), .02, DARK)


def work(m):
    m.box("work", (.5 - WORK / 2, 1.7, .13), (.5 + WORK / 2, 1.86, .3), STEEL, flat)


def spindle(m):
    cyl(m, "quill", (.5, 2.44, .2), (.5, 2.16, .2), .12, DARK, flat, 10, flat)
    cyl(m, "cutter", (.5, 2.18, .2), (.5, 2.08, .2), .085, STEEL, collar, 10, flat)
    cyl(m, "cutter", (.5, 2.1, .2), (.5, 1.96, .2), .03, STEEL, strand, 6, flat)
    tube(m, "jet", [(.7, 2.05, .23), (.53, 1.95, .21)], .008)


def rack(m):
    """Blocks, not drawn space."""
    b, z0, z1 = "body", -.4, 2.3
    for x in (2.56, 3.34):
        for z in (z0, (z0 + z1) / 2, z1 - .1):
            m.box(b, (x, 0, z), (x + .1, 1, z + .1), YELLOW, flat)
        for y in (.16, .56):
            m.box(b, (x, y, z0 + .1), (x + .1, y + .08, z1 - .1), YELLOW, flat)
    for y in (.16, .56):
        for z in (z0, z1 - .1):
            m.box(b, (2.66, y, z), (3.34, y + .08, z + .1), YELLOW, flat)
        for q in range(5):
            m.box(b, (2.58 + q * .17, y + .08, z0 - .06), (2.72 + q * .17, y + .22, z1 + .04 - .12 * (q % 3)), (STEEL, SLATE)[q % 2], plate)


def build():
    for tool in (research_lab_model, seismic_station_model):
        tool.PX = 16 * SCALE
    m = Mesh()
    for part in (body, table, work, spindle):
        part(m)
    drawn = []
    for f in m.faces:
        f = list(f)
        f[2] = [at(c) for c in f[2]]
        if len(f) == 7:
            f[5], f[6] = at(f[5]), f[6] * SCALE
        drawn.append(tuple(f))
    for tool in (research_lab_model, seismic_station_model):
        tool.PX = 16
    m.faces = []
    rack(m)
    m.faces += drawn
    m.faces = [(f[0], f[1], [c - at(PIVOTS[f[0]]) for c in f[2]], *f[3:]) if f[0] in PIVOTS else f for f in m.faces]
    settle(m)
    return m


def noise(rgb, seed, amount=.022):
    grain = np.random.default_rng(seed).integers(-1, 2, (16, 16, 1)) * amount
    return np.array(rgb, float) * (1 + grain)


def casing(louvre=False, kick=False):
    c, a = np.array(CREAM, float), noise(CREAM, 5)
    a[0], a[:, 0], a[:, 15], a[15] = c * 1.12, c * 1.06, c * .78, c * .68
    if louvre:
        for y in range(4, 12, 2):
            a[y, 3:13], a[y + 1, 3:13] = c * .42, c * 1.1
    else:
        a[2:4, 2:14], a[2, 2:14] = c * .86, c * .74
    for y, x in ((2, 2), (2, 13), (11, 2), (11, 13)):
        a[y, x] = c * .5
    if kick:
        a[13:] = noise((58, 60, 64), 6, .06)[13:]
        a[13] = 92, 94, 98
    return a


def lid():
    c, a = np.array(CREAM, float), noise(CREAM, 5) * .9
    a[0], a[:, 0], a[15], a[:, 15] = c * 1.05, c * 1.05, c * .7, c * .7
    return a


def framed(rgb, seed):
    c, a = np.array(rgb, float), noise(rgb, seed, .05)
    a[0], a[:, 0], a[15], a[:, 15] = c * 1.4, c * 1.25, c * .6, c * .7
    return a


def louvred(rgb):
    a = framed(rgb, 8)
    a[4:12:2, 3:13] *= .45
    return a


def end_mill(metal, shank):
    a = np.zeros((16, 16, 4))
    for k in range(12):
        x, y = 2 + k, 13 - k
        for d, light in ((-1, .72), (0, 1), (1, 1.25)):
            rgb = np.array(shank if k > 6 else metal, float) * light * (.6 if k <= 6 and (k + d) % 3 == 0 else 1)
            a[np.clip(y + d, 0, 15), x], a[y, np.clip(x + d, 0, 15)] = (*rgb, 255), (*rgb, 255)
    return a


def save(name, a):
    path = os.path.join(ASSETS, "textures", name + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).save(path, optimize=True)


if __name__ == "__main__":
    save("block/casings/enamel/base", casing(kick=True))
    save("block/casings/enamel/panel", casing())
    save("block/casings/enamel/louvre", casing(louvre=True, kick=True))
    save("block/casings/enamel/top", lid())
    save("block/monitor/frame", framed((58, 62, 68), 2))
    save("block/monitor/back", louvred((58, 62, 68)))
    save("block/monitor/glass", framed((14, 22, 26), 3))
    save("block/monitor/arm", framed((206, 160, 44), 4))
    save("item/cutter_tool_steel", end_mill((150, 156, 164), (104, 108, 116)))
    save("item/cutter_high_speed_steel", end_mill((206, 176, 92), (132, 136, 144)))
    save("item/cutter_tungsten_carbide", end_mill((92, 88, 112), (176, 182, 190)))
    page = write(build(), "basic_mill", {}, {n: at(p).tolist() for n, p in PIVOTS.items()}, (0, 0, 0), {}, "MASK")
    if len(sys.argv) > 1:
        page.save(sys.argv[1])

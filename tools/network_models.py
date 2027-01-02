"""relay_mast.glb, network_hub.glb: antennas and fittings. Origin = foot of the block under the controller, front -Z.

Usage: network_models.py <gtceu textures dir>"""
import sys

import numpy as np
from PIL import Image

from assembly_line_models import DARK, SLATE, STEEL, flat, plate, vent
from mesh_tidy import settle
from research_lab_model import Mesh, dull, hub, shine, write, yaw
from seismic_station_model import ORANGE, collar, disc
from thermal_station_model import RED as LAMP, hatch, mounting, tube
from radar_station_model import OLIVE

STEPS = np.linspace(.4, 1.25, 8)[:, None]
WHITE = np.array((214, 216, 214.)) * np.linspace(.5, 1.12, 8)[:, None]
RED = np.array((176, 52, 42.)) * STEPS
FRONT = np.array((0, 0, -1.))


def join(m, q, turn, at):
    """Faces of q, turned. Discs keep their picture."""
    for f in q.faces:
        corners = [turn @ c + at for c in f[2]]
        if len(f) == 7:
            middle, size = f[5], f[6]
            m.faces.append((f[0], f[1], corners, turn @ f[3], f[4], [((c - middle)[0] / size + .5, (c - middle)[2] / size + .5) for c in f[2]], 0, 0))
        else:
            m.faces.append((f[0], f[1], corners, turn @ f[3], *f[4:]))
    m.serial = q.serial + 1


def rod(m, a, b, r, colours, paint, sides=12, caps=(None, None), r2=None):
    """Prism between two points; caps: paint of its ends."""
    a, b = np.array(a, float), np.array(b, float)
    long = np.linalg.norm(b - a)
    up = (b - a) / long
    side = np.cross(up, (0, 0, 1.) if abs(up[2]) < .9 else (1., 0, 0))
    side /= np.linalg.norm(side)
    q = Mesh()
    q.serial = m.serial
    far = r if r2 is None else r2
    q.prism("body", [(r, 0), (far, long)], colours, paint, sides)
    for y, size, up_, cap in ((0, r, False, caps[0]), (long, far, True, caps[1])):
        if cap:
            disc(q, "body", y, size, up_, colours, cap, sides)
    join(m, q, np.column_stack((side, up, np.cross(side, up))), a)


def bar(m, a, b, normal, wide, deep, colours, paint=flat):
    a, b = np.array(a, float), np.array(b, float)
    long = np.linalg.norm(b - a)
    up = (b - a) / long
    z = normal - up * (normal @ up)
    z /= np.linalg.norm(z)
    m.box("body", (-wide / 2, -long / 2, -deep / 2), (wide / 2, long / 2, deep / 2), colours, paint, np.column_stack((np.cross(up, z), up, z)), (a + b) / 2)


def dish(m, at, turn, r, arm=.5):
    """Link drum; at = face it is bolted to."""
    at, f = np.array(at, float), yaw(turn) @ FRONT
    rod(m, at - f * .02, at + f * .14, .24, DARK, plate, 8, (flat, flat))
    rod(m, at + f * .1, at + f * (arm - .1), .11, STEEL, flat, 8)
    rod(m, at + f * (arm - .14), at + f * (arm + .12), r * .5, STEEL, plate, 16, (flat, None), r * .96)
    rod(m, at + f * (arm + .1), at + f * (arm + .72), r, WHITE, plate, 16, (flat, hub))
    rod(m, at + f * (arm + .55), at + f * (arm + .66), r * 1.03, RED, flat, 16, (flat, flat))


def panels(m, at, high=1.9, wide=.42):
    """Three sector antennas round a pole."""
    for k in range(3):
        turn = yaw(k * 2 * np.pi / 3)
        f = turn @ FRONT
        for y in (.3, high - .3):
            bar(m, at + (0, y, 0), at + (0, y, 0) + f * .45, np.array((0, 1., 0)), .1, .1, DARK)
        m.box("body", (-wide / 2, 0, -.62), (wide / 2, high, -.4), WHITE, plate, turn, at)


def head(m, x, y, z):
    """Base plate, pole, sector antennas, whip."""
    at = np.array((x, y, z), float)
    m.box("body", at + (-.8, 0, -.8), at + (.8, .18, .8), DARK, plate)
    rod(m, at + (0, .15, 0), at + (0, 2.6, 0), .13, STEEL, flat, 8, (None, flat))
    panels(m, at + (0, .5, 0))
    rod(m, at + (0, 2.55, 0), at + (0, 4.2, 0), .05, WHITE, flat, 6, (None, flat))
    for s in (-.55, .55):
        m.box("body", at + (s - .12, .18, s - .12), at + (s + .12, .28, s + .12), DARK, flat)
        for node, paint in (("lit", shine(LAMP)), ("dark", dull(LAMP))):
            m.box(node, at + (s - .1, .28, s - .1), at + (s + .1, .52, s + .1), STEEL, paint)


def painted(frame, rgb):
    """The steel frame's own picture in another colour."""
    def draw(f, n):
        tone = frame[..., :3].mean(-1) / 200
        f.rgb[:] = np.array(rgb, float) * tone[..., None]
        f.alpha[:] = frame[..., 3]
    return draw


def sleeve(m, x, y, z, paint, out=.012):
    lo, hi = -out, 1 + out
    at = np.array((x, y, z), float)
    for a, b, n in (((hi, lo), (lo, lo), (0, 0, -1)), ((lo, hi), (hi, hi), (0, 0, 1)), ((lo, lo), (lo, hi), (-1, 0, 0)), ((hi, hi), (hi, lo), (1, 0, 0))):
        m.face("body", 1, 1, STEEL, paint, [at + (a[0], 0, a[1]), at + (b[0], 0, b[1]), at + (b[0], 1, b[1]), at + (a[0], 1, a[1])], n, glass=True)


def relay(frame):
    m, c, top = Mesh(), .5, 19
    for y in range(4, top):
        sleeve(m, 0, y, 0, painted(frame, (196, 62, 48) if (y - 4) // 3 % 2 == 0 else (226, 228, 226)))
    # collar: four strips round the mast's foot
    for lo, hi in (((-.35, -.35), (1.35, 0)), ((-.35, 1), (1.35, 1.35)), ((-.35, 0), (0, 1)), ((1, 0), (1.35, 1))):
        m.box("body", (lo[0], 4, lo[1]), (hi[0], 4.16, hi[1]), DARK, plate)
    for i in (-1, 1):
        for j in (-1, 1):
            x, z = c + i * 5, c + j * 5
            m.box("body", (x - .22, 1, z - .22), (x + .22, 1.12, z + .22), DARK, plate)
            m.box("body", (x - .07, 1.1, z - .16), (x + .07, 1.5, z + .16), STEEL, plate)
            for y in (11.5, 18.5):
                a, b = np.array((x, 1.4, z)), np.array((c + i * .55, y, c + j * .55))
                u = (b - a) / np.linalg.norm(b - a)
                tube(m, "body", [a, b], .035)
                rod(m, a + u * .5, a + u * 1.1, .09, ORANGE, flat, 6, (flat, flat))
                m.box("body", b - .1, b + .1, DARK, plate)
    for at, turn, r in (((c, 16.5, 0), 0, .95), ((1, 14.3, c), -np.pi / 2, .8), ((0, 13.2, c), np.pi / 2, .8)):
        dish(m, at, turn, r)
    head(m, c, top, c)
    m.box("body", (1.6, 4, -.6), (2.6, 4.7, .6), SLATE, vent)
    return m, (1.5, 1, -1.5)


def facet(f, n):
    f.t[:] = 4.6
    f.t[0], f.t[-1], f.t[:, 0] = 5.8, 3, 3.2


def ball(m, at, r, rows=8, sides=16, low=-.58):
    a = np.linspace(np.arcsin(low), np.pi / 2 - .06, rows + 1)
    for p, q in zip(a, a[1:]):
        m.prism("body", [(r * np.cos(p), r * np.sin(p)), (r * np.cos(q), r * np.sin(q))], WHITE, facet, sides, at=at)
    m.prism("body", [(r * np.cos(a[-1]), r * np.sin(a[-1])), (r * .05, r * 1.01)], RED, flat, sides, flat, at=at)


def network_hub(frame):
    m = Mesh()
    m.box("body", (-2.96, 1, -3.06), (-2.04, 2.95, -2.99), DARK, plate)
    m.box("body", (-2.88, 1.04, -3.11), (-2.12, 2.86, -3.05), OLIVE, hatch)
    rod(m, (2.5, 7.01, .5), (2.5, 7.35, .5), 2.45, DARK, collar, 16, (flat, mounting))
    ball(m, (2.5, 8.9, .5), 2.85)
    mast = np.array((-2.5, 0, .5))
    for lo, hi in ((6.05, 9), (10, 14)):
        for k in range(4):
            turn = yaw(k * np.pi / 2)
            for s, d in ((-1, 1.25), (1, 1.05)):
                bar(m, turn @ np.array((-.6 * s, lo, -d)) + mast, turn @ np.array((.6 * s, hi, -d)) + mast, turn @ FRONT, .2, .12, STEEL, plate)
    for y, turn, r in ((14.5, 0, .9), (14.5, np.pi / 2, .9), (14.5, np.pi, .9), (9.5, np.pi / 2, .8), (9.5, 0, .7)):
        dish(m, mast + (0, y, 0) + yaw(turn) @ FRONT * 1.5, turn, r)
    head(m, mast[0], 16, mast[2])
    m.box("body", (-.9, 6, -1.6), (0, 6.9, -.4), SLATE, vent)
    return m, (2.5, 1, -2.5)


if __name__ == "__main__":
    picture = np.asarray(Image.open(f"{sys.argv[1]}/block/material_sets/dull/frame_gt.png").convert("RGBA"), float)[:16, :16]
    for name, build in (("relay_mast", relay), ("network_hub", network_hub)):
        made, foot = build(picture)
        for face in made.faces:
            for corner in face[2]:
                corner -= foot
        made.faces = [(*f[:5], f[5] - np.array(foot), f[6]) if len(f) == 7 else f for f in made.faces]
        settle(made)
        write(made, name, {}, {}, (0, 0, 0), {}, see="MASK")

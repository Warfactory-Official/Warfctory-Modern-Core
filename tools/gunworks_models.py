"""stamping_press.glb, precision_mill.glb, gun_table.glb, ammo_press.glb. Blocks; origin = foot of the controller, front -Z.

Usage: gunworks_models.py [name ...]"""
import sys

import numpy as np

import research_lab_model
import seismic_station_model
from assembly_line_models import ALUMINIUM, DARK, SLATE, STEEL, flat, plate, stripes, vent
from basic_mill_model import BRASS, LAMP, STEPS, WOOD, cyl, slots, swarf
from deep_scanner_model import hazard, slab
from magazine_packer_model import BLUE
from mesh_tidy import lining, settle, tub
from radar_station_model import OLIVE, bar
from research_lab_model import Mesh, dull, hub, pane, pitch, shine, write, yaw
from seismic_station_model import ORANGE, YELLOW, collar, mouth, ribs, strand, wheel
from thermal_station_model import tube

WHITE, IRON, COPPER = (np.array(c, float) * STEPS for c in ((206, 210, 210), (74, 72, 74), (196, 112, 72)))
UP, BACK = np.array((0, 1., 0)), np.array((0, 0, 1.))
B = "body"


def rings(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    d = np.hypot(x - f.w / 2 + .5, y - f.h / 2 + .5)
    f.t[:] = np.where(d.astype(int) % 2, 5.2, 2.6)
    f.t[d < f.w * .17] = .5


def rail(m, node, points, y, h=1.0):
    points = [np.array((x, y, z), float) for x, z in points]
    for a, b in zip(points, points[1:]):
        k = max(1, round(np.linalg.norm(b - a) / 1.4))
        for level in (h, h * .55):
            bar(m, node, a + UP * level, b + UP * level, UP, .07, .07, YELLOW)
        for q in range(k + 1):
            p = a + (b - a) * q / k
            m.box(node, p + (-.04, 0, -.04), p + (.04, h, .04), YELLOW, flat)


def ladder(m, node, x, y0, y1, z, wide=.5):
    for s in (-1, 1):
        m.box(node, (x - .035, y0, z + s * wide / 2 - .035), (x + .035, y1, z + s * wide / 2 + .035), STEEL, flat)
    for y in np.arange(y0 + .2, y1, .33):
        m.box(node, (x - .025, y - .025, z - wide / 2), (x + .025, y + .025, z + wide / 2), STEEL, flat)


def beam(m, node, a, b, normal, wide, deep, colours, paint=flat):
    """bar() with its ends shut."""
    a, b = np.array(a, float), np.array(b, float)
    long = np.linalg.norm(b - a)
    up = (b - a) / long
    z = normal - up * (normal @ up)
    z /= np.linalg.norm(z)
    m.box(node, (-wide / 2, -long / 2, -deep / 2), (wide / 2, long / 2, deep / 2), colours, paint, np.column_stack((np.cross(up, z), up, z)), (a + b) / 2)


# ---------------------------------------------------------------- stamping press

GREEN = np.array((74, 104, 84), float) * STEPS
SHAFT, MOTOR, THROW, ROD, DIE_Z, ROLLERS = (5.35, 1.3), (4.68, 3.5), .25, 1.5, 1.25, 12


def curb(m, node, lo, hi, colours, paint, wall):
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    for a, b in (((x0, y0, z0), (x1, y1, z0 + wall)), ((x0, y0, z1 - wall), (x1, y1, z1)),
                 ((x0, y0, z0 + wall), (x0 + wall, y1, z1 - wall)), ((x1 - wall, y0, z0 + wall), (x1, y1, z1 - wall))):
        m.box(node, a, b, colours, paint)


BED, ROW, STACK, HOPPER, PINION = 2.192, .23, 3.75, 1.66, (2.08, 2.335)
SHEET = np.array((140, 146, 153.)) * STEPS


def feeder(m):
    """Three piles of blanks over the end of the roller bed; the pusher takes the lowest of each."""
    z = DIE_Z
    m.box("sheet", (3.5, 1.97, z - .45), (4.45, 2.186, z + .45), SLATE, plate)
    for x in (3.62, 4.3):
        for q in (z - .43, z + .31):
            m.box("sheet", (x, 1, q), (x + .12, 1.97, q + .12), GREEN, flat)
    for x in (STACK - .165, STACK + .137):
        for q in (z - .37, z - .125, z + .1, z + .345):
            m.box("sheet", (x, BED + .012, q), (x + .028, 2.95, q + .025), YELLOW if q in (z - .37, z + .345) else STEEL, flat)
        for y in (BED + .013, 2.86):
            m.box("sheet", (x + .004, y, z - .47), (x + .024, y + .05, z + .47), YELLOW, flat)
    for s in (-1, 1):
        m.box("sheet", (STACK - .19, 1.98, z + s * .47 - .025), (STACK + .19, 2.95, z + s * .47 + .025), GREEN, plate)
    for k in (-1, 0, 1):
        q = z + k * ROW
        m.box("stack", (STACK - .13, BED + .007, q - .095), (STACK + .13, 2.78, q + .095), SHEET, strips)
        m.box("stack", (STACK - .11, 2.78, q - .08), (STACK + .11, 2.84, q + .08), IRON, plate)
        cyl(m, "stack", (STACK, 2.84, q), (STACK, 3.0, q), .02, STEEL, flat, 8, flat)
        cyl(m, "stack", (STACK, 3.0, q), (STACK, 3.05, q), .038, ORANGE, flat, 8, flat)
        m.box("pusher", (STACK + .137, 2.191, q - .06), (4.27, 2.197, q + .06), STEEL, flat)
    m.box("pusher", (4.25, 2.19, z - .61), (4.33, 2.27, z + .61), ORANGE, plate)
    for s in (-1, 1):
        q = z + s * .58
        cyl(m, "pusher", (3.86, 2.23, q), (4.26, 2.23, q), .022, STEEL, flat, 8, flat)
        cyl(m, "sheet", (3.44, 2.23, q), (3.94, 2.23, q), .052, IRON, collar, 10, hub)
        for x in (3.5, 3.83):
            m.box("sheet", (x, 2.0, q - .03), (x + .05, 2.2, q + .03), DARK, flat)
            m.box("sheet", (x, 2.0, min(q, z + s * .4)), (x + .05, 2.05, max(q, z + s * .4)), DARK, flat)


def shoe(m):
    """Powder set, in place of the blanks: hopper, feed shoe on a rack, drums. Shoe drawn over the die."""
    z, h = DIE_Z, "hopper"
    m.box(h, (.62, 2.06, z - .49), (3.55, 2.19, z + .49), STEEL, scuffed)
    curb(m, "shoe", (-.67, 2.194, z - .39), (.67, 2.36, z + .39), ORANGE, plate, .03)
    m.box("shoe", (.67, 2.33, z - .35), (2.1, 2.36, z + .35), STEEL, brushed)
    for q in (z - .35, z + .31):
        m.box("shoe", (.67, 2.194, q), (2.1, 2.33, q + .04), IRON, flat)
    m.box("shoe", (.62, 2.2, z - .45), (2.12, 2.25, z - .39), STEEL, swathe)
    cyl(m, "pinion", (0, 0, -.03), (0, 0, .03), .085, BRASS, strand, 10, hub)
    x = PINION[0]
    cyl(m, h, (x, PINION[1], .45), (x, PINION[1], .8), .1, GREEN, ribs, 12, hub)
    m.box(h, (x - .07, 1, .5), (x + .07, 2.25, .68), GREEN, plate)
    # hopper
    at = (HOPPER, 0, z)
    m.prism(h, [(.2, 2.375), (.2, 2.6), (.42, 3.05), (.42, 3.45)], ALUMINIUM, bin_wall, 4, at=at)
    lining(m, h, [(.17, 2.375), (.17, 2.6), (.39, 3.05), (.39, 3.45)], SLATE, flat, 4, at)
    curb(m, h, (HOPPER - .45, 3.41, z - .45), (HOPPER + .45, 3.48, z + .45), YELLOW, flat, .06)
    for q in (z - .59, z + .52):
        for x in (HOPPER - .4, HOPPER + .2):
            m.box(h, (x, 1, q), (x + .07, 3.12, q + .07), GREEN, flat)
        m.box(h, (HOPPER - .42, 3.06, min(q, z + np.sign(q - z) * .4)), (HOPPER + .29, 3.13, max(q + .07, z + np.sign(q - z) * .4)), YELLOW, flat)
    for x, y, q in ((3.95, 1, .98), (4.05, 1, 1.56), (3.25, .14, -.1), (3.8, .14, -.2)):
        cyl(m, h, (x, y, q), (x, y + .66, q), .23, ORANGE if y < 1 else BLUE, drum_side, 14, hub)
        cyl(m, h, (x, y + .6, q), (x, y + .69, q), .245, STEEL, flat, 14, drum_lid)


def swathe(f, n):
    f.t[:, ::2] = 1.6


def strips(f, n):
    f.t[:] = 5.4
    if abs(n[1]) < .5:
        f.t[1::2] = 3.2


CREAM = np.array((198, 190, 164.)) * STEPS
GLYPHS = {"4": "101101111001001", "0": "111101101101111", "T": "111010010010010", "F": "111100110100100",
          "2": "111001111100111", "P": "111101111100100", "W": "1000110001101011010101010", "M": "1000111011101011000110001"}


def ink(f, x, y, w, h, colours, t=None):
    """Another paint over part of a face; None = keep the grain."""
    a = slice(max(0, y), max(0, y + h)), slice(max(0, x), max(0, x + w))
    f.rgb[a] = colours[np.clip(np.round(f.t[a] if t is None else np.full_like(f.t[a], t)), 0, 7).astype(int)]


def text(f, x, y, word, colours, t=5):
    for c in word:
        wide = len(GLYPHS[c]) // 5
        for q, on in enumerate(GLYPHS[c]):
            if on == "1":
                ink(f, x + q % wide, y + q // wide, 1, 1, colours, t)
        x += wide + 1


def warning(f, x, y):
    for k, w in enumerate((1, 3, 3, 5, 5)):
        ink(f, x + 2 - w // 2, y + k, w, 1, YELLOW, 6)
    ink(f, x + 2, y + 1, 1, 2, DARK, 0)
    ink(f, x + 2, y + 4, 1, 1, DARK, 0)


def frame(f, x, y, w, h, colours, t=3.6):
    """Bolted-on plate of another paint."""
    f.t[y:y + h, x:x + w] = t + .8 * (f.rng.random(f.t[y:y + h, x:x + w].shape) - .5)
    f.bevel(x, y, w, h)
    ink(f, x, y, w, h, colours)


def chips(f, n, colours=STEEL):
    """Paint knocked off along the edges."""
    for _ in range(n):
        x, y = f.rng.integers(0, f.w), f.rng.integers(0, f.h)
        side, long = f.rng.integers(4), f.rng.integers(1, 4)
        if side < 2:
            ink(f, x, (0, f.h - 1)[side], long, 1, colours, 5.6)
        else:
            ink(f, (0, f.w - 1)[side - 2], y, 1, long, colours, 5.6)


def drips(f, n, y=1):
    for _ in range(n):
        x, long = f.rng.integers(1, max(2, f.w - 1)), f.rng.integers(3, max(4, f.h // 2))
        f.t[y:y + long, x] -= 1.3


def grime(f, high):
    for k in range(min(high, f.h)):
        f.t[-1 - k, f.rng.random(f.w) < .9 - k / high] -= 1.4


def weld(f, y):
    f.t[y, ::2], f.t[y, 1::2] = 5.8, 2.2


def tread(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    f.t[:] = 2.8 + .5 * (f.rng.random((f.h, f.w)) - .5)
    f.t[(x % 4 == 1) & (y % 4 < 2) | (x % 4 > 2) & (y % 4 == 3)] = 5.4
    f.bevel()


def brushed(f, n):
    """Machined face: long grain, a few scratches."""
    f.t[:] = 4.2 + 1.3 * (f.rng.random((f.h, 1)) - .5) + .5 * (f.rng.random((f.h, f.w)) - .5)
    for _ in range(f.w * f.h // 90):
        x, y = f.rng.integers(0, f.w), f.rng.integers(0, f.h)
        f.t[y, x:x + f.rng.integers(3, 9)] += 1.6
    if min(f.w, f.h) > 2:
        f.bevel()


def scuffed(f, n):
    """Brushed, worn bright down the middle."""
    brushed(f, n)
    if min(f.w, f.h) > 6:
        across = 1 if f.h > f.w else 0
        line = np.linspace(-1, 1, f.t.shape[across])
        f.t += 1.2 * np.exp(-6 * line ** 2)[None, :] if across else 1.2 * np.exp(-6 * line ** 2)[:, None]


def bolster(f, n):
    if n[1] > .5:
        brushed(f, n)
        for y in range(3, f.h - 3, 6):
            f.t[y], f.t[y + 1], f.t[y + 2] = 1.8, .3, 6.2
        for _ in range(5):
            x, y = f.rng.integers(2, max(3, f.w - 6)), f.rng.integers(1, max(2, f.h - 4))
            f.t[y:y + 3, x:x + 4] -= 1.2
    else:
        flat(f, n)
        f.t[0, ::4] = 1
        f.t[:2, ::16] = 1


def foot(f, n):
    f.bevel()
    ink(f, 0, f.h - 4, f.w, 4, DARK, 4)
    ink(f, 0, f.h - 4, f.w, 1, DARK, 7)
    for x in range(4, f.w - 3, 10):
        ink(f, x, f.h - 3, 2, 2, STEEL, 6)
        ink(f, x + 1, f.h - 2, 1, 1, STEEL, 1)
    weld(f, f.h - 5)
    for x in range(13, f.w - 8, 17):
        f.seam(x, 1, f.h - 6, down=True)
    chips(f, 7)


def hazard_edge(f, n):
    plate(f, n)
    if n[2] < -.5:
        y, x = np.mgrid[0:min(9, f.h), 0:f.w]
        f.rgb[-len(y):] = np.where(((x + y) // 3 % 2 == 0)[..., None], (38, 38, 40), YELLOW[5])
        chips(f, 3)


def spine(f, n):
    if abs(n[0]) < .5:
        plate(f, n)
        return chips(f, 3)
    f.bevel()
    grime(f, 9)
    # Cover beside the tie rods, front half.
    x = 2 if n[0] < 0 else f.w - 11
    frame(f, x, 7, 9, 17, SLATE, 4)
    for a in (x + 1, x + 6):
        for b in (8, 21):
            f.rgb[b:b + 2, a:a + 2] = np.nan
            ink(f, a, b, 1, 1, STEEL, 7)
            ink(f, a + 1, b + 1, 1, 1, STEEL, 0)
    warning(f, x + 2, 11)
    ink(f, x + 2, 18, 5, 1, DARK, 0)
    drips(f, 4, 24)
    chips(f, 6)


def head(f, n):
    if n[1] > .5:
        return tread(f, n)
    if abs(n[0]) < .5:
        return hazard_edge(f, n)
    f.bevel()
    left = n[0] < 0  # front edge on the left
    at = lambda x, w: x if left else f.w - x - w
    # Cast pocket behind the shaft.
    x, w = at(27, 28), 28
    f.bevel(x, 6, w, 11, sunk=True)
    f.t[7:16, x + 1:x + w - 1] = 2 + .7 * f.rng.random((9, w - 2))
    for q in range(x + 6, x + w - 3, 7):
        f.set(q, 7, 1, 9, 5.8)
        f.set(q + 1, 7, 1, 9, 1)
    ink(f, 1, 20, f.w - 2, 7, CREAM)
    ink(f, 1, 19, f.w - 2, 1, DARK, 2)
    ink(f, 1, 27, f.w - 2, 1, DARK, 2)
    text(f, at(4, 13), 21, "WF2", DARK, 2)
    for q in range(5):
        ink(f, at(42 + 3 * q, 2), 21, 2, 5, (ORANGE, DARK)[q % 2], 4)
    drips(f, 7, 28)
    grime(f, 6)
    chips(f, 16)


def yoke(f, n):
    """Between the cheeks: oil behind the crank, a switch cabinet at the back."""
    if n[1] > .5 or min(f.w, f.h) < 20:
        return plate(f, n)
    f.bevel()
    if n[2] < 0:
        grime(f, 22)
        drips(f, 12, 8)
        return
    frame(f, 4, 5, f.w - 8, 25, ALUMINIUM, 3.4)
    f.t[6:29, f.w // 2] = 0
    ink(f, f.w // 2, 6, 1, 23, DARK, 0)
    for x in (f.w // 2 - 3, f.w // 2 + 2):
        ink(f, x, 16, 1, 4, DARK, 1)
    for k in range(4):
        ink(f, 7, 23 + k, 1, 1, DARK, 0)
    warning(f, 7, 9)
    for y in (22, 24, 26):
        ink(f, f.w - 11, y, 5, 1, DARK, 1)
    chips(f, 8)


def slide(f, n):
    if n[1] > .5 or min(f.w, f.h) < 10:
        return plate(f, n)
    f.bevel()
    f.bevel(0, 0, f.w, f.h - 3)
    y, x = np.mgrid[0:3, 0:f.w]
    f.rgb[-3:] = np.where(((x + y) // 3 % 2 == 0)[..., None], (38, 38, 40), YELLOW[5])
    for a in (2, f.w - 4):
        for b in (2, f.h - 7):
            f.rivet(a, b)
    if abs(n[2]) > .5:
        f.bevel(5, 1, f.w - 10, 9, sunk=True)
        ink(f, 6, 2, f.w - 12, 7, CREAM)
        text(f, (f.w - 11) // 2, 3, "40T", DARK, 1)
    else:
        for q in range(4, f.w - 4, 4):
            f.seam(q, 2, f.h - 8, down=True)
    chips(f, 9)


def gib(f, n):
    """Slide guide: oil grooves in brass, black grease along the edges."""
    brushed(f, n)
    if min(f.w, f.h) > 8:
        y, x = np.mgrid[0:f.h, 0:f.w]
        f.t[((x + y) % 9 == 0) | ((x - y) % 9 == 0)] = 1.6
        ink(f, 0, 0, 1, f.h, DARK, 3)
        ink(f, f.w - 1, 0, 1, f.h, DARK, 2)


def holder(f, n):
    brushed(f, n)
    if f.w > 12 and f.h < 8:
        for x in range(3, f.w - 2, 6):
            f.set(x, f.h // 2, 2, 1, .2)


def bin_wall(f, n):
    """Bare sheet: weld seams, dust towards the outlet; a weighed-load label on the front."""
    f.t[:] = 3.8 + .9 * (f.rng.random((1, f.w)) - .5) + .5 * (f.rng.random((f.h, f.w)) - .5)
    f.bevel()
    if f.w > 10:
        f.seam(f.w // 3 if n[2] > 0 else f.w - 4, 1, f.h - 2, down=True)
    grime(f, max(2, f.h // 2))
    if n[2] < -.9 and f.h > 5:
        x = (f.w - 11) // 2
        ink(f, x, 0, 11, 7, YELLOW, 6)
        text(f, x + 1, 1, "PM", DARK, 1)
        f.rgb[:] = f.rgb[:, ::-1].copy()  # prism faces are drawn mirrored


def drum_side(f, n):
    ribs(f, n)
    f.t[:2], f.t[-1] = 6, .8
    ink(f, 0, f.h // 2 - 2, f.w, 4, CREAM, 5)
    ink(f, 0, f.h // 2, f.w, 1, DARK, 2)


def drum_lid(f, n):
    y, x = np.mgrid[0:f.h, 0:f.w]
    d = np.hypot(x + .5 - f.w / 2, y + .5 - f.h / 2) / (f.w / 2)
    f.t[:] = np.select([d > .84, d > .7], [6, 1], 4)
    ink(f, f.w // 2 - 2, f.h // 2 - 2, 2, 2, BRASS, 6)
    ink(f, f.w // 2 + 1, f.h // 2 + 1, 1, 1, DARK, 0)


def crate(f, n):
    """Pressed steel stillage: flutes, a stencil, rust along the foot."""
    f.bevel()
    if f.h > 8 and f.w > 12:
        for x in range(2, f.w - 2, 3):
            f.set(x, 2, 1, f.h - 4, 1.8)
            f.set(x + 1, 2, 1, f.h - 4, 5.2)
        frame(f, f.w // 2 - 5, 3, 10, 7, CREAM, 4.4)
        text(f, f.w // 2 - 3, 4, "02", DARK, 1)
    for _ in range(f.w // 3):
        x = f.rng.integers(0, f.w)
        high = f.rng.integers(1, 4)
        f.rgb[-high:, x] = np.array((124, 76, 46.)) * (.8 + .3 * f.rng.random())


def stamping_press():
    m = Mesh()
    y, z = SHAFT
    # cheeks: foot, spine, head
    for x in (-1.25, .85):
        m.box(B, (x, 1, .3), (x + .4, 1.75, 4.1), GREEN, foot)
        m.box(B, (x, 1.75, 2.4), (x + .4, 3.7, 4.1), GREEN, spine)
        m.box(B, (x, 3.7, .4), (x + .4, 6.1, 4.1), GREEN, head)
        m.box(B, (x - .05, 1.75, 2.3), (x + .45, 1.95, 4.15), GREEN, flat)
        m.box(B, (x - .05, 3.55, .35), (x + .45, 3.72, 4.15), GREEN, flat)
        m.box(B, (x - .04, 6.1, .35), (x + .44, 6.22, 4.14), GREEN, flat)
        for h in (2.35, 2.8, 3.25):
            cyl(m, B, (x - .03, h, 3.25), (x + .43, h, 3.25), .13, DARK, hub, 12, hub)
        cyl(m, B, (x - .1, y, z), (x + .5, y, z), .36, IRON, collar, 16, hub)
        for h in (4.1, 5.85):
            for q in (.65, 2.2, 3.8):
                cyl(m, B, (x - .03, h, q), (x + .43, h, q), .06, STEEL, flat, 6, flat)
    m.box(B, (-.85, 1, 2.45), (.85, 3.71, 4.0), GREEN, vent)
    m.box(B, (-.85, 3.69, 2.2), (.85, 6.09, 4.0), GREEN, yoke)
    m.box(B, (-.7, 6.08, 2.1), (.7, 6.2, 3.7), DARK, tread)
    m.box(B, (-1.27, 5.72, .36), (1.27, 6.06, .6), GREEN, plate)
    m.box(B, (-.5, 5.78, .32), (.5, 6.0, .36), BRASS, flat)
    # crank: two webs, pin, shaft
    for a, b in ((-1.5, -.32), (.32, 1.95)):
        cyl(m, "crank", (a, 0, 0), (b, 0, 0), .17, STEEL, flat, 14, hub)
    for x in (-.33, .21):
        cyl(m, "crank", (x, .06, 0), (x + .12, .06, 0), .44, IRON, collar, 18, hub)
        m.box("crank", (x + .01, -.62, -.24), (x + .11, -.2, .24), IRON, plate)
    cyl(m, "crank", (-.22, THROW, 0), (.22, THROW, 0), .13, STEEL, flat, 12, flat)
    cyl(m, "rod", (-.17, 0, 0), (.17, 0, 0), .24, BRASS, collar, 16, hub)
    bar(m, "rod", (0, -.2, 0), (0, -ROD + .12, 0), BACK, .24, .2, STEEL, plate)
    cyl(m, "rod", (-.14, -ROD, 0), (.14, -ROD, 0), .16, STEEL, collar, 12, hub)
    # slide at the top, its guides
    r, low = "ram", 3.08
    m.box(r, (-.735, low, .65), (.735, low + .85, 1.85), ORANGE, slide)
    for x in (-.3, .16):
        m.box(r, (x, low + .85, z - .18), (x + .14, y + THROW - ROD + .12, z + .18), ORANGE, plate)
    cyl(m, r, (-.33, y + THROW - ROD, z), (.33, y + THROW - ROD, z), .07, STEEL, flat, 10, hub)
    m.box(r, (-.66, low - .22, .66), (.66, low, 1.84), SLATE, holder)
    m.box(r, (-.6, low - .34, DIE_Z - .4), (.6, low - .22, DIE_Z + .4), STEEL, ribs)
    for x in (-.85, .745):
        m.box(B, (x, 2.95, .7), (x + .105, 4.6, 1.8), BRASS, gib)
    # table, die, pins
    m.box(B, (-1.35, 1.75, .2), (1.35, 1.95, 2.3), STEEL, bolster)
    m.box(B, (-.7, 1.95, .7), (.62, 2.11, 1.8), SLATE, holder)
    m.box("sheet", (-.66, 2.11, DIE_Z - .42), (.62, 2.19, DIE_Z + .42), STEEL, flat)
    for x in (-.55, .55):
        for q in (.76, 1.74):
            cyl(m, B, (x, 2.1, q), (x, 2.96, q), .045, BRASS, flat, 8, flat)
            cyl(m, r, (x, low - .3, q), (x, low - .22, q), .075, IRON, collar, 10, flat)
    # flywheel, motor; belt: drive_belts.py
    cyl(m, "flywheel", (1.78, 0, 0), (2.12, 0, 0), 1.5, IRON, flat, 32, wheel(6, .2, .8, np.array((50, 54, 60.))))
    cyl(m, "flywheel", (1.72, 0, 0), (2.2, 0, 0), .24, BRASS, collar, 14, hub)
    m.box(B, (1.25, 4.2, 3.0), (2.0, 4.32, 4.0), GREEN, plate)
    beam(m, B, (1.25, 3.75, 3.5), (1.85, 4.2, 3.5), BACK, .1, .5, GREEN)
    cyl(m, B, (1.27, 4.68, 3.5), (1.78, 4.68, 3.5), .33, SLATE, ribs, 14, mouth)
    m.box(B, (1.35, 4.32, 3.3), (1.7, 4.42, 3.7), DARK, flat)
    cyl(m, "pulley", (1.78, 0, 0), (2.08, 0, 0), .16, STEEL, collar, 12, hub)
    # blanks roll in
    m.box(B, (.72, 1.97, .8), (3.5, 2.06, 1.7), SLATE, brushed)
    for q in (.74, 1.7):
        m.box("sheet", (.72, 1.96, q), (3.49, 2.17, q + .06), YELLOW, flat)
    for x in (1.7,):
        for q in (.8, 1.58):
            m.box(B, (x, 1, q), (x + .12, 1.97, q + .12), GREEN, flat)
    for k in range(ROLLERS):
        cyl(m, f"roller{k}", (0, 0, .79), (0, 0, 1.71), .054, STEEL, strand, 8, flat)
    feeder(m)
    shoe(m)
    # chute into the crate
    m.box(B, (-1.36, 1.95, .8), (-.7, 2.185, 1.7), STEEL, scuffed)
    a, b = np.array((-1.34, 2.175, DIE_Z)), np.array((-3.5, .95, DIE_Z))
    slope = np.cross(b - a, BACK)
    beam(m, B, a, b, slope if slope[1] > 0 else -slope, .92, .02, STEEL, scuffed)
    for q in (.76, 1.74):
        beam(m, B, (a[0], a[1] + .05, q), (b[0], b[1] + .05, q), BACK, .17, .05, ORANGE)
        m.box(B, (-2.75, 0, q - .03), (-2.67, 1.4, q + .03), DARK, flat)
    m.box(B, (-2.74, .5, .76), (-2.68, .58, 1.74), DARK, flat)
    curb(m, B, (-4.3, 0, .65), (-3.3, .8, 1.85), OLIVE, crate, .04)
    m.box(B, (-4.26, .4, .69), (-3.34, .5, 1.81), DARK, flat)
    # sheet metal waiting
    for x in (3.0, 3.8):
        m.box(B, (x, 0, -.6), (x + .2, .14, .4), WOOD, plate)
    for k in range(9):
        m.box("sheet", (2.9 + .012 * (k % 3), .14 + k * .05, -.55), (4.1 + .012 * (k % 3), .19 + k * .05, .37), SHEET, strips)
    # treadle, oilers, lamp
    m.box(B, (-.34, 1, -.42), (.34, 1.04, .32), DARK, tread)
    m.box(B, (-.3, 1.04, .3), (.3, 1.5, .7), GREEN, plate)
    for x in (-.3, .24):
        m.box(B, (x, 1.04, -.2), (x + .06, 1.2, -.08), DARK, flat)
    cyl(m, B, (-.29, 1.14, -.14), (.29, 1.14, -.14), .022, STEEL, flat, 8, flat)
    m.box(B, (-.22, .015, -.24), (.22, .045, .2), ORANGE, ribs, pitch(-.16), (0, 1.13, -.14))
    beam(m, B, (0, 1.17, .02), (0, 1.3, .32), UP, .05, .03, STEEL)
    beam(m, B, (0, 1.48, .5), (0, 1.77, .5), BACK, .06, .06, STEEL)
    for x, inner in ((-1.05, -.82), (1.05, .82)):
        cyl(m, B, (x, 6.22, z), (x, 6.42, z), .07, BRASS, collar, 8, hub)
        tube(m, B, [(x, 6.3, z), (x * .72, 6.3, .8), (x * .72, 5.0, .55), (inner, 4.5, .72)], .018)
    tube(m, B, [(-1.25, 3.9, .7), (-1.55, 3.75, .1), (-1.0, 3.3, .1)], .028)
    m.prism(B, [(.15, 3.1), (.06, 3.28)], GREEN, flat, 12, hub, at=(-1.0, 0, .1))
    m.prism("dark", [(.13, 3.092), (.13, 3.1)], DARK, dull(LAMP), 12, at=(-1.0, 0, .1))
    m.prism("lit", [(.131, 3.09), (.131, 3.099)], DARK, shine(LAMP), 12, at=(-1.0, 0, .1))
    for node, paint, h in (("dark", dull(LAMP), 3.093), ("lit", shine(LAMP), 3.091)):
        cyl(m, node, (-1.0, h + .003, .1), (-1.0, h, .1), .149, DARK, paint, 12, paint)
    # monitor stand
    m.box(B, (-3.3, 0, -.25), (-2.7, .07, .3), DARK, plate)
    m.box(B, (-3.06, .07, .02), (-2.94, 1.25, .14), STEEL, plate)
    m.box(B, (-3.09, .07, -.01), (-2.91, .2, .17), YELLOW, flat)
    tube(m, B, [(-3, .06, .2), (-2.8, .04, .5), (-2.5, .2, .6)], .025)
    return m, dict(crank=(0, *SHAFT), flywheel=(0, *SHAFT), rod=(0, y + THROW, z), pulley=(0, *MOTOR), pinion=(*PINION, .83)) | {
        f"roller{k}": (.8 + k * .235, 2.135, 0) for k in range(ROLLERS)}


# ---------------------------------------------------------------- precision mill

PIVOT = (0, 2.05, 1.5)
FIXTURES = [(x, z) for z in (-.2, .2) for x in (-.72, -.24, .24, .72)]
TOP = .06
WHEEL = (1.7, 3.05, 3.1)


def precision_mill():
    m = Mesh()
    # cabinet front: posts, sill, header
    m.box(B, (-3.5, 4.0, -.56), (3.5, 4.3, 4.5), DARK, plate)
    m.box(B, (-3.2, 4.3, .4), (-.8, 5.1, 3.2), SLATE, vent)
    m.box(B, (.2, 4.3, 1.4), (3.0, 4.7, 3.6), WHITE, plate)
    m.box(B, (-2.5, .92, -.56), (2.5, 1.06, -.5), ORANGE, flat)
    m.box(B, (-2.5, 1.06, -.5), (2.5, 1.14, -.3), DARK, flat)
    m.box(B, (-2.5, 3.86, -.5), (2.5, 4.0, -.2), DARK, flat)
    # room
    m.box(B, (-2.5, 1, 3.42), (2.5, 4, 3.5), WHITE, slab)
    m.box(B, (-2.5, 1, -.3), (2.5, 1.05, 3.42), SLATE, slots)
    swarf(m, B, -2.2, 2.2, -.1, 3.2, 1.05, 90, 8)
    for lo, hi in (((-2.0, 3.8, 0), (2.0, 4, .35)), ((-2.0, 3.8, 2.6), (2.0, 4, 2.95)), ((-2.5, 1.5, .1), (-2.44, 3.6, .3)), ((2.44, 1.5, .1), (2.5, 3.6, .3))):
        m.box("dark", lo, hi, DARK, dull(LAMP))
        m.box("lit", np.array(lo) - .002, np.array(hi) + .002, DARK, shine(LAMP))
    # cradle
    px, py, pz = PIVOT
    for x in (-1.62, 1.32):
        m.box(B, (x, 1.05, pz - .42), (x + .3, py + .28, pz + .42), SLATE, plate)
        cyl(m, B, (x - .04, py, pz), (x + .34, py, pz), .3, STEEL, collar, 14, hub)
    c = "cradle"
    m.box(c, (-1.3, -.3, -.46), (1.3, -.14, .46), STEEL, slots)
    for x in (-1.32, 1.2):
        m.box(c, (x, -.3, -.2), (x + .12, .16, .2), STEEL, plate)
    m.box(c, (-1.02, -.14, -.38), (1.02, -.08, .38), SLATE, slots)
    for x, z in FIXTURES:
        m.box(c, (x - .05, -.08, z - .05), (x + .05, .0, z + .05), ORANGE, plate)
        for s in (-1, 1):
            m.box(c, (x + s * .125 - .02, -.08, z - .035), (x + s * .125 + .02, .035, z + .035), ORANGE, flat)
    # gantry
    m.box(B, (-2.5, 3.4, 2.05), (2.5, 3.78, 2.5), SLATE, plate)
    m.box(B, (-2.5, 3.52, 2.0), (2.5, 3.6, 2.06), STEEL, flat)
    h = "head"
    m.box(h, (-.45, -.1, .1), (.45, .95, .75), WHITE, plate)
    m.box(h, (-.4, .5, .07), (.4, .62, .11), ORANGE, flat)
    m.box(h, (-.3, .05, -.22), (.3, .8, .12), WHITE, plate)
    q = "quill"
    cyl(m, q, (0, .3, 0), (0, 1.1, 0), .15, SLATE, flat, 12)
    cyl(m, q, (0, .14, 0), (0, .3, 0), .17, STEEL, collar, 12, flat)
    for s in (-1, 1):
        tube(m, q, [(s * .16, .3, -.05), (s * .19, .16, -.05), (s * .07, .05, -.02)], .012)
    cyl(m, "cutter", (0, .07, 0), (0, .16, 0), .06, BRASS, collar, 10, flat)
    cyl(m, "cutter", (0, 0, 0), (0, .09, 0), .014, STEEL, strand, 6, flat)
    tube(m, "jet", [(.065, .05, -.02), (.008, .004, 0)], .005)
    # tool wheel
    wx, wy, wz = WHEEL
    cyl(m, B, (wx, wy, wz), (wx, wy, 3.44), .12, DARK, collar, 10, flat)
    w = "wheel"
    cyl(m, w, (0, 0, -.1), (0, 0, .06), .55, DARK, plate, 18, hub)
    for k in range(12):
        a = k * np.pi / 6
        p = np.array((np.cos(a), np.sin(a), 0)) * .5
        cyl(m, w, p + (0, 0, -.1), p + (0, 0, -.2), .06, ORANGE if k % 3 == 0 else STEEL, flat, 8, flat)
        cyl(m, w, p + (0, 0, -.2), p + (0, 0, -.4), .025, BRASS if k % 2 else STEEL, strand, 6, flat)
    # door: a fixed pane, a sliding one
    for node, x0, z in ((B, -2.5, -.42), ("door", 0, -.52)):
        frame = SLATE if node == B else ORANGE
        x1 = x0 + 2.5
        for lo, hi in (((x0, 1.14), (x1, 1.3)), ((x0, 3.7), (x1, 3.86)), ((x0, 1.3), (x0 + .15, 3.7)), ((x1 - .15, 1.3), (x1, 3.7))):
            m.box(node, (*lo, z - .06), (*hi, z), frame, plate)
        m.face(node, 2.2, 2.4, STEEL, pane, [(x1 - .15, 1.3, z - .03), (x0 + .15, 1.3, z - .03), (x0 + .15, 3.7, z - .03), (x1 - .15, 3.7, z - .03)], (0, 0, -1.), True)
    for y in (1.07, 3.855):
        m.box(B, (-2.5, y, -.61), (2.5, y + .075, -.5), DARK, flat)
    m.box("door", (.0, 2.0, -.66), (.08, 3.0, -.58), DARK, flat)
    # stack light
    m.prism(B, [(.06, 4.3), (.06, 4.6), (.11, 4.62)], DARK, flat, 8, at=(3.1, 0, -.1))
    for k, (name, rgb) in enumerate((("green", (90, 230, 120)), ("amber", (250, 190, 60)), ("red", (230, 60, 50)))):
        y = 4.62 + k * .2
        m.prism(B, [(.11, y), (.11, y + .2)], DARK, dull(rgb), 10, flat, at=(3.1, 0, -.1))
        m.prism(name, [(.114, y), (.114, y + .2005)], DARK, shine(rgb), 10, flat, at=(3.1, 0, -.1))
    # chips: up the conveyor into the bin
    bar(m, B, (3.4, .5, 2), (4.0, 1.3, 2), UP, .8, .3, SLATE, ribs)
    m.box(B, (3.75, 1.05, 1.55), (4.3, 1.6, 2.45), DARK, plate)
    tub(m, B, (3.55, 0, 1.4), (4.5, .85, 2.6), YELLOW, hazard, .04)
    m.box(B, (3.6, .6, 1.45), (4.45, .7, 2.55), STEEL, flat)
    swarf(m, B, 3.7, 4.35, 1.55, 2.45, .7, 110, 9)
    # monitor's arm
    m.box(B, (-3.62, 1.35, .3), (-3.5, 1.85, .7), DARK, plate)
    bar(m, B, (-3.56, 1.6, .5), (-4.0, 1.6, .28), UP, .1, .12, YELLOW, plate)
    cyl(m, B, (-4.0, 1.5, .28), (-4.0, 1.7, .28), .07, DARK, collar, 10, hub)
    return m, dict(cradle=PIVOT, wheel=WHEEL)


# ---------------------------------------------------------------- gun table

STATIONS = (2.2, .3, -1.6)
LANE, GUN_Y = .15, 1.5
ARMS = [(x + s * .62, 1.04, .98) for x in STATIONS for s in (1, -1)]
UPPER, FORE, HAND, SHOULDER = .5, .46, .2, .2


def arm(m, k):
    base, upper, fore, hand = (f"arm{k}_{part}" for part in ("base", "upper", "fore", "hand"))
    m.prism(base, [(.14, 0), (.14, .06), (.1, .09), (.085, SHOULDER)], DARK, collar, 10, flat)
    cyl(m, base, (-.1, SHOULDER, 0), (.1, SHOULDER, 0), .09, STEEL, flat, 10, hub)
    m.box(upper, (-.06, 0, -.055), (.06, UPPER, .055), ORANGE, plate)
    m.box(upper, (-.015, .08, .055), (.015, UPPER, .085), DARK, flat)
    cyl(m, upper, (-.085, UPPER, 0), (.085, UPPER, 0), .07, STEEL, flat, 10, hub)
    m.box(fore, (-.045, 0, -.045), (.045, FORE, .045), ORANGE, plate)
    cyl(m, fore, (-.06, FORE, 0), (.06, FORE, 0), .05, STEEL, flat, 10, hub)
    m.box(hand, (-.025, .05, -.025), (.025, HAND, .025), DARK, plate)
    for s in (-1, 1):
        m.box(hand, (-.02, 0, s * .03 - .006), (.02, .06, s * .03 + .006), STEEL, flat)


def gun_table():
    m = Mesh()
    m.box(B, (-2.5, 1, -.5), (3.5, 1.04, 1.5), DARK, plate)
    m.box(B, (-2.5, .96, -.53), (3.5, 1.04, -.5), ORANGE, flat)
    m.box(B, (-2.46, 1.04, LANE - .24), (3.46, 1.07, LANE + .24), STEEL, ribs)
    for z in (LANE - .3, LANE + .24):
        m.box(B, (-2.46, 1.04, z), (3.46, 1.1, z + .06), YELLOW, flat)
    for k in range(3):
        p = f"pallet{k}"
        m.box(p, (-.5, 1.07, LANE - .17), (.5, 1.13, LANE + .17), DARK, plate)
        for x in (-.42, -.13, .13, .42):
            m.box(p, (x - .02, 1.13, LANE - .045), (x + .02, GUN_Y - .06, LANE + .045), ORANGE, plate)
            for z in (LANE - .045, LANE + .035):
                m.box(p, (x - .02, GUN_Y - .06, z), (x + .02, GUN_Y + .012, z + .01), STEEL, flat)
    for k, (x, y, z) in enumerate(ARMS):
        arm(m, k)
    # gun wall, lamp bar, cameras
    m.box(B, (-2.3, 1.6, 1.44), (3.3, 2.94, 1.5), DARK, plate)
    m.box(B, (-2.5, 2.7, .0), (3.5, 2.84, .4), DARK, plate)
    for x in (-2.48, 3.36):
        m.box(B, (x, 1.04, 1.36), (x + .12, 2.84, 1.48), SLATE, plate)
        m.box(B, (x, 2.7, .3), (x + .12, 2.84, 1.48), SLATE, plate)
    m.box("dark", (-2.3, 2.67, .1), (3.3, 2.7, .3), DARK, dull(LAMP))
    m.box("lit", (-2.302, 2.668, .098), (3.302, 2.7, .302), DARK, shine(LAMP))
    for x in STATIONS:
        m.box(B, (x - .16, 2.46, LANE - .1), (x + .16, 2.7, LANE + .12), WHITE, plate)
        m.box("lit", (x - .05, 2.42, LANE - .04), (x + .05, 2.46, LANE + .06), DARK, shine((120, 200, 255)))
    for k in range(16):
        x = 3.12 - k * .35
        tub(m, B, (x, 1.04, -.44), (x + .28, 1.12, -.2), OLIVE, plate, .012)
        for q in range(8):
            cyl(m, B, (x + .035 + q * .03, 1.0625, -.4), (x + .035 + q * .03, 1.0625, -.24), .011, (STEEL, BRASS, DARK)[k % 3], flat, 6, flat)
    # console under the monitor
    m.box(B, (-3.46, 1, -.3), (-2.54, 1.06, .9), DARK, plate)
    m.box(B, (-3.4, 1.06, .3), (-2.6, 1.16, .8), SLATE, vent)
    m.box(B, (-3.06, 1.06, .1), (-2.94, 1.5, .2), STEEL, plate)
    return m, {f"arm{k}_base": p for k, p in enumerate(ARMS)}


# ---------------------------------------------------------------- ammo press

TRAYS, TRAY_Z = (2.3, .05, -2.2), .62
WIDE, DEEP, POCKET = .95, .74, 1.3


RAM, SEATER = 1.9, 1.9
SHUT = .575  # longest stroke of ram and seater: 7.65x17
COIL, ROLL = (1.62, 2.12), (1.352, 1.5)
HOSE, HOSES = ((.05, 2.95, .62), (.05, 2.42, .62)), 10


def grains(colours, glass=None):
    def draw(face, n):
        face.rgb[:] = np.array(colours) + np.random.default_rng(5).integers(-26, 26, (face.h, face.w, 1))
        if glass:
            face.rgb[:max(1, face.h // 4)] = glass
    return draw


def ammo_press():
    m = Mesh()
    z, (a, b, c), wide, deep = TRAY_Z, TRAYS, WIDE + .05, DEEP + .05
    m.box(B, (-3.4, .985, z - .85), (3.45, 1.02, z + .85), DARK, slots)
    for k, x in enumerate(TRAYS):
        if k == 1:
            m.box(B, (x - wide, 1.0, z - deep), (x + wide, 1.12, z + deep), DARK, plate)
            continue
        m.box(B, (x - wide, 1.0, z - deep), (x + wide, 1.024, z + deep), DARK, shaft)
        for s in (-1, 1):
            m.box(B, (x - wide - .04, 1.0, z + s * (deep + .02) - .02), (x + wide + .04, 1.1, z + s * (deep + .02) + .02), YELLOW, hazard)
            m.box(B, (x + s * (wide + .02) - .02, 1.0, z - deep), (x + s * (wide + .02) + .02, 1.1, z + deep), YELLOW, hazard)
        m.box(f"lift{k}", (x - wide + .01, 1.04, z - deep + .01), (x + wide - .01, 1.12, z + deep - .01), STEEL, slots)
        cyl(m, f"lift{k}", (x, .6, z), (x, 1.04, z), .16, STEEL, flat, 10)
    for x in ((a + b) / 2, (b + c) / 2):
        for q in (z - .5, z, z + .42):
            m.box(B, (x - .08, 1.0, q), (x + .08, 1.12, q + .08), STEEL, flat)
    for k in range(3):
        t = f"tray{k}"
        m.box(t, (-WIDE, 1.12, -DEEP), (WIDE, POCKET, DEEP), SLATE, flat)
        for s in (-1, 1):
            m.box(t, (-WIDE - .03, 1.14, s * DEEP - .03), (WIDE + .03, POCKET + .05, s * DEEP + .03), ORANGE, flat)
            m.box(t, (s * WIDE - .03, 1.14, -DEEP), (s * WIDE + .03, POCKET + .05, DEEP), ORANGE, flat)
    # forming press
    r, under = "ram", 2.6
    for x in (a - 1.09, a + 1.09):
        for q in (z - .99, z + .99):
            cyl(m, B, (x, 1, q), (x, under + .02, q), .08, STEEL, flat, 10, flat)
            cyl(m, B, (x, 1, q), (x, 1.12, q), .13, DARK, collar, 10, flat)
            cyl(m, B, (x, under + .5, q), (x, under + .58, q), .11, STEEL, collar, 6, flat)
            cyl(m, r, (x, RAM + .06, q), (x, RAM + .36, q), .13, BRASS, collar, 10, flat)
    m.box(B, (a - 1.18, under, z - 1.1), (a + 1.18, under + .5, z + 1.1), BLUE, plate)
    m.box(B, (a - 1.2, under + .05, z - 1.12), (a + 1.2, under + .15, z + 1.12), YELLOW, stripes)
    cylinder(m, r, (a, z), .2, .32, RAM + .3, under, under + .5)
    m.box(r, (a - 1.12, RAM + .1, z - 1.02), (a + 1.12, RAM + .3, z + 1.02), ORANGE, plate)
    m.box(r, (a - .9, RAM, z - .7), (a + .9, RAM + .1, z + .7), STEEL, ribs)
    # brass strip off the coil
    y, q = COIL
    cyl(m, "coil", (-.78, 0, 0), (.78, 0, 0), .36, BRASS, ribs, 18, rings)
    cyl(m, "coil", (-1.0, 0, 0), (1.0, 0, 0), .06, STEEL, flat, 8, flat)
    for x in (a - 1.02, a + .92):
        m.box(B, (x, 1, q - .2), (x + .1, y + .1, q + .2), DARK, plate)
    for x in (a - .92, a + .84):
        m.box(B, (x, 1, ROLL[1] - .05), (x + .08, ROLL[0] - .02, ROLL[1] + .05), DARK, flat)
    cyl(m, B, (a - .85, ROLL[0] - .053, ROLL[1]), (a + .85, ROLL[0] - .053, ROLL[1]), .05, STEEL, flat, 10, flat)
    d = np.array((q - ROLL[1], y - ROLL[0] - .003))
    far = np.hypot(*d)
    turn = np.arctan2(d[1], d[0]) - np.arcsin(.36 / far)
    long = np.sqrt(far ** 2 - .36 ** 2)
    beam(m, B, (a, ROLL[0] + .003 + long * np.sin(turn), ROLL[1] + long * np.cos(turn)), (a, ROLL[0] + .003, ROLL[1]), UP, 1.56, .006, BRASS)
    m.box("strip", (-.78, 0, -1), (.78, .006, 0), BRASS, flat)
    # filling bridge
    for q in (z - .97, z + .87):
        for x in (b - .98, b + .86):
            m.box(B, (x, 1, q), (x + .12, 1.9, q + .1), SLATE, plate)
        m.box(B, (b - 1.0, 1.9, q - .02), (b + 1.0, 2.02, q + .12), YELLOW, plate)
    g = "gantry"
    m.box(g, (-.1, 2.04, z - .9), (.1, 2.2, z + .9), SLATE, plate)
    for q in (z - 1.0, z + .85):
        m.box(g, (-.13, 2.022, q), (.13, 2.26, q + .15), ORANGE, plate)
    f = "filler"
    m.box(f, (-.15, 1.85, -.15), (.15, 2.36, .15), WHITE, plate)
    m.box(f, (-.16, 2.24, -.16), (.16, 2.3, .16), ORANGE, flat)
    cyl(m, f, (0, 2.36, 0), (0, HOSE[1][1], 0), .05, BRASS, collar, 8, flat)
    cyl(m, f, (0, 1.78, 0), (0, 1.86, 0), .055, BRASS, collar, 10, flat)
    cyl(m, "nozzle", (0, POCKET + .01, 0), (0, 1.95, 0), .01, STEEL, flat, 8, flat)
    at = (b + .1, 0, 2.05)
    m.box(B, (at[0] - .5, 1, 1.62), (at[0] + .5, 1.42, 2.46), SLATE, vent)
    m.prism(B, [(.14, 1.41), (.36, 1.85), (.38, 1.92), (.34, 1.921)], STEEL, flat, 14, at=at)
    m.prism(B, [(.35, 1.92), (.35, 2.85)], STEEL, grains((92, 96, 84), (150, 178, 184)), 14, at=at)
    m.prism(B, [(.34, 2.84), (.4, 2.85), (.4, 2.96), (.18, 3.08)], ORANGE, collar, 14, hub, at=at)
    top, end = np.array((at[0], 3.3, at[2])), np.array(HOSE[0])
    cyl(m, B, (at[0], 3.07, at[2]), top, .06, STEEL, flat, 10, flat)
    out = np.array((end[0], 3.3, end[2]))
    cyl(m, B, top, out, .05, STEEL, flat, 10, flat)
    beam(m, B, (at[0], 3.02, at[2] - .3), top + (out - top) * .55 - UP * .03, UP, .05, .04, DARK)
    for p in (top, out):
        m.box(B, p - .07, p + .07, IRON, plate)
    cyl(m, B, end, out, .045, BRASS, collar, 8, flat)
    seg = (HOSE[0][1] - HOSE[1][1]) / HOSES
    for k in range(HOSES):
        m.box(f"hose{k}", (-.03, 0, -.03), (.03, seg, .03), DARK, strand)
    # bullet press
    s, under = "seater", 2.6
    for x in (c - 1.0, c + 1.0):
        for q in (z - .95, z + .95):
            m.box(B, (x - .06, 1, q - .06), (x + .06, under + .01, q + .06), BLUE, plate)
            m.box(B, (x - .09, 1, q - .09), (x + .09, 1.05, q + .09), DARK, flat)
            for w in (-1, 1):
                m.box(s, (x + w * .08 - .02, SEATER + .05, q - .08), (x + w * .08 + .02, SEATER + .27, q + .08), BRASS, flat)
            m.box(s, (min(x, c + np.sign(x - c) * .85), SEATER + .1, q - np.sign(q - z) * .1 - .04), (max(x, c + np.sign(x - c) * .85), SEATER + .2, q - np.sign(q - z) * .1 + .04), COPPER, flat)
    m.box(B, (c - 1.09, under, z - 1.04), (c + 1.09, under + .14, z + 1.04), DARK, plate)
    for x in (c - .5, c + .5):
        cylinder(m, s, (x, z), .08, .15, SEATER + .22, under, under + .14)
    m.box(s, (c - .88, SEATER, z - .68), (c + .88, SEATER + .08, z + .68), STEEL, ribs)
    m.box(s, (c - .92, SEATER + .08, z - .9), (c + .92, SEATER + .22, z + .9), COPPER, plate)
    m.box(s, (c - .94, SEATER + .12, z - .82), (c + .94, SEATER + .17, z + .82), YELLOW, flat)
    # bullets: hopper, chute, trough on the plate
    at, metal = (c, 0, 2.12), grains((186, 108, 70))
    m.box(B, (c - .2, 1, 1.94), (c + .2, 1.1, 2.3), DARK, plate)
    m.box(B, (c - .1, 1.1, 2.02), (c + .1, 2.5, 2.22), SLATE, plate)
    m.prism(B, [(.13, 2.4), (.33, 2.8), (.33, 3.2), (.29, 3.2)], COPPER, plate, 12, at=at)
    lining(m, B, [(.29, 3.04), (.29, 3.2)], COPPER, plate, 12, at)
    m.prism(B, [(.28, 3.03), (.29, 3.05)], COPPER, metal, 12, metal, at=at)
    p, q = np.array((c, 2.5, 1.98)), np.array((c, 2.27, 1.3))
    beam(m, B, p, q, UP, .24, .02, STEEL)
    beam(m, B, p + (0, .02, 0), q + (0, .02, 0), UP, .18, .02, COPPER, metal)
    for x in (-.12, .12):
        beam(m, B, p + (x, .03, 0), q + (x, .03, 0), UP, .02, .1, DARK)
    beam(m, B, (c, under + .02, 1.5), (c, 2.33, 1.5), BACK, .3, .03, DARK)
    curb(m, s, (c - .2, SEATER + .22, 1.12), (c + .2, SEATER + .31, 1.4), YELLOW, flat, .02)
    m.box(s, (c - .18, SEATER + .22, 1.14), (c + .18, SEATER + .28, 1.38), COPPER, metal)
    # crates at the outlet, monitor's foot
    m.box(B, (-4.46, 1, 1.6), (-3.55, 1.06, 2.46), DARK, plate)
    m.box(B, (-4.42, 1.06, 1.64), (-3.6, 1.5, 2.42), OLIVE, plate)
    m.box(B, (-4.2, 1.18, 1.62), (-3.82, 1.36, 1.64), YELLOW, flat)
    m.box(B, (-4.25, 1, -.2), (-3.75, 1.07, .3), DARK, plate)
    m.box(B, (-4.06, 1.07, .1), (-3.94, 1.5, .2), STEEL, plate)
    places = {f"tray{k}": (x, 0, z) for k, x in enumerate(TRAYS)}
    places |= {f"hose{k}": np.array(HOSE[1]) + UP * seg * k for k in range(HOSES)}
    places |= dict(coil=(a, *COIL), gantry=(b, 0, 0), filler=(b, 0, z), nozzle=(b, 0, z), strip=(a, *ROLL))
    return m, places


def shaft(f, n):
    if n[1] > .5:
        f.rgb[:] = (9, 10, 12)


def cylinder(m, node, at, r, barrel, foot, under, top):
    """Rod from foot; under .. top = beam the barrel stands on."""
    (x, z), reach = at, under + .15 + SHUT
    cyl(m, node, (x, foot - .01, z), (x, reach, z), r, WHITE, flat, 14, flat)
    cyl(m, node, (x, foot, z), (x, foot + .05, z), r * 1.35, DARK, collar, 14, flat)
    cyl(m, B, (x, under - .06, z), (x, under + .01, z), r * 1.3, DARK, collar, 14, flat)
    cyl(m, B, (x, top - .01, z), (x, reach + .08, z), barrel, SLATE, ribs, 14)
    cyl(m, B, (x, reach + .08, z), (x, reach + .18, z), barrel * 1.12, IRON, collar, 14, hub)


BUILT = dict(stamping_press=(stamping_press, 16, "MASK"), precision_mill=(precision_mill, 16, "BLEND"), gun_table=(gun_table, 32, "MASK"),
             ammo_press=(ammo_press, 32, "MASK"))

if __name__ == "__main__":
    for name in sys.argv[1:] or BUILT:
        make, px, see = BUILT[name]
        # Paint density is read while the faces are made.
        for tool in (research_lab_model, seismic_station_model):
            tool.PX = px
        mesh, places = make()
        settle(mesh, [n for n in (B, "dark", "lit", "green", "amber", "red", "sheet", "hopper") if n not in places])
        page = write(mesh, name, {}, {k: list(map(float, p)) for k, p in places.items()}, (0, 0, 0), {}, see)
        print(name, page.size, sum(len(f[2]) - 2 for f in mesh.faces), "tris", sorted({f[0] for f in mesh.faces}))

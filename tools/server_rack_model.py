"""server_rack.glb (cabinet), server_rack_shelves.glb, server_rack_cards.glb, block + item textures of the server rack.
Origin = foot of the controller (front row, middle, top), front -Z. Art x runs to the viewer's right = -X, 16 px a block.

Usage: server_rack_model.py"""
import os

import numpy as np
from PIL import Image

from assembly_line_models import ASSETS
from research_lab_model import Mesh, write

PX = 16
TIERS = {"lv": (150, 156, 162), "mv": (196, 120, 62), "hv": (222, 196, 70), "ev": (150, 92, 196), "iv": (74, 110, 214)}
BOARD = {"mv": (30, 92, 58), "hv": (30, 92, 58), "ev": (28, 58, 120), "iv": (26, 40, 84)}
FAN = {"lv": "steel", "mv": "aluminium", "hv": "stainless", "ev": "titanium", "iv": "steel"}
CARDS = [(k, t) for k, tiers in (("cpu", "mv hv ev iv"), ("ram", "mv hv ev iv"), ("fan", "mv hv ev iv"), ("ai", "ev iv")) for t in tiers.split()]
FRAME, STEEL, HOUSING, SLOT = (52, 57, 64), (74, 80, 88), (58, 64, 71), (30, 33, 38)
GREEN, BLUE, WHITE = (90, 245, 140), (90, 190, 255), (200, 210, 216)
LEFT, TOP, FRONT = 1.5, 1.0, -0.5
SHELF_Y, SHELF_PITCH, SHELF_H, SHELF_D, FLOOR = 13, 8, 7, 30, 2
rng = np.random.default_rng(4)


class Art:
    def __init__(self, w, h, rgb=(0, 0, 0)):
        self.rgb, self.glow = np.zeros((h, w, 3)), np.zeros((h, w))
        self.rgb[:] = rgb

    def rect(self, x, y, w, h, rgb, glow=0):
        if w > 0 and h > 0:
            self.rgb[y:y + h, x:x + w], self.glow[y:y + h, x:x + w] = rgb, glow
        return self

    def bevel(self, x, y, w, h, rgb, sunk=False):
        light, dark = np.clip(np.array(rgb) * 1.35 + 8, 0, 255), np.array(rgb) * 0.6
        if sunk:
            light, dark = dark, light
        return self.rect(x, y, w, h, dark).rect(x, y, w - 1, h - 1, light).rect(x + 1, y + 1, w - 2, h - 2, rgb)

    def noise(self, a):
        self.rgb = np.clip(self.rgb + rng.integers(-a, a + 1, self.glow.shape)[..., None], 0, 255)
        return self

    def crop(self, x, y, w, h):
        out = Art(w, h)
        out.rgb, out.glow = self.rgb[y:y + h, x:x + w].copy(), self.glow[y:y + h, x:x + w].copy()
        return out

    def paint(self, f, n):
        assert self.glow.shape == (f.h, f.w), (self.glow.shape, f.h, f.w)
        f.rgb[:], f.glow[:] = self.rgb, self.glow

    def save(self, path, alpha=None):
        a = np.full(self.glow.shape, 255.) if alpha is None else alpha
        path = os.path.join(ASSETS, "textures", path)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        Image.fromarray(np.dstack([self.rgb, a]).round().astype(np.uint8)).save(path)


def quad(m, node, art, bl, br, tr, tl):
    n = np.cross(np.subtract(br, bl), np.subtract(tl, bl))
    h, w = art.glow.shape
    m.face(node, w / PX, h / PX, STEEL_RAMP, art.paint, [bl, br, tr, tl], n / np.linalg.norm(n))


STEEL_RAMP = np.zeros((8, 3))


def front(m, node, art, x, y, z=FRONT):
    """art's top left corner at pixel x, y of the rack's 48 x 48 front"""
    h, w = art.glow.shape
    p = lambda i, j: (LEFT - (x + i) / PX, TOP - (y + j) / PX, z)
    quad(m, node, art, p(0, h), p(w, h), p(w, 0), p(0, 0))


def box(m, node, x, y, w, d, low, high, sides, top=None, under=None, back=True):
    """Seen from above, y towards the viewer; heights in px"""
    # clear of the shelf's wall
    p = lambda i, j, k: (-max(i, .55) / PX, k / PX, -j / PX)
    h = high - low
    a, b, c, e = x, x + w, y, y + d
    if top is not None:
        quad(m, node, top, p(a, e, high), p(b, e, high), p(b, c, high), p(a, c, high))
    if under is not None:
        quad(m, node, under, p(a, c, low), p(b, c, low), p(b, e, low), p(a, e, low))
    quad(m, node, sides(w, h), p(a, e, low), p(b, e, low), p(b, e, high), p(a, e, high))
    quad(m, node, sides(d, h), p(a, c, low), p(a, e, low), p(a, e, high), p(a, c, high))
    quad(m, node, sides(d, h), p(b, e, low), p(b, c, low), p(b, c, high), p(b, e, high))
    if back:
        quad(m, node, sides(w, h), p(b, c, low), p(a, c, low), p(a, c, high), p(b, c, high))


def finned(rgb):
    def make(w, h):
        art = Art(w, h, rgb)
        art.rgb[:, ::2] *= 0.7
        return art
    return make


# ---------------------------------------------------------------- fans


def stock(tier):
    """Blades only: the disc stays with the housing."""
    a = np.asarray(Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), f"server_rack_fans/{FAN[tier]}_fan.png")).convert("RGBA"), float)[:16].copy()
    rgb, blade = a[..., :3], a[..., 3] > 0
    y, x = np.mgrid[0:16, 0:16]
    rim = np.hypot(x - 7.5, y - 7.5) > 6.2
    blade &= (rgb.max(2) > 50) | ((np.ptp(rgb, 2) > 12) & (rgb.max(2) > 30))
    blade &= ~(rim & (rgb.max(2) < 60))
    if tier == "iv":
        rgb = np.where(rgb.max(2, keepdims=True) > 30, rgb * (.5, .66, 1.18), rgb).clip(0, 255)
    for (j, i), k in {(7, 7): 1.2, (7, 8): 1, (8, 7): 1, (8, 8): .7}.items():
        rgb[j, i] = np.clip(np.array(TIERS[tier]) * k, 0, 255)
        blade[j, i] = True
    return rgb, blade


def rotor(m, node, tier):
    """Around its own axis, blades one px thick"""
    rgb, blade = stock(tier)
    for y in range(16):
        x = 0
        while x < 16:
            if not blade[y, x]:
                x += 1
                continue
            end = x
            while end < 16 and blade[y, end]:
                end += 1
            art = Art(end - x, 1)
            art.rgb[0] = rgb[y, x:end]
            p = lambda i, j: ((8 - i) / PX, 0, (8 - j) / PX)
            quad(m, node, art, p(x, y + 1), p(end, y + 1), p(end, y), p(x, y))
            x = end
    # hub down to the housing
    r, low, metal = 1.2 / PX, -1.1 / PX, Art(2, 1, np.array(TIERS[tier]) * .7)
    quad(m, node, metal, (-r, low, -r), (r, low, -r), (r, low, r), (-r, low, r))
    for a, b in (((-r, -r), (r, -r)), ((r, -r), (r, r)), ((r, r), (-r, r)), ((-r, r), (-r, -r))):
        quad(m, node, metal, (b[0], low, b[1]), (a[0], low, a[1]), (a[0], -.0002, a[1]), (b[0], -.0002, b[1]))


def disc(art, x, y, size=14):
    j, i = np.mgrid[0:size, 0:size]
    r = np.hypot(i - (size - 1) / 2, j - (size - 1) / 2)
    area = art.rgb[y:y + size, x:x + size]
    area[r < size / 2 + .1] = (42, 42, 42)
    area[r < size / 2 - .9] = (17, 17, 17)


# ---------------------------------------------------------------- cards, 15 x 28 px of board each


def dimm(art, x, y, h, rgb):
    art.rect(x, y, 1, h, rgb).rect(x, y, 1, 1, (222, 226, 228)).rect(x, y + h - 1, 1, 1, (222, 226, 228))


def board(tier):
    b = np.array(BOARD[tier])
    art = Art(15, 28, b)
    for _ in range(9):
        x = int(rng.integers(0, 11))
        art.rect(x, int(rng.integers(0, 28)), min(15 - x, int(rng.integers(2, 6))), 1, b * 1.35 + 10)
    return art.rect(14, 0, 1, 28, b * .7).noise(4)


def chips(art, y):
    for x in (1, 4, 7, 10):
        art.bevel(x, y, 2, 2, (34, 38, 43))
    for q in range(5):
        art.rect(1 + q * 2, y + 3, 1, 1, (196, 202, 206)).rect(1 + q * 2, y + 4, 1, 1, (70, 110, 170))


def card(m, kind, tier):
    node, art, raised, paint = f"{kind}_{tier}", board(tier), [], TIERS[tier]
    stick = ((66, 150, 96), (28, 78, 52)) if tier in ("mv", "hv") else ((66, 104, 214), (28, 40, 92))
    if kind == "cpu":
        for q in range(3):
            for x in (0, 11):
                dimm(art, x + q, 2, 17, stick[1 - q % 2])
        art.bevel(3, 3, 8, 15, (150, 156, 160))
        for y in range(5, 17, 2):
            art.rect(4, y, 6, 1, (74, 80, 86))
        art.bevel(3, 7, 8, 7, (176, 182, 186)).rect(6, 9, 2, 3, paint)
        for x, y in ((4, 8), (9, 8), (4, 12), (9, 12)):
            art.rect(x, y, 1, 1, (206, 150, 70))
        chips(art, 20)
        raised = [(3, 3, 8, 15, 4, (112, 118, 124)), (0, 2, 3, 17, 2, stick[1]), (11, 2, 3, 17, 2, stick[1])]
    elif kind == "ram":
        for q in range(12):
            dimm(art, 1 + q, 1, 22, stick[q % 2])
        art.rect(1, 11, 12, 1, np.array(BOARD[tier]) * .7)
        for q in range(4):
            art.rect(2 + q * 3, 25, 2, 1, BLUE, 1)
        raised = [(1, 1, 12, 22, 3, stick[1])]
    elif kind == "ai":
        for y in (0, 14):
            art.bevel(0, y, 14, 13, (188, 182, 168)).rect(1, y + 1, 12, 1, (214, 208, 194))
            for q in range(3, 11, 2):
                art.rect(1, y + q, 12, 1, (172, 166, 152))
            for x, j, w, h in ((4, 2, 6, 1), (3, 3, 1, 7), (10, 3, 1, 7), (4, 10, 6, 1)):
                art.rect(x, y + j, w, h, (28, 34, 42))
            art.rect(5, y + 4, 4, 4, paint, .5).rect(6, y + 5, 2, 2, np.clip(np.array(paint) * 1.5, 0, 255), 1)
            for q in range(1, 13, 2):
                art.rect(q, y + 12, 1, 1, (226, 140, 76))
            raised.append((0, y, 14, 13, 5, (168, 98, 54)))
    else:
        art.bevel(0, 0, 14, 28, (34, 38, 43))
        disc(art, 0, 0)
        disc(art, 0, 14)
        art.rect(0, 13, 3, 2, (236, 112, 40)).rect(11, 13, 3, 2, (236, 112, 40))
        raised = [(0, 0, 14, 28, 3, (38, 43, 49))]
        for i in range(2):
            rotor(m, f"rotor{i}_{tier}", tier)
    tile(m, node, art)
    for x, y, w, d, h, rgb in raised:
        box(m, node, x, y, w, d, 0, h, finned(rgb), art.crop(x, y, w, d))
    return art


def tile(m, node, art):
    p = lambda i, j: (-i / PX, .001, -j / PX)
    h, w = art.glow.shape
    quad(m, node, art, p(0, h), p(w, h), p(w, 0), p(0, 0))


def socket():
    art = board("mv")
    art.bevel(2, 5, 10, 11, (120, 128, 134)).rect(3, 6, 8, 9, (172, 142, 74))
    for i in range(4):
        for j in range(4):
            art.rect(3 + i * 2, 6 + j * 2, 1, 1, (208, 178, 102))
    art.bevel(5, 9, 4, 3, (96, 86, 56))
    chips(art, 19)
    return art


# ---------------------------------------------------------------- cabinet


def louvres(w=16, h=48):
    art = Art(w, h).bevel(0, 0, w, h, FRAME).bevel(1, 3, w - 2, h - 6, (60, 66, 73))
    for y in range(8, h - 8, 3):
        art.rect(3, y, w - 6, 1, SLOT).rect(3, y + 1, w - 6, 1, (82, 88, 96))
    return art.noise(4)


def cabinet(m):
    face = Art(48, 48).bevel(0, 0, 48, 48, FRAME)
    for x in (4, 20, 36):
        for q in range(4):
            face.rect(x + q * 2, 46, 1, 1, (22, 25, 28))
    for y in range(SHELF_Y, 45, 4):
        face.rect(0, y + 1, 1, 1, (24, 27, 31)).rect(47, y + 1, 1, 1, (24, 27, 31))
    face.noise(4).bevel(1, 1, 46, 11, SLOT, sunk=True).rect(2, 2, 44, 9, (8, 14, 18))
    for x, y, w, h in ((0, 0, 48, SHELF_Y), (0, 45, 48, 3), (0, SHELF_Y, 1, 32), (47, SHELF_Y, 1, 32)):
        front(m, "cabinet", face.crop(x, y, w, h), x, y)
    dark = Art(46, 32, (13, 15, 18)).noise(2)
    front(m, "cabinet", dark, 1, SHELF_Y, .49)
    side, inner = louvres(), Art(16, 32, (18, 20, 24)).noise(2)
    lo, hi, mouth, sill = TOP - 3, TOP, TOP - SHELF_Y / PX, TOP - 45 / PX
    for s in (1, -1):
        x, i = s * LEFT, s * (LEFT - 1 / PX)
        near, far = (FRONT, .5) if s < 0 else (.5, FRONT)
        quad(m, "cabinet", side, (x, lo, near), (x, lo, far), (x, hi, far), (x, hi, near))
        quad(m, "cabinet", inner, (i, sill, far), (i, sill, near), (i, mouth, near), (i, mouth, far))
    lid = Art(46, 16, (18, 20, 24)).noise(2)
    a = LEFT - 1 / PX
    quad(m, "cabinet", lid, (a, sill, FRONT), (-a, sill, FRONT), (-a, sill, .5), (a, sill, .5))
    quad(m, "cabinet", lid, (a, mouth, .5), (-a, mouth, .5), (-a, mouth, FRONT), (a, mouth, FRONT))
    for k in range(3):
        x0 = LEFT - k
        rim = Art(16, 16).bevel(0, 0, 16, 16, HOUSING)
        for i, j in ((1, 1), (14, 1), (1, 14), (14, 14)):
            rim.rect(i, j, 1, 1, (150, 158, 166))
        rim.noise(3)
        disc(rim, 1, 1)
        p = lambda i, j, y=TOP: (x0 - i / PX, y, .5 - j / PX)
        quad(m, "cabinet", rim, p(0, 16), p(16, 16), p(16, 0), p(0, 0))
    tray = Art(48, 8, (34, 37, 42))
    for y, rgb in ((1, (222, 150, 52)), (3, (70, 170, 214)), (5, (222, 150, 52)), (6, (90, 200, 120))):
        tray.rect(0, y, 48, 1, rgb)
    for x in (7, 23, 39):
        tray.rect(x, 0, 2, 8, (92, 98, 106))
    p = lambda i, j, y: (LEFT - i / PX, TOP + y / PX, 1.25 - j / PX)
    edge = lambda w: Art(w, 2, (44, 48, 54)).rect(0, 0, w, 1, (92, 98, 106))
    quad(m, "cabinet", tray, p(0, 8, 2), p(48, 8, 2), p(48, 0, 2), p(0, 0, 2))
    quad(m, "cabinet", edge(48), p(0, 8, 0), p(48, 8, 0), p(48, 8, 2), p(0, 8, 2))
    quad(m, "cabinet", edge(48), p(48, 0, 0), p(0, 0, 0), p(0, 0, 2), p(48, 0, 2))
    quad(m, "cabinet", edge(8), p(0, 0, 0), p(0, 8, 0), p(0, 8, 2), p(0, 0, 2))
    quad(m, "cabinet", edge(8), p(48, 8, 0), p(48, 0, 0), p(48, 0, 2), p(48, 8, 2))
    return face


def shelves(m):
    plate = Art(46, 7).bevel(0, 0, 46, 7, STEEL).rect(1, 1, 1, 5, SLOT).rect(44, 1, 1, 5, SLOT)
    plate.bevel(18, 2, 10, 3, (120, 128, 136)).rect(19, 3, 8, 1, (34, 38, 43))
    for q in range(6):
        plate.rect(4 + q * 2, 1, 1, 5, (32, 36, 41))
    for n in range(3):
        plate.rect(31, 1 + n * 2, 4, 1, (20, 30, 28)).rect(37, 1 + n * 2, 4, 1, (34, 38, 43))
    plate.noise(3)
    wall = Art(SHELF_D, SHELF_H).bevel(0, 0, SHELF_D, SHELF_H, (92, 99, 107)).rect(1, 3, SHELF_D - 2, 1, (52, 58, 64))
    end = Art(46, 7).bevel(0, 0, 46, 7, (92, 99, 107))
    under, bare = Art(46, SHELF_D, (48, 53, 59)).noise(3), socket()
    for k in range(4):
        node, y = f"shelf{k}", SHELF_Y + SHELF_PITCH * k
        front(m, node, plate, 1, y)
        a, lo, hi, back = LEFT - 1 / PX, TOP - (y + SHELF_H) / PX, TOP - y / PX, FRONT + SHELF_D / PX
        rim = Art(46, 1, (120, 128, 136))
        quad(m, node, rim, (a, hi, FRONT), (-a, hi, FRONT), (-a, hi, FRONT + 1 / PX), (a, hi, FRONT + 1 / PX))
        for s in (1, -1):
            near, far = (FRONT, back) if s < 0 else (back, FRONT)
            x, i = s * a, s * (a - .5 / PX)
            quad(m, node, wall, (x, lo, near), (x, lo, far), (x, hi, far), (x, hi, near))
            quad(m, node, wall, (i, lo, far), (i, lo, near), (i, hi, near), (i, hi, far))
        quad(m, node, end, (-a, lo, FRONT + 1 / PX), (a, lo, FRONT + 1 / PX), (a, hi, FRONT + 1 / PX), (-a, hi, FRONT + 1 / PX))
        quad(m, node, end, (-a, lo, back), (a, lo, back), (a, hi, back), (-a, hi, back))
        quad(m, node, end, (a, lo, back - .5 / PX), (-a, lo, back - .5 / PX), (-a, hi, back - .5 / PX), (a, hi, back - .5 / PX))
        quad(m, node, under, (a, lo, back), (-a, lo, back), (-a, lo, FRONT), (a, lo, FRONT))
        for tier, rgb in TIERS.items():
            if tier != "lv":
                stripe = Art(1, 5, rgb)
                for x in (2, 45):
                    front(m, f"stripe{k}_{tier}", stripe, x, y + 1, FRONT - .002)
    tile(m, "socket", bare)
    for tier in TIERS:
        for i in range(3):
            rotor(m, f"rotor{i}_{tier}", tier)


# ---------------------------------------------------------------- blocks, items


def flat_textures(face, arts):
    louvres(16, 16).save("block/casings/server_rack/side.png")
    lid = Art(16, 16).bevel(0, 0, 16, 16, FRAME).noise(4)
    lid.save("block/casings/server_rack/end.png")
    face.crop(16, 0, 16, 16).save("block/multiblock/server_rack/overlay_front.png")
    for (kind, tier), art in arts.items():
        icon, alpha = Art(16, 16), np.zeros((16, 16))
        part = art.crop(0, {"cpu": 3, "ram": 9, "ai": 0, "fan": 0}[kind], 14, 14)
        if kind == "fan":
            rgb, blade = stock(tier)
            part.rgb[blade[1:15, 1:15]] = rgb[1:15, 1:15][blade[1:15, 1:15]]
        icon.rgb[1:15, 1:15], alpha[1:15, 1:15] = part.rgb, 255
        icon.rect(1, 14, 14, 1, TIERS[tier])
        icon.save(f"item/rack_{kind}_{tier}.png", alpha)


if __name__ == "__main__":
    body, moving, cards = Mesh(), Mesh(), Mesh()
    face = cabinet(body)
    shelves(moving)
    arts = {(k, t): card(cards, k, t) for k, t in CARDS}
    write(body, "server_rack", {}, {}, (0, 0, 0), {})
    write(moving, "server_rack_shelves", {}, {}, (0, 0, 0), {})
    write(cards, "server_rack_cards", {}, {}, (0, 0, 0), {})
    flat_textures(face, arts)

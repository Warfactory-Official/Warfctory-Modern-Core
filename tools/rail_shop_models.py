"""rail_shop_*.glb: arm, mast, lift and floor of the Rail Workshop's build track; hall axes, x off the track's middle.

Usage: rail_shop_models.py [preview.png]"""
import sys

from PIL import Image

from assembly_line_models import DARK, SLATE, STEEL, arm, boom, build, flat, plate, stripes, vent

# Measures: CarPlan, CombinedAssault.
MAST, END, PIT = 3.0, 9.2, (1.4, 2.62)


def flaps(f, n):
    f.t[:] = 1.2
    w, h = f.w, f.h
    for k in range(0, max(w, h), 5):
        f.set(*((k, 0, 1, h) if w > h else (0, k, w, 1)), 0)


def floor():
    boxes = []
    for s in (-1, 1):
        a, b = sorted((s * PIT[0], s * PIT[1]))
        boxes += [(a, 0, -END, b, .035, END, DARK, flaps)]
        boxes += [(x, 0, -END, x + .08, .08, END, STEEL, stripes) for x in (a, b - .08)]
        boxes += [(a, 0, z, b, .08, z + .1, STEEL, stripes) for z in (-END, END - .1)]
        boxes += [(s * MAST - .38, 0, z - .1, s * MAST + .38, .05, z + .1, DARK, plate) for z in (-8.8, -6.6, -4.4, -2.2, 0, 2.2, 4.4, 6.6, 8.8)]
        boxes += [(s * MAST + x - .05, 0, -END, s * MAST + x + .05, .14, END, STEEL, boom) for x in (-.33, .33)]
        boxes += [(s * MAST - .38, 0, z - .06, s * MAST + .38, .3, z + .06, STEEL, stripes) for z in (-END, END)]
    return {"floor": boxes}


def tube(half, low, high, colours):
    return [(-half, low, -half, half, high, half, colours, plate), (-half - .03, high - .1, -half - .03, half + .03, high, half + .03, STEEL, plate)]


MASTS = {
    "carriage": [(-.44, .14, -.62, .44, .34, .62, STEEL, stripes), (-.36, .34, -.36, .36, 1.3, .36, SLATE, vent),
                 (-.4, 1.2, -.4, .4, 1.3, .4, STEEL, plate), (-.2, .34, .36, .2, .74, .6, DARK, plate)],
    "middle": tube(.29, -.95, 0, SLATE),
    "inner": tube(.22, -1.12, 0, STEEL),
}
LIFT = {end: [(-.2, -.07, -.24, .2, 0, .24, STEEL, stripes), (-.07, -3.2, -.07, .07, -.07, .07, STEEL, flat)] for end in ("front", "rear")}
STRAP = {"strap": [(-.5, -.5, 0, .5, .5, 1, STEEL, flat)]}

if __name__ == "__main__":
    sheets = [build("rail_shop_arm", arm(SLATE, STEEL, DARK)), build("rail_shop_floor", floor()), build("rail_shop_mast", MASTS), build("rail_shop_lift", LIFT), build("rail_shop_strap", STRAP)]
    if len(sys.argv) > 1:
        page = Image.new("RGB", (max(s.width for s in sheets) * 2, sum(s.height * 2 + 8 for s in sheets)), (90, 0, 90))
        y = 0
        for s in sheets:
            page.paste(s.resize((s.width * 2, s.height * 2), 0), (0, y))
            y += s.height * 2 + 8
        page.save(sys.argv[1])

"""aircraft_*.glb of the aircraft assemblers. Boxes and faces as assembly_line_models.py.

Usage: aircraft_hall_models.py"""
from assembly_line_models import (DARK, MV, SLATE, STEEL, boom, build, crane, flat, plate, stripes)

# Hanging arm: its mounting plate, below the rails.
PLATE = -.62
BAY = 6


def spans(half):
    n = max(1, round(2 * half / BAY))
    at = [-half + 2 * half * k / n for k in range(n + 1)]
    return list(zip(at, at[1:]))


def rails(side, half):
    boxes = []
    for x in (-side, side):
        boxes += [(x - .12, -.25, a, x + .12, 0, b, STEEL, boom) for a, b in spans(half)]
        boxes += [(x - .17, -.3, z - .14, x + .17, .02, z + .14, SLATE, plate) for z in [-half + .14, *[b for _, b in spans(half)][:-1], half - .14]]
    return {"rails": boxes}


def bridge(side):
    parts = crane(side, 1)
    s = side + .16
    return {
        "bridge": [*[(a, -.62, -.17, b, -.27, .17, MV, boom) for a, b in spans(s)], *parts["bridge"][1:]],
        "trolley": parts["trolley"], "cable": parts["cable"], "magnet": parts["magnet"],
        "carriage": [(-.4, PLATE - .02, -.3, .4, -.22, -.17, STEEL, plate), (-.4, PLATE - .02, .17, .4, -.22, .3, STEEL, plate),
                     (-.47, PLATE - .06, -.47, .47, PLATE, .47, SLATE, stripes)],
        "mast": [(-.21, 0, -.21, .21, 1, .21, STEEL, flat)],
        "ram": [(-.14, 0, -.14, .14, 1, .14, DARK, flat)],
    }


JACK = {"foot": [(-.4, 0, -.09, .4, .1, .09, SLATE, plate), (-.09, 0, -.4, .09, .1, .4, SLATE, plate), (-.13, .1, -.13, .13, .5, .13, MV, plate)],
        "post": [(-.07, 0, -.07, .07, 1, .07, STEEL, flat)],
        "head": [(-.17, -.08, -.17, .17, 0, .17, STEEL, stripes)]}
CART = {"cart": [(-.45, 1.0, -.45, .45, 1.3, .45, STEEL, stripes), (-.38, .2, -.38, .38, .34, .38, SLATE, plate),
                 *[(x - .05, .34, z - .05, x + .05, 1.0, z + .05, MV, flat) for x in (-.33, .33) for z in (-.33, .33)],
                 *[(x - .05, 0, z - .1, x + .05, .2, z + .1, DARK, plate) for x in (-.33, .33) for z in (-.33, .33)]]}

if __name__ == "__main__":
    build("aircraft_rails_heavy", rails(13.6, 14.9))
    build("aircraft_bridge_heavy", bridge(13.6))
    build("aircraft_rails_heli", rails(5.2, 4.5))
    build("aircraft_bridge_heli", bridge(5.2))
    build("aircraft_jack", JACK)
    build("aircraft_cart", CART)

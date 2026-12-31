"""aircraft_*.glb of the aircraft assemblers. Boxes and faces as assembly_line_models.py.

Usage: aircraft_hall_models.py"""
from assembly_line_models import (DARK, KITS, MV, SLATE, STEEL, boom, build, crane, flat, plate, stripes)

# Hanging arm: its mounting plate, below the rails.
PLATE = -.62
BAY = 6


def spans(half):
    n = max(1, round(2 * half / BAY))
    at = [-half + 2 * half * k / n for k in range(n + 1)]
    return list(zip(at, at[1:]))


def rails(side, half, body, frame, dark):
    boxes = []
    for x in (-side, side):
        boxes += [(x - .12, -.25, a, x + .12, 0, b, frame, boom) for a, b in spans(half)]
        boxes += [(x - .17, -.3, z - .14, x + .17, .02, z + .14, dark, plate) for z in [-half + .14, *[b for _, b in spans(half)][:-1], half - .14]]
    return {"rails": boxes}


def bridge(side, body, frame, dark):
    parts = crane(side, 1, body, frame, dark)
    s = side + .16
    return {
        "bridge": [*[(a, -.62, -.17, b, -.27, .17, body, boom) for a, b in spans(s)], *parts["bridge"][1:]],
        "trolley": parts["trolley"], "cable": parts["cable"], "magnet": parts["magnet"],
        "carriage": [(-.4, PLATE - .02, -.3, .4, -.22, -.17, frame, plate), (-.4, PLATE - .02, .17, .4, -.22, .3, frame, plate),
                     (-.47, PLATE - .06, -.47, .47, PLATE, .47, dark, stripes)],
        "mast": [(-.21, 0, -.21, .21, 1, .21, frame, flat)],
        "ram": [(-.14, 0, -.14, .14, 1, .14, dark, flat)],
    }


def jack(body, frame, dark):
    return {"foot": [(-.4, 0, -.09, .4, .1, .09, dark, plate), (-.09, 0, -.4, .09, .1, .4, dark, plate), (-.13, .1, -.13, .13, .5, .13, body, plate)],
        "post": [(-.07, 0, -.07, .07, 1, .07, frame, flat)],
        "head": [(-.17, -.08, -.17, .17, 0, .17, frame, stripes)]}


def cart(body, frame, dark):
    return {"cart": [(-.45, 1.0, -.45, .45, 1.3, .45, frame, stripes), (-.38, .2, -.38, .38, .34, .38, dark, plate),
                 *[(x - .05, .34, z - .05, x + .05, 1.0, z + .05, body, flat) for x in (-.33, .33) for z in (-.33, .33)],
                 *[(x - .05, 0, z - .1, x + .05, .2, z + .1, dark, plate) for x in (-.33, .33) for z in (-.33, .33)]]}


# Hung from a drone: rods 1 long upward, heads with the contact at 0.
TOOL = {"cable": [(-.04, 0, -.04, .04, 1, .04, DARK, flat)],
        "hook": [(-.3, 0, -.3, .3, .12, .3, SLATE, stripes), (-.2, .12, -.2, .2, .3, .2, MV, plate), (-.08, .3, -.08, .08, .42, .08, DARK, plate)],
        "lance": [(-.05, 0, -.05, .05, 1, .05, STEEL, flat)],
        "nozzle": [(-.03, 0, -.03, .03, .16, .03, DARK, flat), (-.09, .14, -.09, .09, .34, .09, MV, plate)]}
PALLET = {"pallet": [(-.7, .14, -.7, .7, .22, .7, SLATE, plate), *[(x - .08, 0, -.7, x + .08, .14, .7, DARK, plate) for x in (-.55, 0, .55)],
                     (-.6, .22, -.6, .1, .7, .6, STEEL, plate), (.16, .22, -.55, .6, .5, .1, MV, plate), (.16, .22, .16, .6, .62, .6, SLATE, stripes),
                     *[(-.6, .7 + .07 * k, -.6, .1, .75 + .07 * k, .6, STEEL, flat) for k in range(4)]]}

if __name__ == "__main__":
    for hall, side, half, casing in (("heavy", 13.6, 14.9, "titanium"), ("heli", 5.2, 4.5, "titanium"), ("light", 3.0, 5.9, "steel")):
        build(f"aircraft_rails_{hall}", rails(side, half, *KITS[casing]))
        build(f"aircraft_bridge_{hall}", bridge(side, *KITS[casing]))
    for casing, kit in KITS.items():
        build(f"aircraft_jack_{casing}", jack(*kit))
        build(f"aircraft_cart_{casing}", cart(*kit))
    build("site_drone_tool", TOOL)
    build("site_pallet", PALLET)

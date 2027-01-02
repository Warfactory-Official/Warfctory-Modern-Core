"""silo_crane.glb: the crane on a launch silo's rim. Boxes and faces as assembly_line_models.py; proportions as in SiloCrane / SiloLift.

Axes: silo's axis at 0, boom along +z. Usage: silo_crane_model.py"""
import numpy as np
from assembly_line_models import KITS, boom, build, crane, drum, fins, flat, plate, stripes, vent

body, frame, dark = KITS["titanium"]
LEG, TUBE = 2.2, 3.1
BACK, TIP = -3.3, 12.4


def turned(degrees):
    a = np.radians(degrees)
    return np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])


def four(half, lo, hi, colours, paint):
    return [(x - half, lo, z - half, x + half, hi, z + half, colours, paint) for x in (-LEG, LEG) for z in (-LEG, LEG)]


# Eight straights of a turntable; a box turns about the axis. Every other one is higher: they overlap at the corners.
def ring():
    out = []
    for k in range(8):
        y = .01 * (k % 2)
        out.append((-1.24, .02 + y, 2.81, 1.24, .2 + y, 3.29, frame, plate, turned(45 * k)))
    return out + four(.36, .1, .42, dark, stripes)


def girders():
    out = []
    for s in (-1, 1):
        out += [(s * LEG - .17, 0, BACK, s * LEG + .17, .62, TIP, body, boom),
                (s * LEG - .23, .62, BACK + .1, s * LEG + .23, .7, TIP - .1, frame, flat)]
        out += [(s * LEG - .24, -.06, z - .32, s * LEG + .24, .3, z + .32, dark, plate) for z in (-LEG, LEG)]
    out += [(-LEG + .17, .1, TIP - .4, LEG - .17, .52, TIP - .1, frame, stripes), (-LEG + .17, .1, BACK + .05, LEG - .17, .52, BACK + .35, frame, plate),
            (-1.5, .05, BACK - .75, 1.5, 1.05, BACK + .05, dark, fins), (-1.1, 1.05, BACK - .6, 1.1, 1.3, BACK - .1, frame, stripes)]
    # Driver's cabin under the outer side of one girder.
    out += [(LEG + .23, -.95, 1.2, LEG + 1.25, .5, 2.7, body, vent), (LEG + .33, -.55, 2.7, LEG + 1.15, .25, 2.76, dark, flat)]
    return out


ROPES = [(x - .025, 0, z - .025, x + .025, 1, z + .025, dark, flat) for x in (-.3, .3) for z in (-.14, .14)]
MODEL = {
    "ring": ring(),
    **{f"leg{i}": four(half, 0, TUBE, colours, boom) for i, (half, colours) in enumerate(((.3, body), (.25, frame), (.2, body), (.15, frame)))},
    "boom": girders(),
    "trolley": [(-LEG - .2, .7, -.26, LEG + .2, .95, .26, frame, plate), (-.8, -.1, -.24, .8, .7, .24, body, vent), (-.62, .95, -.22, .62, 1.35, .22, dark, drum)],
    "cable": ROPES,
    "hook": [(-.42, .42, -.22, .42, .75, .22, frame, stripes), (-.42, -.12, -.12, -.3, .42, .12, body, plate), (.3, -.12, -.12, .42, .42, .12, body, plate)],
    "grapple": [(-.3, -.08, -.08, .3, .08, .08, dark, drum), (-.18, -.2, -1.6, .18, .04, 1.6, body, boom),
                *[(-.3, -.35, z - .3, .3, -.2, z + .3, dark, plate) for z in (-1.2, 1.2)],
                *[(-.24, -.2, z - .22, .24, .1, z + .22, frame, stripes) for z in (-1.2, 1.2)]],
}

if __name__ == "__main__":
    build("silo_crane", MODEL)

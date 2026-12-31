"""walker_*.glb of the walker gantry. Boxes and faces as assembly_line_models.py.

Usage: walker_gantry_models.py"""
from assembly_line_models import (KITS, boom, build, crane, drum, fins, flat, plate, stripes, vent)

body, frame, dark = KITS["steel"]
HEIGHT = 9.6
MAST = {
    "mast": [(-.42, 0, 0, -.26, HEIGHT, .16, frame, boom), (.26, 0, 0, .42, HEIGHT, .16, frame, boom),
             (-.1, 0, 0, .1, HEIGHT, .06, dark, flat), (-.5, 0, 0, .5, .3, .24, dark, plate),
             (-.5, HEIGHT - .3, 0, .5, HEIGHT, .24, dark, stripes)],
    "sled": [(-.52, -.75, .1, -.2, .25, .34, body, plate), (.2, -.75, .1, .52, .25, .34, body, plate),
             (-.2, -.55, .16, .2, .1, .4, dark, fins), (-.52, -.14, .3, .52, 0, 1.3, frame, stripes),
             (-.44, -.5, .34, -.3, -.14, 1.0, frame, plate), (.3, -.5, .34, .44, -.14, 1.0, frame, plate)],
}
JAW = [(-.25, -.24, 0, .25, .1, .12, frame, stripes), (-.2, .1, .02, .2, .34, .12, body, plate), (-.2, .28, -.1, .2, .36, .04, dark, flat)]
CRADLE = {
    "rail": [(-.62, 0, 0, -.38, 5.2, .2, frame, boom), (.38, 0, 0, .62, 5.2, .2, frame, boom), (-.7, 0, 0, .7, .35, .3, dark, plate)],
    "sled": [(-.72, -.75, .12, .72, .45, .5, body, vent), (-.3, -.7, .5, .3, .12, .95, dark, fins)],
    "outer": [(-.36, -.62, 0, .36, -.06, 2.7, frame, boom), (-.4, -.66, 2.5, .4, -.02, 2.72, frame, stripes)],
    "inner": [(-.27, -.54, 0, .27, -.14, 2.9, body, boom)],
    "saddle": [(-.34, -.3, -.62, .34, -.08, .62, dark, plate), (-.3, -.08, -.55, .3, 0, .55, dark, flat)],
    "jaw_front": JAW,
    "jaw_rear": JAW,
}

if __name__ == "__main__":
    build("walker_mast", MAST)
    build("walker_cradle", CRADLE)
    build("walker_crane", crane(4.2, 5.2))

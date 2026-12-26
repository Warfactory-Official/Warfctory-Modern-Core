"""walker_*.glb of the walker gantry. Boxes and faces as assembly_line_models.py.

Usage: walker_gantry_models.py"""
from assembly_line_models import (DARK, MV, SLATE, STEEL, boom, build, crane, drum, fins, flat, plate, stripes, vent)

HEIGHT = 9.6
MAST = {
    "mast": [(-.42, 0, 0, -.26, HEIGHT, .16, STEEL, boom), (.26, 0, 0, .42, HEIGHT, .16, STEEL, boom),
             (-.1, 0, 0, .1, HEIGHT, .06, DARK, flat), (-.5, 0, 0, .5, .3, .24, SLATE, plate),
             (-.5, HEIGHT - .3, 0, .5, HEIGHT, .24, SLATE, stripes)],
    "sled": [(-.52, -.75, .1, -.2, .25, .34, MV, plate), (.2, -.75, .1, .52, .25, .34, MV, plate),
             (-.2, -.55, .16, .2, .1, .4, SLATE, fins), (-.52, -.14, .3, .52, 0, 1.3, STEEL, stripes),
             (-.44, -.5, .34, -.3, -.14, 1.0, STEEL, plate), (.3, -.5, .34, .44, -.14, 1.0, STEEL, plate)],
}
JAW = [(-.25, -.24, 0, .25, .1, .12, STEEL, stripes), (-.2, .1, .02, .2, .34, .12, MV, plate), (-.2, .28, -.1, .2, .36, .04, DARK, flat)]
CRADLE = {
    "rail": [(-.62, 0, 0, -.38, 5.2, .2, STEEL, boom), (.38, 0, 0, .62, 5.2, .2, STEEL, boom), (-.7, 0, 0, .7, .35, .3, SLATE, plate)],
    "sled": [(-.72, -.75, .12, .72, .45, .5, MV, vent), (-.3, -.7, .5, .3, .12, .95, SLATE, fins)],
    "outer": [(-.36, -.62, 0, .36, -.06, 2.7, STEEL, boom), (-.4, -.66, 2.5, .4, -.02, 2.72, STEEL, stripes)],
    "inner": [(-.27, -.54, 0, .27, -.14, 2.9, MV, boom)],
    "saddle": [(-.34, -.3, -.62, .34, -.08, .62, SLATE, plate), (-.3, -.08, -.55, .3, 0, .55, DARK, flat)],
    "jaw_front": JAW,
    "jaw_rear": JAW,
}

if __name__ == "__main__":
    build("walker_mast", MAST)
    build("walker_cradle", CRADLE)
    build("walker_crane", crane(4.2, 5.2))

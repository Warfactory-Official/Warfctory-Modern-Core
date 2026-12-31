"""Compact, slumped and stamping die icons + models, out of GregTech's dull material set.

Usage: powder_icons.py <gtceu jar>"""
import io
import json
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

ASSETS = Path(__file__).parent.parent / "src/main/resources/assets"
SHAPES = dict(billet="ingot", plate="plate", rod="rod", ring="ring", round="round", small_gear="gear_small", gear="gear")
JAR = zipfile.ZipFile(sys.argv[1])
RNG = np.random.default_rng(5)


def read(name):
    data = JAR.read(f"assets/gtceu/textures/item/material_sets/dull/{name}.png")
    return np.array(Image.open(io.BytesIO(data)).convert("RGBA")).astype(float)[:16]


def save(path, picture):
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.clip(picture, 0, 255).astype(np.uint8), "RGBA").save(path)


def model(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + "\n")


def grain(picture, soft, deep):
    """Pressed powder: no shine, flat light, grains."""
    out, solid = picture.copy(), picture[..., 3] > 0
    mean = picture[solid][:, :3].mean()
    speck = RNG.choice([1, .84, .7], (16, 16), p=[.6, .25, .15])[..., None]
    out[..., :3] = (mean + (picture[..., :3] - mean) * soft) * speck * deep
    return out


def material_set(name, base, second):
    folder = ASSETS / "gtceu/textures/item/material_sets/dull"
    save(folder / f"{name}.png", base)
    save(folder / f"{name}_secondary.png", second)
    model(ASSETS / f"gtceu/models/item/material_sets/dull/{name}.json", dict(parent="item/generated", textures={
        "layer0": f"gtceu:item/material_sets/dull/{name}", "layer1": f"gtceu:item/material_sets/dull/{name}_secondary"}))


def slumped():
    y, x = np.mgrid[0:16, 0:16] + .5
    high = 4.6 + 1.3 * np.sin(x * .9) + .8 * np.sin(x * 2.1 + 1)
    side = np.sqrt(np.clip(1 - ((x - 8) / 7) ** 2, 0, 1))
    top = 14 - high * side * 1.5
    solid = (y >= top) & (y <= 14) & (side > .15)
    light = 215 - (y - top) * 14 - 25 * (x > 11)
    edge = solid & ~(np.roll(solid, 1, 0) & np.roll(solid, -1, 0) & np.roll(solid, 1, 1) & np.roll(solid, -1, 1))
    light = np.where(edge & (y > top + 1.5), light * .6, light)
    base = np.dstack([light] * 3 + [solid * 255.])
    pits = solid & (RNG.random((16, 16)) < .14) & ~edge
    return base, np.dstack([np.full((16, 16), 255.)] * 3 + [pits * 200.])


CAVITIES = dict(gear="""
............
....#..#....
..#.####.#..
..########..
...##..##...
.###....###.
.###....###.
...##..##...
..########..
..#.####.#..
....#..#....
............""", parts="""
............
.##########.
.##########.
.###....###.
..##...###..
..##..###...
..##.##.....
..##.##.....
..##..#.....
..###.......
...##.......
............""")


def shrunk(shape):
    hole = (read(shape)[..., 3] > 0).astype(np.uint8) * 255
    return np.array(Image.fromarray(hole).resize((12, 12), Image.BOX)) > 100


def die(name, shape):
    """Tool steel block seen from above, cavity sunk in."""
    y, x = np.mgrid[0:16, 0:16]
    block = (x >= 1) & (x <= 14) & (y >= 1) & (y <= 14)
    light = 126. + 8 * ((x + y) % 5 == 0)
    light[(y == 1) | (x == 1)] = 186
    light[(y == 14) | (x == 14)] = 66
    for a in (2, 13):
        for b in (2, 13):
            light[a, b] = 48
    if shape is not None:
        hole = np.zeros((16, 16), bool)
        hole[2:14, 2:14] = np.array([[c == "#" for c in row] for row in CAVITIES[name].split()]) if name in CAVITIES else shrunk(shape)
        light[hole] = 50
        light[hole & ~np.roll(hole, 1, 0)] = 26
        light[hole & ~np.roll(hole, -1, 0)] = 84
        light[~hole & np.roll(hole, 1, 0) & block] = 172
    rgb = light[..., None] * np.array((.96, 1, 1.07))
    save(ASSETS / f"wfcore/textures/item/die/{name}.png", np.dstack([rgb, block * 255.]))
    model(ASSETS / f"wfcore/models/item/die/{name}.json", dict(parent="item/generated", textures=dict(layer0=f"wfcore:item/die/{name}")))


for shape, source in SHAPES.items():
    material_set(f"compact_{shape}", grain(read(source), .55, .9), grain(read(source + "_secondary"), .6, .85))
    die(shape, source)
material_set("slumped", *slumped())
die("blank", None)
die("parts", "gear_small")
model(ASSETS / "wfcore/models/item/stamping_die.json", dict(parent="wfcore:item/die/blank", overrides=[
    dict(predicate={"wfcore:die_shape": k + 1}, model=f"wfcore:item/die/{name}") for k, name in enumerate([*SHAPES, "parts"])]))

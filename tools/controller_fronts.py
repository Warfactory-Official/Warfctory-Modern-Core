"""Controller fronts, 16x16: textures/block/multiblock/<machine>/overlay_front*.png.

Usage: controller_fronts.py [preview.png [gtceu textures dir]]
Pictures 12x8: # bright, + middle, - dim, o accent, * only while running, 0-3 runs through, . ground."""
import json
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/wfcore/textures/block")
FRAMES, FRAME_TIME = 4, 6
OFF, RUNS, WAITS = (52, 58, 60), (84, 232, 110), (255, 176, 46)

# ground, dim, middle, bright, accent
BLUE = ((10, 22, 44), (30, 62, 104), (92, 150, 206), (206, 232, 255), (255, 160, 60))
GREEN = ((8, 22, 14), (20, 66, 36), (52, 158, 84), (150, 255, 170), (255, 210, 90))
AMBER = ((26, 16, 8), (84, 48, 16), (204, 124, 34), (255, 214, 120), (120, 220, 255))
TEAL = ((6, 22, 30), (18, 62, 78), (50, 150, 170), (170, 244, 250), (255, 120, 84))
HEAT = ((22, 8, 34), (98, 22, 92), (232, 92, 42), (255, 226, 120), (255, 255, 236))
STEEL = ((24, 25, 28), (58, 61, 66), (120, 125, 132), (204, 209, 214), (232, 138, 44))
BRASS = ((24, 25, 28), (62, 52, 34), (178, 130, 52), (244, 206, 118), (196, 82, 46))
LEAF = ((14, 26, 16), (34, 74, 34), (76, 158, 58), (170, 232, 100), (242, 120, 96))
FIRE = ((14, 10, 10), (74, 30, 18), (214, 84, 26), (255, 208, 92), (255, 246, 206))
VIOLET = ((18, 14, 34), (54, 42, 96), (128, 104, 214), (220, 208, 255), (120, 240, 220))

# light edge, face, dark edge, trim
SLATE = ((112, 116, 124), (62, 65, 71), (34, 36, 40), None)
YARD = (*SLATE[:3], (222, 170, 40))
FIELD = ((122, 134, 112), (76, 88, 68), (44, 52, 40), (150, 160, 110))
SHOP = ((104, 142, 178), (56, 88, 120), (32, 52, 74), (222, 112, 38))
ENAMEL = ((236, 230, 208), (198, 190, 164), (132, 124, 104), (86, 112, 96))
RAIL = ((214, 160, 52), (156, 108, 28), (92, 62, 18), (40, 40, 44))
BRICK = ((150, 104, 78), (108, 70, 52), (62, 40, 32), None)
BRONZE = ((214, 150, 86), (164, 104, 52), (100, 60, 30), None)
WHITE = ((214, 220, 224), (158, 166, 172), (96, 104, 112), (62, 140, 190))
TIMBER = ((186, 144, 92), (142, 102, 60), (88, 60, 34), None)

SHEETS = {
    # vehicles: drawing of what it builds
    "light_ground_vehicle_factory": (YARD, BLUE, """
............
...######...
..#+#++#....
.#++#++####.
##########o#
#-##----##-#
..##....##..
............"""),
    "tank_assembly": (YARD, BLUE, """
............
....####....
...##++#####
.##########.
############
#o-o-o-o-o-#
.##########.
............"""),
    "heavy_vehicle_depot": (YARD, BLUE, """
.....oo.....
....oo##....
...oo##..##.
..oo##..#+#.
..##....#++#
############
.##.##...##.
............"""),
    "light_plane_assembler": (YARD, BLUE, """
.....##.....
....#++#....
############
############
.....++.....
.....++.....
...######...
............"""),
    "heavy_plane_assembler": (YARD, BLUE, """
.....##.....
....#++#....
...##++##...
.####++####.
####o++o####
...##++##...
..###..###..
............"""),
    "helicopter_assembler": (YARD, BLUE, """
+++++++++++.
.....#.....#
...#####..##
..#++########
.#+++####...
..######....
...#..#.....
..#######..."""),
    "naval_vehicle_deployer": (YARD, BLUE, """
.....#......
....###.....
....#+#.#...
..########..
############
.##########.
o-oo-oo-oo-o
-oo-oo-oo-oo"""),
    "walker_gantry": (YARD, BLUE, """
...######...
..##+oo+##..
...######...
...#....#...
..#......#..
...#....#...
...#....#...
..###..###.."""),
    # sensors: what they show
    "radar_station": (FIELD, GREEN, """
..........#.
#........##.
##......##..
.##....###..
.#####+###..
...####.#...
.....#......
...#####...."""),
    "seismic_radar": (FIELD, GREEN, """
.....##.....
....#++#....
...#+--+#...
............
-----o------
..+..o..+...
.+...#...+..
+....#....+."""),
    "seismic_station": (FIELD, AMBER, """
......#.....
......#.....
..#...##..#.
..#..#.#..#.
###+#..#.#+#
...#...#.#..
.......##...
.......#...."""),
    "thermal_station": (FIELD, HEAT, """
-----..-----
----++++----
---++##++---
---+#oo#+---
---+#oo#+---
---++##++---
----++++----
-----..-----"""),
    "sonar_station": (FIELD, TEAL, """
#...........
.#..+.......
..#..+..-...
###+..+..-oo
###+..+..-oo
..#..+..-...
.#..+.......
#..........."""),
    "satellite_distance_calibrator": (FIELD, TEAL, """
.....oo.....
...++..++...
.....##.....
o..######..o
.....##.....
...++..++...
.....oo.....
............"""),
    "chunk_reinforcer": (FIELD, VIOLET, """
..########..
..#++--++#..
..#+-oo-+#..
..#-oooo-#..
..#+-oo-+#..
...#+--+#...
....#++#....
.....##....."""),
    # gun works
    "basic_mill": (ENAMEL, STEEL, """
....####....
....####....
.....##.....
.....#+.....
.....+#.....
.....#+.....
..oooooooo..
.++++++++++."""),
    "precision_mill": (SHOP, STEEL, """
#....##....#
.#...##...#.
..#..#+..#..
.....+#.....
.....#+.....
..ooo..ooo..
..oooooooo..
++++++++++++"""),
    "stamping_press": (SHOP, STEEL, """
############
.++++++++++.
...######...
...######...
............
oooo....oooo
++++oooo++++
++++++++++++"""),
    "gun_table": (SHOP, STEEL, """
............
.#..........
.##########.
#########oo.
###.##......
##..#+......
##..........
............"""),
    "magazine_packer": (SHOP, BRASS, """
...oo#......
...++++.....
...+##+.....
...+##+.....
....+##+....
....+##+....
.....+##+...
.....++++..."""),
    # rail
    "rail_loader": (RAIL, AMBER, """
.....##.....
.....##.....
...######...
....####....
o....##....o
o..........o
o.++++++++.o
oooooooooooo"""),
    "rail_unloader": (RAIL, AMBER, """
.....##.....
....####....
...######...
.....##.....
.....##.....
............
oooooooooooo
.oo..oo..oo."""),
    "rail_fluid": (RAIL, TEAL, """
.....##.....
....#++#....
...#++++#...
...#++++#...
....####....
.##########.
.#++++++++#.
..##....##.."""),
    "rail_crane": (RAIL, AMBER, """
############
.....##.....
.....##.....
....####....
....#..#....
.......#....
....#.##....
.....##....."""),
    "rail_charger": (RAIL, TEAL, """
......##....
.....##.....
....##......
...######...
.....##.....
....##......
...##.......
............"""),
    "rail_shop": (RAIL, BLUE, """
...####.....
...#++#.....
.########.#.
.#+#+#+####.
.##########.
############
.##.##..##..
............"""),
    # drones
    "drone_port": (YARD, TEAL, """
##........##
.#..####..#.
..#.#..#.#..
...######...
...######...
..#.#..#.#..
.#..####..#.
##........##"""),
    "construction_depot": (YARD, AMBER, """
.#########..
.#.....#....
.#.....#....
.#....ooo...
.#....ooo...
.#..........
.#...oo.oo..
###..oo.oo.."""),
    "rocket_hall": (YARD, BLUE, """
.....##.....
....#++#....
....#++#....
....#++#....
...##++##...
..#.#oo#.#..
..#.#..#.#..
############"""),
    "rocket_pad_complex": (YARD, BLUE, """
.....##.....
....#++#....
..#.#++#.#..
..#.#++#.#..
..##.##.##..
############
###..oo..###
############"""),
    "rocket_service_tower": (YARD, BLUE, """
..#######...
..#+#.#+#...
..##+#+#####
..#+#.#+#...
..##+#+#####
..#+#.#+#...
..##+#+##...
############"""),
    "rocket_lightning_mast": (YARD, BLUE, """
.....oo.....
.....##.....
.....##.....
....#..#....
....####....
...#....#...
..########..
.##......##."""),
    "assembly_site": (YARD, BLUE, """
.##......##.
..#......#..
.....++.....
....+##+....
.+++####+++.
....+##+....
..#..++..#..
.##......##."""),
    # missiles
    "missile_launcher": (WHITE, AMBER, """
.....##.....
....####....
....#++#....
....#++#....
oo..#++#..oo
++o.#++#.o++
++o######o++
++o.*00*.o++"""),
    # earth and gas
    "drill_rig": (YARD, STEEL, """
.....##.....
.....##.....
...######...
..#+#++#+#..
...#+##+#...
....#++#....
.ooo.##.ooo.
oooooooooooo"""),
    "gas_extractor": (WHITE, AMBER, """
.....o......
....oo......
....ooo.....
...oo#oo....
...o##oo....
....##o.....
..++++++++..
.....++....."""),
    # growing
    "greenhouse": (WHITE, LEAF, """
........##..
......###+..
.##..##++...
.+##.#++....
..+###+.....
....##......
.....#......
..oooooooo.."""),
    "mob_farmer": (SLATE, LEAF, """
..########..
..########..
..#..##..#..
..#..##..#..
..###..###..
..##....##..
..##.##.##..
..########.."""),
    # furnaces
    "large_blast_furnace": (BRICK, FIRE, """
............
..--------..
.-........-.
-...*00*...-
-..011110..-
-.*122221*.-
-+12333321+-
++++++++++++"""),
    "primitive_alloyer": (BRICK, FIRE, """
.##......##.
.#oo....oo#.
..##oooo##..
....oooo....
...#oooo#...
...#oooo#...
....####....
..*012210*.."""),
    "solaris_furnace": (SLATE, FIRE, """
.....##.....
.#...++...#.
...+####+...
..+##oo##+..
..+##oo##+..
...+####+...
.#...++...#.
.....##....."""),
    "strandcaster": (BRICK, FIRE, """
.##########.
.#oooooooo#.
..########..
...o.oo.o...
...o.oo.o...
...o.oo.o...
...+.++.+...
###########."""),
    "steam_wiremill": (BRONZE, BRASS, """
...######...
..#++++++#..
.#+oooooo+#.
.#+o#..#o+#.
.#+o#..#o+#.
.#+oooooo+#.
..#++++++#..
...########."""),
    # data and benches
    "crafting_station": (TIMBER, STEEL, """
.####..####.
.####..####.
.####..####.
............
.####..oooo.
.####..oooo.
.####..oooo.
............"""),
    "mv_network_switch": (SHOP, BLUE, """
............
###.###.###.
#0#.#2#.#1#.
###.###.###.
............
###.###.###.
#1#.#3#.#0#.
###.###.###."""),
}
# Lit all along, else only while running.
SCREENS = (BLUE, GREEN, AMBER, TEAL, HEAT, VIOLET)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def front(frame, colours, picture, state, step):
    """-> image, mask of what glows"""
    im, glow = Image.new("RGBA", (16, 16)), Image.new("L", (16, 16))
    light, face, dark, trim = frame

    def put(x, y, c, lit=False):
        im.putpixel((x, y), (*c, 255))
        glow.putpixel((x, y), 255 if lit else 0)

    for y in range(1, 15):
        for x in range(1, 15):
            edge = light if y == 1 or x == 1 else dark if y == 14 or x == 14 else face
            put(x, y, mix(edge, dark, .16 * ((x * 7 + y * 5) % 3 == 0)))
    for x, y in ((1, 14), (14, 1)):
        put(x, y, face)
    ground, dim, middle, bright, accent = colours
    rows = picture.strip("\n").split("\n")
    assert len(rows) == 8
    screen = colours in SCREENS
    runs = state == "active"
    for y, row in enumerate(rows):
        for x, c in enumerate(row[:12]):
            lit = screen and state != "idle"
            if c in "0123":
                hot = runs and (int(c) + step) % FRAMES
                colour, lit = (mix(middle, accent if hot == 3 else bright, hot / 3) if runs else dim), runs
            elif c == "*":
                colour, lit = (middle if runs else ground), runs
            else:
                colour = dict(zip(".-+#o", (ground, dim, middle, bright, accent)))[c]
                if c == ".":
                    lit = False
                if colours is FIRE and c in "+#o":
                    lit = runs
                if (screen or colours is FIRE and c != "-") and state == "idle":
                    colour = mix(ground, colour, .62)
            put(x + 2, y + 2, colour, lit)
    lamp = {"idle": OFF, "active": RUNS, "paused": WAITS}[state]
    for x in range(2, 14):
        put(x, 10, dark)
    if frame is TIMBER:
        return im, glow
    for x in (2, 3):
        put(x, 12, lamp, state != "idle")
    for k in range(4):
        lit = runs and k <= step
        put(5 + 2 * k, 12, mix(dark, bright, .85 if lit else .18), lit)
    put(13, 12, mix(face, light, .8))
    if trim:
        for x in range(2, 14):
            put(x, 13, trim if x // 2 % 2 else dark)
    return im, glow


def sheet(spec, state):
    frames = [front(*spec, state, k) for k in range(FRAMES if state == "active" else 1)]
    whole, lit = (Image.new("RGBA", (16, 16 * len(frames))) for _ in range(2))
    for k, (im, glow) in enumerate(frames):
        whole.paste(im, (0, 16 * k))
        lit.paste(im, (0, 16 * k), glow)
    return whole, lit


def main():
    for name, spec in SHEETS.items():
        folder = f"{ROOT}/multiblock/{name}"
        os.makedirs(folder, exist_ok=True)
        for state, tail in (("idle", ""), ("active", "_active"), ("paused", "_paused")):
            whole, lit = sheet(spec, state)
            whole.save(f"{folder}/overlay_front{tail}.png")
            if state != "idle":
                lit.save(f"{folder}/overlay_front{tail}_emissive.png")
            if state == "active":
                for f in ("", "_emissive"):
                    with open(f"{folder}/overlay_front_active{f}.png.mcmeta", "w") as out:
                        json.dump({"animation": {"frametime": FRAME_TIME}}, out)


def preview(path, gt):
    made = f"{ROOT}/../../../../../../generated/resources/assets/wfcore/models/block/machine"
    size, wide = 128, 9
    page = Image.new("RGB", (wide * (size + 10) + 10, -(-len(SHEETS) // wide) * (size + 28) + 10), (34, 34, 38))
    draw = ImageDraw.Draw(page)
    for k, (name, spec) in enumerate(SHEETS.items()):
        with open(f"{made}/{name if name != 'chunk_reinforcer' else 'chunk_reinforcer_lv'}.json") as f:
            casing = f.read().split('"all": "')[1].split('"')[0]
        space, where = casing.split(":")
        block = Image.open(f"{gt if space == 'gtceu' else ROOT + '/..'}/{where}.png").convert("RGBA").crop((0, 0, 16, 16))
        block.alpha_composite(front(*spec, "active", 2)[0])
        x, y = 10 + k % wide * (size + 10), 10 + k // wide * (size + 28)
        page.paste(block.resize((size, size), 0).convert("RGB"), (x, y))
        draw.text((x, y + size + 3), name[:21], fill=(220, 220, 220))
    page.save(path)


if __name__ == "__main__":
    if len(sys.argv) > 1:
        preview(sys.argv[1], sys.argv[2])
    else:
        main()

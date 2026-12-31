---
title: Glyphid Farm
summary: A captive glyphid queen lays eggs. Her food decides which. Keep her calm, or she builds a nest in your base.
icon: wfcore:glyphid_farm
items: [wfcore:glyphid_farm, wfcore:glyphid_chitin, wfcore:black_nickel_casing]
keywords: [glyphid, queen, egg, royal, farm, strain, breakout, nest, chitin, ender pearl, nether star]
priority: 26
---
# Glyphid Farm

A glyphid queen hangs in a harness and lays eggs. An incubator turns the eggs into materials.

## Getting a queen

- Raid a wild nest. The **royal egg** lies in the deepest chamber.
- Keep it cold on the way home. It hatches by itself after about an hour.
- Put it into the farm's window or its input bus. She needs 20 minutes, power and food to grow.

You need ![](item:wfcore:glyphid_chitin) chitin to build the farm. Every killed glyphid drops some, big ones more.

## Feeding

The last food she ate decides the next egg. One egg takes 8 food.

| food | per item | egg |
|---|---:|---|
| ![](item:minecraft:beef) Beef, pork | 2 | grunt |
| ![](item:minecraft:rotten_flesh) Chicken, mutton, rabbit, rotten flesh | 1 | grunt |
| ![](item:minecraft:sugar) Sugar, sweet berries, glow berries | 1 | scout |
| ![](item:minecraft:gunpowder) Gunpowder | 2 | blaster |
| Sulfur dust | 1 | blaster |
| ![](item:minecraft:nether_wart) Nether wart, cactus, red mushroom, poisonous potato | 1 | bombardier |
| Uranium dust | 4 | nuclear |

She eats the food she already knows first. To change eggs, empty the bus.

## Pace

At pace 1 she lays an egg every 2 minutes, at pace 4 every 30 seconds. The harness takes 16 EU/t. The egg adds the power of its incubator pod, times the pace. With too little power she lays slower, but the harness holds.

## Strain

| cause | strain settles at |
|---|---:|
| pace 1, fed, no faults | 10 % |
| each step of pace | +22 % |
| starving | up to +90 % |
| each maintenance problem | +13 % |

- **Nitrous oxide** in an input hatch, 1 mB per tick, takes away 40 % of it.
- With no power at all she tears loose in 90 seconds, however calm she was.
- The alarm starts at 80 %.

> At 100 % she breaks out, with guards, and a real nest grows on the spot. Taking the machine apart while she is in it frees her too.

Pace 4 with a full bus and good care settles at 76 %. One fault sets off the alarm, two free her, unless she breathes nitrous oxide.

---
title: Growing Tower
summary: Eight trays of crops that ride past lamps and water. Change crops, keep it warm, and feed it exhaust gas.
icon: wfcore:greenhouse
items: [wfcore:greenhouse, minecraft:wheat_seeds, minecraft:carrot, minecraft:oak_sapling, minecraft:bone_meal, gtceu:fertilizer]
keywords: [greenhouse, growing, tower, crop, farm, tray, soil, sapling, wood, rubber, carbon dioxide]
priority: 23
---
# Growing Tower

Eight trays ride round on two chains. Each grows one kind of plant. You see the plants grow through the glass.

## Planting

- Put a seed, sapling or mushroom on each tray in the window. The seed stays, so one is enough.
- Seeds in the input bus fill empty trays.
- Ripe plants go to the output bus by themselves.

| plant | gives | seconds |
|---|---:|---:|
| ![](item:minecraft:wheat_seeds) Wheat, carrots, beetroot | 4 | 90 |
| ![](item:minecraft:potato) Potatoes | 5 | 90 |
| ![](item:minecraft:sugar_cane) Sugar cane | 4 | 80 |
| ![](item:minecraft:bamboo) Bamboo | 8 | 60 |
| ![](item:minecraft:melon_seeds) Melons | 8 | 120 |
| ![](item:minecraft:nether_wart) Nether wart | 3 | 150 |
| ![](item:minecraft:oak_sapling) Trees | 8 | 150 |
| ![](item:gtceu:rubber_sapling) Rubber trees | 6 | 150 |

## Soil

The same kind of plant twice in a row wears the soil of its tray. Worn soil grows only a third as fast.

- Another kind lets the soil rest. Kinds are: grasses, roots, vines, shrubs, fungi, trees.
- Put seeds of another kind into the input bus: a tray changes to them after its harvest.
- ![](item:minecraft:bone_meal) Bone meal or ![](item:gtceu:fertilizer) fertilizer in the input bus feeds worn soil.

## What it needs

| | |
|---|---|
| power | 8 EU/t by day, 56 EU/t at night for the lamps |
| water | 1 mB per tick for each planted tray |
| warmth | 10 °C or more is best, at 0 °C nothing grows |

In a cold place, give it steam, or build a heating bed under its middle. Above 40 °C it grows slower.

## Faster

| air | growth |
|---|---:|
| plain | 100 % |
| an engine, gas turbine or burning heating bed runs within 12 blocks | 125 % |
| carbon dioxide in an input hatch, 4 mB per tick | 150 % |

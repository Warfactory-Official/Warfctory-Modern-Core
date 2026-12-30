---
title: Transformers
summary: Large Transformer (MV) and Active Transformer (LuV). Power lines end on their roofs.
icon: wfcore:large_transformer
items: [wfcore:large_transformer, gtceu:active_transformer, wfcore:line_bushing]
keywords: [transformer, active transformer, bushing, step up, step down]
priority: 20
---
# Transformers

| transformer | built at | size | does |
|---|---|---|---|
| ![](item:wfcore:large_transformer) Large Transformer | MV | 3 x 3 x 3 Aluminium Sheet Casing | changes GT voltage, converts to [AC](ac-power.md) and back |
| ![](item:gtceu:active_transformer) Active Transformer | LuV | 3 x 3 x 3 High Power Casing, superconducting coil inside | moves very large GT and laser power |

## Lines on the roof

1. Put a hatch in the top layer, facing up.
2. Place a ![](item:wfcore:line_bushing) **Line Bushing** on it. Crafted from a Copper rod, a Porcelain Insulator and 2 Steel plates.
3. String a [power line](power-lines.md) from a pylon to the bushing.

| hatch under the bushing | line |
|---|---|
| energy input hatch | GT power in |
| dynamo hatch | GT power out |
| AC input converter | AC in |
| AC output converter | AC out |

- All line rules stay: loss, amperage limit, overload, sag, clearance, lightning.

## What you see

- Large Transformer: oil tank and bushings on the roof, cooling fins on both sides, warning plates. A hatch or a block in the way hides that one part.
- Active Transformer: coils behind glass and on the roof. They glow and pulse with the power flowing in, faster under more load. Dark = no power.

---
title: AC power
summary: Lossless long-distance power. Convert at a Large Transformer, carry on AC cable and pylons, convert back.
icon: wfcore:ac_conductor_acsr
items: [wfcore:ac_conductor_galvanized_steel, wfcore:ac_conductor_acsr, wfcore:ac_conductor_aaac, wfcore:ac_conductor_invar_core, wfcore:ac_conductor_accc, wfcore:ac_input_hatch, wfcore:ac_output_hatch, wfcore:large_transformer, wfcore:single_ac_pipe, wfcore:double_ac_pipe, wfcore:quadruple_ac_pipe, wfcore:octal_ac_pipe, wfcore:hex_ac_pipe]
keywords: [alternating current, grid, transformer, conductor, breaker, trip, flashover, lightning, shield wire, surge arrester, ACSR]
priority: 20
---
# AC power

AC is the grid backbone. It has **no loss over distance and no amperage**, only a flat EU/t limit. Machines never run on AC: convert GT power to AC at one end and back at the other.

```
GT power -> Large Transformer -> AC line -> Large Transformer -> GT power
```

The cost sits at the ends and along the line: conversion heat, a live clearance zone, breaker trips, lightning and explosions.

## Large Transformer

![](item:wfcore:large_transformer) 3 x 3 x 3 of Aluminium Sheet Casing around the controller. Hatches replace casings:

| hatch | count |
|---|---|
| energy input hatch | 1 or more |
| dynamo hatch | 1 or more |
| ![](item:wfcore:ac_output_hatch) AC Output Converter (DC -> AC) | 0 or 1 |
| ![](item:wfcore:ac_input_hatch) AC Input Converter (AC -> DC) | 0 or 1 |
| fluid input hatch (coolant) | 0 or 1 |

Built at MV, as are the AC converter hatches. Lines can end on its roof: [Transformers](transformers.md).

Without AC hatches it is a plain step-up / step-down transformer with no heat. AC hatches hold a buffer of 64 x EV voltage.

### Heat

Conversion heats the transformer, and heat lowers efficiency.

| temperature | efficiency |
|---:|---:|
| 293 K (cold) | 98 % |
| 393 K | 88 % |
| 493 K | **breaker trips** |

- Uncooled, it settles around 32 000 EU/t. Past about 37 000 EU/t it overheats.
- Coolant in the fluid hatch carries heat away and keeps efficiency up. It is only used while the transformer is warm.
- The controller UI shows temperature, efficiency and heat flow.

## Carrying AC

### AC cable

![](item:wfcore:single_ac_pipe) Steel Wire (AC) branches like a GT cable and feeds every AC hatch it touches, nearest first. The thinnest cable on the way sets the limit.

| cable | EU/t |
|---|---:|
| single | 512 |
| double | 724 |
| quadruple | 1 024 |
| octal | 1 448 |
| hex | 2 048 |

### Conductors

String these between pylons like any wire ([Power lines](power-lines.md)). A pylon node strung with a conductor carries AC.

| conductor | recipe (shapeless) | yield | EU/t | sag at 50 m | sag at 100 m | clearance |
|---|---|---:|---:|---:|---:|---:|
| ![](item:wfcore:ac_conductor_galvanized_steel) Galvanized Steel | Steel + Zinc ingot | 16 | 4 096 | 6.3 m | 25 m | 1.0 m |
| ![](item:wfcore:ac_conductor_acsr) ACSR | 2 Aluminium + Steel ingot | 24 | 16 384 | 3.5 m | 14 m | 1.25 m |
| ![](item:wfcore:ac_conductor_aaac) AAAC | 2 Magnalium ingot | 16 | 32 768 | 2.3 m | 9.4 m | 1.5 m |
| ![](item:wfcore:ac_conductor_invar_core) Invar-Core | Aluminium + Invar ingot | 16 | 65 536 | 1.7 m | 7.0 m | 1.75 m |
| ![](item:wfcore:ac_conductor_accc) ACCC | Aluminium ingot + 2 Carbon Fibers | 16 | 131 072 | 1.0 m | 3.8 m | 2.0 m |

- The weakest span on the route sets the line's limit. More demand than that is refused, not burned.
- Sag grows with the square of the length: double the span, four times the sag.
- One pylon port may not join an AC node to a GT-power node. Stringing that is refused.

## Breaker

When a line **trips**, the whole connected AC grid goes dead until its breaker is reset.

| cause | |
|---|---|
| flashover | a block placed inside a span's clearance |
| lightning | a strike on an unprotected pylon |
| overheating | transformer past 493 K |

- Right-click an AC hatch to close the breaker. It stays open while the transformer is too hot.
- Sneak + right-click cycles auto-reset: off, 5 s, 30 s, 2 min.
- Overload never trips: excess demand is simply not delivered.

## Clearance zone

Each conductor has a clearance radius (table above).

- Placing a block inside it causes a **flashover**: the line trips, nearby entities take a 12-damage arc, and the block may catch fire.
- While power flows, anything standing inside the zone is shocked every tick. Higher tiers hurt more. An idle or tripped line is safe.

## Lightning

During thunderstorms, pylons draw strikes. A strike on an unprotected pylon trips the grid and overheats its AC spans until they cool.

| protection | how |
|---|---|
| ![](item:wfcore:shield_wire) Shield wire | 1 Steel ingot = 16 m. String it top to top: it mounts 1.5 m above the highest node. Any pylon with a shield span is protected. |
| ![](item:wfcore:surge_arrester) Surge arrester | 2 Zinc ingots + Porcelain Insulator. Right-click a pylon to fit it. Absorbs 3 strikes, then is spent. One per pylon. |

The arrester takes the strike first, then the shield wire. A strike that reaches a hatch only opens the breaker; the transformer is not harmed.

## War

Explosions cut every span the blast reaches, and the wire is lost. Build loops: power takes the nearest live path, so a second route keeps the grid up.

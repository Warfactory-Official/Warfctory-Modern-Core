# AC power: design

Goal: AC = grid backbone that answers GT's distance loss. Lossless, one conversion step, no amperage. Machines never accept AC.
Drawbacks tax endpoints, density and exposure. Distance stays free.

## Rulings (user, 2026-11-28)
- Pylons carry any power type. A node's type is set by its wire: GT wire/cable => DC, AC conductor => AC. Spans on one node share one wire (existing rule).
- In-world AC cable = GT-style adjacency net: branching, routes to all AC inputs, nearest first. The straight-line laser walk (`ACNetWalker`) is retired.
- Span length is limited by sag: the curve touching ground or a block => refuse. No tiering by length cap.
- Accepted drawbacks: conversion loss driven by transformer heat, clearance zone with flashover, trip instead of burn, lightning, war exposure.
- Transformer heat sets conversion loss. Coolant is optional; it buys efficiency.
- DC <-> AC conversion: Large Transformer only. Wires end on transformer roofs via `line_bushing` on a hatch.
- AC input hatch keeps its buffer (`V[tier]*64`).
- Breaker lives on the AC converter hatch.
- Sag rule applies to DC spans too; `PylonKind.maxLength` is dropped.
- Prerelease: no save/compat migration.

## Power types on the pylon network
| | DC node | AC node |
|---|---|---|
| wire | GT `CableBlock` | AC conductor item (new) |
| loss | GT per-block loss | none |
| limit | voltage + amperage, burns | flat EU/t, the thinnest span on the route |
| overload | GT heat -> burn | trip (see Protection) |
| port capability | `IEnergyContainer` | `IACEnergyContainer` |

- `Span.wire` becomes a sum type: `CableBlock | ACConductor`.
- `PowerLineNet`: same walk over `PowerLineGraph`; a vertex is typed by its node's wire. AC route cost = min throughput, with no voltage loss.
- A port node mask can join an AC node and a DC node on one pylon => refuse at link time. A port must never bridge AC <-> DC.

## Conductors
| tier | item `wfcore:` | real line | recipe (shapeless) | yield | EU/t | `w` | `H` | `r_c` m |
|---|---|---|---|---:|---:|---:|---:|---:|
| 1 | `ac_conductor_galvanized_steel` | galvanized steel | Steel + Zinc ingot | 16 | 4096 | 1.10 | 55 | 1.0 |
| 2 | `ac_conductor_acsr` | ACSR | 2 Aluminium + Steel ingot | 24 | 16384 | 1.00 | 90 | 1.25 |
| 3 | `ac_conductor_aaac` | AAAC | 2 Magnalium ingot | 16 | 32768 | 0.75 | 100 | 1.5 |
| 4 | `ac_conductor_invar_core` | Invar-core high-temperature | Aluminium + Invar ingot | 16 | 65536 | 0.95 | 170 | 1.75 |
| 5 | `ac_conductor_accc` | ACCC | Aluminium ingot + 2 Carbon fibers | 16 | 131072 | 0.85 | 280 | 2.0 |

- 1 item = 1 m. Strength feeds sag; throughput feeds routing; `r_c` feeds clearance.
- Insulators `insulator_porcelain|glass|composite` (4 clay + steel rod; 2 glass + rod; 2 silicone-rubber plate + rod) registered. Per-node gate NOT implemented (optional in ruling).

## AC cable net
- `ACPipeWalker` (branching, per-pipe route list, nearest first) replaces `ACNetWalker` (deleted). `ACPipeBlockEntity#setConnection` straight-line restriction removed.
- Route = target AC input beside a pipe + thinnest `ACPipeProperties#throughput` on the path; per-pipe per-tick flow counter shared by concurrent pushes.
- Handler guard: one transfer per net per thread (cable <-> pylon port loops).
- Cable base `512 EU/t` (SINGLE); `sqrt(strands)` multiplier unchanged.
- Cable nets carry no trip state; only hatches and pylon grids do.

## Sag
- `Span#sag = w*L^2 / (8*H)`, `L` = mount-to-mount distance; uncapped.
- DC `w = 0.5 + 4*thickness`; `H = clamp(20 + 0.5*atomicMass, 30, 120)`; `r_c = 0.5`.
- Link refused if a sample of `Span#point` (0.5 m step) is within `r_c` of a collidable block, or its chunk is not FULL.
- Samples within `2.5 + r_c` of either end exempt (mounts sit against pylons/walls). Pylon blocks ignored.
- `PylonKind.maxLength` removed.

## Clearance + flashover
- `r_c` per conductor tier: see Conductors table. DC `0.5`, link-time only (no flashover).
- `BlockEvent.EntityPlaceEvent` -> `WireSpanIndex#near` -> `SpanClearance#intrudes` on AC spans => `PylonBlockEntity#flashover`: `tripLine`, 12 dmg arc to entities within `r_c`, spark FX. Block ignited at 25 %.
- Live AC span (flow this/last tick): entities within `r_c` take `4 + 2*tier` arc damage per tick (`HitRouter`). Idle/tripped line: none.
- Gap: growth/worldgen/pistons place blocks without the event => no flashover; accepted.

## Protection: trip, not burn
- Trip = the AC grid segment goes dead until its converter-hatch breaker resets.
- Causes: flashover, lightning on an unprotected pylon, transformer over `T_max`, a damaged span.
- Reset: manual; optional auto-reset timer setting on the hatch.
- Trip state is per grid (connected AC component): `PowerLineGraph#tripped` = all grid vertices, persisted.
- Hatch breaker = own `breakerOpen` (transformer) OR line trip via `IACEnergyContainer#tripped`. `isTripped` => hatch accepts/pushes 0; pylon `transferAc` returns 0 while any grid vertex tripped.
- Hatch use: right-click resets (`reset()` also closes the grid); sneak-use cycles auto-reset `off|5 s|30 s|2 min`.
- AC overload = excess refused (cap = thinnest span), not a trip. Trip causes: listed above only.

## Lightning
- Strike chance per pylon per tick while `isThundering`: `2e-4 * (height/6)^2`; visual-only bolt at the shield mount.
- Order: arrester charge > shield wire > unprotected. Unprotected => `tripLine` + 700 K heat on each AC span at the pylon (span `>= 600 K` => trips every tick until cooled).
- Shield wire `shield_wire` (steel ingot -> 16 m): shield node = index `kind.nodes()`, on the pole axis `1.5 m` above the top mount; strings only shield<->shield. `w=0.9`, `H=100`, `r_c=0.5`. Pylon is shielded while any shield span is listed; a cut removes protection only from pylons left without one.
- Surge arrester `surge_arrester` (2 zinc ingot + porcelain insulator): right-click a pylon; 3 strikes, then spent; one per pylon.
- Hatch surge: strike => grid trip => hatch `isTripped` => nothing converts; transformer heat untouched (`strikeOnTheLineOpensTheBreakerAndSparesTheTransformer`). No separate surge number: transformer has no damage model.

## War exposure
- `ExplosionEvent.Detonate`: span within explosion `radius` of centre (curve samples) => `PylonBlockEntity#sever` (`removeSpan` both ends via `SpanEnds.atOwner`), no wire returned. Line of sight ignored.
- A cut splits the grid. Loops give redundancy: routing already picks the nearest live path.
- Parity: pipeline spans (`PipeNode`) have no explosion handling; only burst explosions. Pylon destroyed => `onRemove` -> `disconnectAll` drops wire and unlinks partner.

## Transformer heat (DC <-> AC conversion, Large Transformer)
| term | formula |
|---|---|
| efficiency | `eta = eta_max - alpha*(T - T_amb)` |
| heat in | `Q_in = (1 - eta) * P` |
| passive | `Q_air = k_air * (T - T_amb)` |
| coolant | `Q_cool` = mB drained * heatCapacity * 2; drained only while `T > T_amb` |
| state | `T += (Q_in - Q_air - Q_cool) / C` |
| trip | `T > T_max` => trip; stays tripped, no damage |

| const | value |
|---|---|
| `eta_max` | 0.98 |
| `alpha` | 0.001 /K |
| `T_amb` | 293 K |
| `T_max` | 493 K |
| `k_air` | 0.58 heat/tick/K |
| `C` | 41 heat/K |
| heat scale | `Q_in = (1-eta) * P / 64` |
| coolant per mB | `heatCapacity * 2` heat (`CoolantRegistry`) |
| deadband | coolant only while `T > T_amb + 2` |
| pull | demand `= Q_in - Q_air + 0.02*C*(T-T_amb)` |

- Measured (`TransformerHeatTest`): `P=32768` uncooled settles `eta` 0.80-0.85, `T < T_max`; `P=49152` runs away past `T_max`; `P=1000` stays `< T_amb+2`, `eta > 0.975`. Runaway above `k_air/(alpha*scale)` ~ 37000 EU/t.
- `TransformerRig` = conversion + heat, no multiblock dependency; `LargeTransformerMachine` delegates. `coolEnergy` deleted.
- DC -> DC redistribution heatless; no heat while idle except passive cooling.
- `eta` applies both ways: `AC = eta*DC`, `DC = eta*AC`.
- Overheat => `acIn.trip()`, `acOut.trip()`. Hatch reset refused while `T > T_max`.
- UI: T, eta, `Q_in` / `Q_out`. Biome ambient, radiator casing: NOT implemented (options).

## Out of scope
- Frequency sync, radar/radio interference.

## Build phases
| phase | scope | status |
|---|---|---|
| 1 | typed spans (DC/AC), AC routing over `PowerLineGraph`, sag/ground rule replaces `maxLength`, converter hatch = pylon port | done: 33/33 gametests |
| 2 | transformer heat model, breaker trip/reset | done: 40/40 gametests, `TransformerHeatTest` 6/6 |
| 3 | in-world AC cable = GT-style branching net (retire `ACNetWalker`) | done: 43/43 gametests |
| 4 | clearance/flashover, lightning (shield wire, arrester, hatch surge), explosion cuts spans | done: 52/52 gametests |

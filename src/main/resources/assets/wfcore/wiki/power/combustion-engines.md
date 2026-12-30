---
title: Combustion engines
summary: Piston engines that burn liquid fuel into EU. Portable, small and large, with cylinders you wear out and replace.
icon: wfcore:engine_large
items: [wfcore:engine_small, wfcore:engine_large, wfcore:engine_portable_lv, wfcore:engine_portable_mv, wfcore:engine_cylinder_set]
keywords: [diesel, gasoline, generator, piston, knock, timing, fuel, lubricant, coolant, seize, blown cylinder]
priority: 15
---
# Combustion engines

They replace the GregTech combustion generators. See [Generating power](generating-power.md).

| engine | crafted with | cylinders | output |
|---|---|---:|---|
| ![](item:wfcore:engine_portable_lv) Portable (LV) | LV parts | 2, one set | up to 32 EU/t |
| ![](item:wfcore:engine_portable_mv) Portable (MV) | MV parts | 4, one set | up to 128 EU/t |
| ![](item:wfcore:engine_small) Small | LV parts, steel plates | 4, 6, 8 | about 90 to 190 EU/t at default fuel |
| ![](item:wfcore:engine_large) Large | EV parts, titanium plates, a Small controller | 4 to 16 | about 700 to 2 800 EU/t at default fuel |

Output figures are for diesel at good timing. More fuel per stroke gives more power.

## Building the multiblocks

Diagrams are slices seen from the front. From front to back: **front**, then **middle** slices (one per cylinder pair, plus one for the flywheel), then **two rear** slices.

`S` controller, `C` casing or hatch, `E` casing only, `P` pipe casing, `air` must stay empty, blank is free.

Small: ![](item:gtceu:solid_machine_casing) Solid Machine Casing and Steel Pipe Casing.

Front:

| E |  | P |  | E |
|:-:|:-:|:-:|:-:|:-:|
| E | E | E | E | E |
|  | E | E | E |  |
|  | C | S | C |  |

Middle:

| E |  | P |  | E |
|:-:|:-:|:-:|:-:|:-:|
|  | air | air | air |  |
|  | air | air | air |  |
|  | C | C | C |  |

Rear, twice:

| E |  | P |  | E |
|:-:|:-:|:-:|:-:|:-:|
| E | E | E | E | E |
|  | E | E | E |  |
|  | C | C | C |  |

Large: ![](item:gtceu:stable_machine_casing) Stable Titanium Casing and Titanium Pipe Casing.

Front:

| E | E |  | P |  | E | E |
|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| E | E | E |  | E | E | E |
|  | E | E | E | E | E |  |
|  |  | E | E | E |  |  |
|  | C | C | S | C | C |  |

Middle:

| E | E |  | P |  | E | E |
|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
|  | air | air | air | air | air |  |
|  | air | air | air | air | air |  |
|  | air | air | air | air | air |  |
|  | C | C | C | C | C |  |

Rear, twice:

| E | E |  | P |  | E | E |
|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| E | E | E |  | E | E | E |
|  | E | E | E | E | E |  |
|  |  | E | E | E |  |  |
|  | C | C | C | C | C |  |

| engine | length | casings | pipe casings |
|---|---:|---:|---:|
| Small | 6 to 8 blocks | 53 to 63 | 6 to 8 |
| Large | 6 to 12 blocks | 95 to 149 | 6 to 12 |

Casing counts include the places taken by hatches. Cylinders = 2 x (length - 4).

| hatch (bottom layer only) | count | used for |
|---|---:|---|
| maintenance hatch | exactly 1 | each open problem costs about 5 % output |
| fluid input hatch | up to 3 | fuel, lubricant, cooling water (one each) |
| dynamo hatch | up to 4 | power out; surplus is lost |
| input bus | up to 1 | new cylinder sets and repair casings |
| output bus | up to 1 | sets removed with UNLOAD |

- Water or distilled water cools. Distilled is used first.
- Portable engines are one block. They are air-cooled, hold 8 000 mB each of fuel and lubricant, and send power out of the **front** only.

## First start

A new engine is already switched **on**.

1. Build it and open the controller. Press **STOP**.
2. Set timing and fuel per stroke (see below). For diesel and steel cylinders the defaults are safe.
3. Fill the hatches with fuel, lubricant and water. Connect the dynamo hatch.
4. Put [cylinder sets](#cylinders) in the input bus.
5. Press **START**. Empty slots fill from the bus within a second.

A portable engine takes one set, for all its cylinders, in the **SET** slot. Click the FUEL and OIL tanks with a bucket, or pipe fluids in. It never needs water, maintenance or repair casings.

## The engine window

| item | meaning |
|---|---|
| **SPEED** | rpm, up to 1 200. Hover for EU/t |
| **BLOCK** | engine temperature, red from 600 °C. Hover for exhaust and site temperature |
| **EXHAUST** | red when exhaust reaches the heat limit of your weakest cylinder. Late timing raises it |
| timing `- +` | 0 to 45 degrees before top, 1 per click |
| fuel per stroke `- +` | 0.05 mB per click. Up to 2.00 small, 4.00 portable, 8.00 large |
| **START / STOP** | run or switch off |
| **REPAIR** | mends blown slots, one casing each (not on portables) |
| **UNLOAD** | switched off only: sends the sets to the output bus (not on portables) |
| **KNOCK** lamp | injecting too early. The line below shows how badly |
| **NO OIL** lamp | lubricant missing. Cylinders wear 40 times faster |
| **NO WATER** lamp | coolant missing. 5 times faster, and the block overheats (not on portables) |
| **BLOWN** lamp | a cylinder is gone (not on portables) |
| **NO SET** lamp | portables only: the set is worn out or was never fitted |
| **NO FUEL** lamp | switched on, but no fuel for a second |

The side panel shows the cylinders from above. Hover one for material and wear.

## Timing and fuel per stroke

- Best timing = the fuel's value in the table, **+1 for every 100 rpm above 600**, -1 for every 100 below.
- **No two big engines run alike.** The best timing of a Small or Large engine is up to 2.5 degrees off the table, depending on where its controller stands. Try a degree either way and keep what gives the most EU/t. Where knock starts does not move, and the best point never lies past it. Portables follow the table.
- **Late** timing: less power (2.5 % per degree), hotter block and exhaust.
- **Early** timing: 1 % less power per degree. More than 3 degrees early **knocks** (fuels may shift this).
- Knock wears cylinders very fast: one degree past the limit is about 21 times normal wear.
- The engine starts at 300 rpm. Keep timing at or below the **safe start** value, then tune once it has sped up.
- Stroke pressure = fuel per stroke x fuel EU/mB (**double it in the Small engine, halve it in the Large one**). Keep it under the cylinder's limit. Early timing adds 2 % per degree.
- The Small engine block stands 900 at most, whatever the set.

Lower the fuel per stroke **before** changing to a stronger fuel. Gasoline at the large engine's default 2.00 mB wrecks steel in about a minute.

## Fuels

| fuel | EU/mB | timing at 600 rpm | safe start | traits |
|---|---:|---:|---:|---|
| Diesel | 480 | 16 | 16 | |
| Cetane-Boosted Diesel | 720 | 12 | 12 | starts in any cold |
| Bio Diesel | 256 | 13 | 13 | wear x0.8, cold start x3 |
| Light Fuel | 320 | 14 | 14 | |
| Naphtha | 320 | 22 | 20 | knocks easily |
| Gasoline | 1 600 | 28 | 26 | knocks easily |
| High Octane Gasoline | 3 200 | 34 | 40 | resists knocking |
| Ethanol | 192 | 24 | 29 | resists knocking |
| Methanol | 64 | 26 | 31 | resists knocking |
| Heavy Fuel | 240 | 10 | 10 | wear x3, cold start x4 |
| Sulfuric Light Fuel | 240 | 14 | 14 | wear x3 |

Hover a fuel bucket to see its numbers. Keep one fuel in the engine at a time.

## Cylinders

![](item:wfcore:engine_cylinder_set) One set per cylinder, or one for a whole portable: 6 plates and 1 rod of the material, with a hammer and file.

| material | heat °C | pressure | life | special |
|---|---:|---:|---:|---|
| Bronze | 250 | 300 | 1 h 30 | |
| Steel | 400 | 700 | 4 h | |
| Stainless Steel | 500 | 900 | 6 h | |
| Titanium | 650 | 1 200 | 8 h | |
| Tungsten Steel | 900 | 1 600 | 16 h | |
| Aluminium | 350 | 500 | 3 h | needs no coolant |
| Cobalt Brass | 350 | 600 | 3 h 20 | needs no lubricant |
| Invar | 400 | 600 | 3 h 20 | +15 % energy from fuel, **knock wear x3** |
| Magnalium | 350 | 700 | 1 h 20 | +30 % revs: more power, more fuel burned |
| Ultimet | 600 | 900 | 6 h | ignores dirty fuel wear |
| Tungsten Carbide | 1 000 | 1 200 | 32 h | **shatters** when KNOCK shows over 50 |

- Life is running time in good conditions. Overheating and overpressure shorten it.
- Water or lubricant can be dropped only if **every** fitted set does without it.
- Bronze cannot take diesel at the large engine's default 2.00 mB. Use 1.20 or less.

### Changing sets by hand

Switch the engine off and let it stop. Stand beside the bank, look at a cylinder cover within 5 blocks, pick an action (hold **Left Alt** + scroll) and press **G**. You can **Fit**, **Swap** or **Take out** a set from your inventory. Portables use the SET slot.

## Site and climate

Small and Large engines read their site when the structure forms. Hover **BLOCK** or the timing to see what it does. Portables only feel the cold.

| site | knock starts | power | also |
|---|---|---|---|
| Hot, above 25 °C | 1 degree earlier per 15 °C: 2 in a desert, 3 in the Nether | | block runs hotter by the extra air temperature |
| Cold, below 5 °C | 1 degree later per 10 °C | -3 % | must crank |
| Humid: jungle, swamp | 1 degree later | -2 % | |

- Lower or raise the **safe start** timings by the same degrees. A new engine sets itself to what diesel stands on its site.
- Hot base: ethanol, methanol and high octane resist knocking. Cold or humid base: naphtha and gasoline get easier.

### Cold start

Below 5 °C an engine must crank before it fires (about 2 seconds with diesel at -5 °C, longer when colder). A block still at 60 °C or more fires at once.

## Trouble

**Blown cylinder.** A worn out or shattered set bursts with a bang. No blocks break. The set is lost and the other cylinders wear 25 % faster per lost one.

1. Put one casing of the engine's own kind in the input bus and press **REPAIR**.
2. Or, with the engine stopped, use **Repair** on the cylinder by hand, casing in your inventory.
3. Fit a new set.

Portables only need a new set.

**Seized engine.** At 600 °C it smokes and sounds an alarm. At 800 °C it explodes in flames and the controller (or whole portable) is lost, with its cylinders. Press STOP and fix the water.

**Never break the structure above 600 °C.** That loses the engine too.

| problem | check |
|---|---|
| NO FUEL | tank or pipe empty, or a fluid that is not in the table |
| no power, no lamp | no sets fitted, or STOP pressed |
| KNOCK | lower the timing |
| quick wear | oil, water, pressure limit, dirty fuel |
| low output | late timing, maintenance problems, cold site |

Send the power on with [Power lines](power-lines.md) or [AC power](ac-power.md). Other generators: [Steam turbines](steam-turbines.md), [Gas turbines](gas-turbines.md).

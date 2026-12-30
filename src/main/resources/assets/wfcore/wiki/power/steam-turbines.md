---
title: Steam turbines
summary: Turn four grades of steam into power. Small one in the steam age, big one at MV.
icon: wfcore:steam_turbine
items: [wfcore:heat_bed_brick, wfcore:fire_pit_cover, wfcore:heat_bed_steel, wfcore:heat_bed_oil, wfcore:heat_bed_electric, wfcore:boiler_small, wfcore:boiler_bronze, wfcore:boiler_steel, wfcore:boiler_titanium, wfcore:boiler_tungstensteel, wfcore:heat_superheater, wfcore:steam_turbine_small, wfcore:steam_turbine, wfcore:small_turbine_rotor, gtceu:turbine_rotor, wfcore:steam_main]
keywords: [boiler, heating bed, fire pit, cover, firebox, turbine, rotor, steam grade, high pressure, superheated, supercritical, overspeed, lubricant, valve, bearings]
priority: 20
---
# Steam turbines

Steam spins rotors on one shaft. A good turbine has the right rotors, the right amount of steam, and somewhere for the power to go.

| | ![](item:wfcore:steam_turbine_small) Small | ![](item:wfcore:steam_turbine) Staged (big) |
|---|---|---|
| tier | steam age | MV |
| rotors | 2 small: high, low | 4 large: critical, super, high, low |
| care | none | lubricant, maintenance |

Build the small one first. It is also an ingredient of the big one.

## Building

| | Small | Big |
|---|---|---|
| size, width x depth x height | 3 x 5 x 3 | 15 x 5 x 5 |
| casing | ![](item:gtceu:steam_machine_casing) Steam Machine Casing | ![](item:gtceu:steel_turbine_casing) Magnalium Turbine Casing |
| fluid input hatches | 1 to 2 | 1 to 6 |
| fluid output hatches | 0 to 2 | 1 to 6 |
| energy output hatches | 1 to 4 | 1 to 4 |
| maintenance hatch | no | 1 |

- Hatches replace casings in the **bottom layer** only. The shape has open air inside: check the multiblock preview.
- Input hatches take steam, and Lubricant on the big one. Each fluid needs its own hatch.
- Output hatches take spare exhaust and Distilled Water. Without room, exhaust is lost.
- Energy hatches must take the whole output. See Overspeed below.

## Steam grades

| steam | EU per mB | where from |
|---|---:|---|
| Steam | 0.5 | any boiler, turbine exhaust |
| High Pressure Steam | 2 | Steel Boiler and better, Heat Recovery Boiler on a [gas turbine](gas-turbines.md), [RBMK](rbmk.md) |
| Superheated Steam | 8 | Tungstensteel Boiler, Superheater, reactors such as [MAGNOX](magnox.md) |
| Supercritical Steam | 32 | late reactors |

- Exhaust is the next lower grade: 1 mB in gives 3 mB out, holding 3/4 of the energy.
- Inside a turbine the exhaust feeds the next rotor by itself. You only feed what is missing.
- A slot with no rotor passes that steam to the output hatches. You can use it in another turbine.
- The last rotor turns plain Steam into Distilled Water. 80 % of the water comes back.
- The ![](item:wfcore:steam_main) Steam Main moves the three upper grades, up to 64 000 mB/t. It does not carry plain Steam.

## Heating beds and boilers

A boiler has no fire of its own. It stands on a heating bed, middle on middle. Beds are square and take hatches in their upper layer; the Fire Pit has none. The boiler is a drum with a round top: hatches go on its flat sides, below the round part.

| heating bed | size | tier | burns | most heat, EU/t |
|---|---|---|---|---:|
| ![](item:wfcore:heat_bed_brick) Fire Pit | 3 x 3 x 2 | steam age | solid fuel | 96 |
| ![](item:wfcore:heat_bed_steel) Steel | 5 x 5 x 2 | steam age | solid fuel | 960 |
| ![](item:wfcore:heat_bed_oil) Oil-Fired | 5 x 5 x 2 | LV | creosote, oil, liquid fuels | 3 200 |
| ![](item:wfcore:heat_bed_electric) Electric | 5 x 5 x 2 | HV | 4 096 EU/t, a tenth is lost | 3 686 |

| boiler | size | best steam | most heat used, EU/t |
|---|---|---|---:|
| ![](item:wfcore:boiler_small) Small Bronze | 3 x 3 x 4 | Steam | 96 |
| ![](item:wfcore:boiler_bronze) Bronze | 5 x 5 x 6 | Steam | 400 |
| ![](item:wfcore:boiler_steel) Steel | 5 x 5 x 6 | High Pressure | 900 |
| ![](item:wfcore:boiler_titanium) Titanium | 5 x 5 x 6 | High Pressure | 1 600 |
| ![](item:wfcore:boiler_tungstensteel) Tungstensteel | 5 x 5 x 6 | Superheated | 3 200 |
| ![](item:wfcore:heat_superheater) Superheater | 5 x 5 x 6 | High Pressure in, Superheated out | 900 |

- **Fire Pit:** a ring of coke oven bricks around a campfire. Fuel goes into the controller. Slide the ![](item:wfcore:fire_pit_cover) cover to let in more or less air: right-click opens it, sneak-right-click shuts it.
- **Primitive Alloyer:** ![](item:wfcore:primitive_alloyer) stands on a bed like a boiler. Fire Pit = normal speed, other beds up to 4x. Fire out: the melt waits.
- **Large Blast Furnace:** ![](item:wfcore:large_blast_furnace) one stack on a bed, up to two more on beds beside it. Speed adds up: Fire Pit x1, Steel x1.5, Oil x2, Electric x3.
- **Watch the heat:** alloyer and furnace want the temperature in the green band. Below it: slower. Above it: up to 40 % of the metal turns to slag, and crushing slag gives back half.
- **Smoke needs a way out.** Under a roof, the alloyer and every blast furnace chimney need a clear way up to the open sky: a hole, or a shaft, sideways bends are fine. Bars and fences let smoke through; glass, slabs, stairs and shut doors do not. Without one, smoke gathers under the roof and comes down until everyone without a mask coughs and slows. Stay low, open a flue, or wait: it clears in about 20 seconds once the fire is out. A very large hall does not fill.
- **No two beds burn alike.** A Fire Pit, Steel or Oil bed is a little off at every step, each in its own way: in temperature, and by up to 8 % in heat for a boiler. Fully open it makes its full heat. It depends on where the controller stands, so rebuilding on the same spot changes nothing. Set it by the dial, not from memory. A Fire Pit flickers too much to ever be perfect; an Electric bed holds the exact temperature you set.

| metal | best at, °C |
|---|---:|
| Brass | 900 to 1050 |
| Bronze | 950 to 1100 |
| Red Alloy | 1080 to 1230 |
| Steel | 1400 to 1550 |

### Height

Deep down the air presses harder and water boils worse. A boiler reads its height when the structure forms. Hover the STEAM dial to see it.

| boiler stands | steam from the same heat |
|---|---:|
| up to 10 blocks below the natural ground | normal |
| 20 blocks below | -3 % |
| 35 blocks below | -7.5 % |
| 60 blocks or more below | -15 % |
| on a hill, 50 blocks above the sea | +2.5 % |
| 80 blocks or more above the sea | +5 % |

- Digging a pit or adding a roof changes nothing: the original ground counts, also inside a mountain.
- Steam travels in pipes. The boiler can stand outside and the turbine below.
- Superheaters do not care, nor do boilers outside the Overworld.

### Working one

- The knob picks a weaker steam. The heat used stays the same.
- Set the bed no higher than the boiler can use. Unused heat is wasted fuel: stored heat leaks away all the time and the fire burns on to replace it. A full bed loses about 16 EU/t, one cover step of a Fire Pit. Shut a bed you do not need.
- **Steam must have somewhere to go.** A blocked boiler builds pressure, sounds an alarm and bursts.
- A running boiler glows dull red at the bottom. The brighter it gets, the closer it is to bursting.

## Rotors

Small turbines take **Small Turbine Rotors** only. The big one takes the normal GregTech turbine rotors.

- Small rotor: crafting grid, 4 plates + 1 rod of the metal, hammer and file.
- Big rotor at MV (Iron, Bronze, Brass, Wrought Iron, Invar, Steel): assembler, 8 turbine blades + Long Magnalium Rod.
- **Hover a rotor.** It lists the best steam flow for each grade and the EU/t that gives.

The metal sets rotor power and efficiency. Power sets the best flow. Efficiency sets how much work reaches the shaft.

Best flow in mB/t at 100 % rotor power:

| slot | Small | Big |
|---|---:|---:|
| Supercritical | | 43 |
| Superheated | | 130 |
| High Pressure | 80 | 390 |
| Steam | 240 | 1 170 |

- Small rotor: flow grows **in step** with power. 150 % power wants 1.5 x the steam.
- Big rotor: flow grows with power **cubed**. 150 % wants 3.4 x, 200 % wants 8 x.
- Same metal in every slot: each rotor's exhaust matches the next rotor.
- A huge rotor on little steam makes almost nothing. Pick the metal to fit your supply.

### Matching flow

| steam fed, share of best | power made |
|---:|---:|
| 50 % | 25 % |
| 75 % | 56 % |
| 100 % | 100 % |
| 120 % | 90 % |
| 150 % | 75 % |

Too much steam costs more and gives **less**.

### Special rotors

| metal | good | bad |
|---|---|---|
| Aluminium | spins up fast (inertia -60 %) | less overspeed reserve (-10 %) |
| Invar | no penalty within 20 % of best flow | flow -15 % |
| Magnalium | flow +40 % | wears 3 x as fast |
| Ultimet | wears 60 % slower | flow -10 % |
| Tungsten | slow to run away (inertia +200 %), more flame in gas turbines | slow to spin up, flow -10 % |
| Tungsten Carbide | wears 50 % slower | overspeed reserve -10 %, shatters when it fails |

### Swapping rotors

- Stop the turbine and let the shaft stop, below 150 rpm. It coasts for about 6 minutes.
- Use the slots in the window, or the probe: look at a rotor section, hold **Left Alt** and scroll to pick, **G** to use.
- Probe actions: Fit, Swap, Take out. The new rotor comes from your inventory.

## Running it

1. Fit rotors and fill the input hatches.
2. Press **START**.
3. Raise the valve with **VALVE +**. It starts at 0 %. 100 % is the best flow. The limit is 150 %.
4. Wait for spin-up. Power flows from 2 100 rpm. Heavy rotors take longer.

| control | what it does |
|---|---|
| SPEED, VALVE dials | shaft rpm, inlet valve |
| STEAM dial (small) | steam used |
| BEARINGS dial (big) | bearing wear |
| VALVE - / VALVE + | 10 % steps |
| START / STOP | opens or closes the stop valve |
| REPACK (big) | resets bearing wear |
| slot gauges | needle in the middle = matched. Hover for numbers: gold is too little, red too much |

| lamp | meaning |
|---|---|
| OVERSPEED | close the valve now |
| WORN | a rotor is 90 % worn |
| NO OIL (big) | no Lubricant |
| BEARINGS (big) | bearings 70 % worn |
| VENTING | spare exhaust is being lost |
| NO ROTOR | no rotors, or steam waits for an empty slot |

## Lubricant and maintenance (big only)

- Uses 1 mB of Lubricant per second while turning.
- Dry bearings fail after about 7 minutes at generating speed. That destroys the turbine.
- **REPACK** needs a stopped shaft and 1 000 mB of Lubricant in an input hatch.
- Each open maintenance problem takes 10 % off the power.

## Climate

The site is read when the structure forms. Hover the SPEED dial to see what it does.

| site | power | also |
|---|---:|---|
| Hot, above 25 °C | -3 % | only 70 % of the water comes back instead of 80 % |
| Cold, below 5 °C | +3 % | spin-up takes longer: +20 % at -5 °C |

## Overspeed

If the energy hatches cannot take the power, the shaft speeds up.

| rpm | |
|---:|---|
| 2 100 | normal generating speed |
| 3 450 | warning. Rotors wear much faster |
| 4 050 | **burst** |

- A burst explodes, starts fires and destroys the controller. Rotors are thrown or dropped.
- Bearings at 100 % wear do the same.
- Do not break the structure while a warning is on: that loses the turbine too.
- To stay safe: add up the EU/t of your rotors, fit enough energy hatches, and use the power. See [Power lines](power-lines.md).

## Worn rotors

Rotors wear while turning, faster with more speed and steam. A fully worn rotor flies off with a small blast and the turbine stops. Replace it when **WORN** lights.

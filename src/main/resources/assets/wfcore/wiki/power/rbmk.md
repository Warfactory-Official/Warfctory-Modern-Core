---
title: RBMK reactor
summary: A large reactor you design yourself, column by column. High output, real danger.
icon: wfcore:rbmk
items: [wfcore:rbmk, wfcore:rbmk_casing, wfcore:rbmk_fuel_channel, wfcore:rbmk_steam_channel, wfcore:rbmk_control_rod, wfcore:rbmk_auto_rod, wfcore:rbmk_moderator, wfcore:rbmk_reflector, wfcore:rbmk_absorber, wfcore:rbmk_cooler, wfcore:rbmk_irradiation_channel, wfcore:rbmk_blank, "#wfcore:rbmk_rod", wfcore:rbmk_spent_fuel]
keywords: [rbmk, reactor, nuclear, control rod, graphite, xenon, az-5, scram, irradiation, meltdown, steam]
priority: 20
---
# RBMK reactor

You choose its shape and what each column does. It boils water to steam for [steam turbines](steam-turbines.md). See also [Generating power](generating-power.md).

Build it at EV, after you can run a [MAGNOX](magnox.md). A bad design melts down.

## Building it

- The core is a set of **columns**, each 4 identical blocks high.
- Any outline from 3 x 3 to 15 x 15. No holes.
- One block of RBMK Casing all round, corners too, 4 high. No roof.
- The controller sits in the wall, second block up, with a column right behind it.
- Hatches go in the **lowest row of the wall only**.

| hatch | count |
|---|---|
| fluid input (water) | 1 to 6 |
| fluid output (steam) | 1 to 6 |
| maintenance | 1 |
| item input bus | 0 to 4 (irradiation only) |
| item output bus | 0 to 4 (irradiation only) |

## Columns

| column | does |
|---|---|
| ![](item:wfcore:rbmk_fuel_channel) Fuel Channel | holds one fuel rod |
| ![](item:wfcore:rbmk_steam_channel) Steam Channel | boils water with its heat |
| ![](item:wfcore:rbmk_control_rod) Control Rod | you move it; blocks neutrons when in |
| ![](item:wfcore:rbmk_auto_rod) Automatic Control Rod | moves itself by its own heat: fully out at 200 °C, fully in at 800 °C |
| ![](item:wfcore:rbmk_moderator) Graphite Moderator | slows neutrons, which makes fuel use them twice as well |
| ![](item:wfcore:rbmk_reflector) Neutron Reflector | sends neutrons back |
| ![](item:wfcore:rbmk_absorber) Boron Absorber | stops neutrons and warms up |
| ![](item:wfcore:rbmk_cooler) Cooler | cools a 5 x 5 area around itself, needs no fluid |
| ![](item:wfcore:rbmk_irradiation_channel) Irradiation Channel | changes items with neutrons |
| ![](item:wfcore:rbmk_blank) Structural Column | filler |

Columns at the edge of the core cool faster than those inside.

## Neutrons

- A fuel rod sends neutrons in **four straight lines** (no diagonals), up to **5 columns** far.
- A line ends at the next fuel rod, an absorber, a gap, a reflector, or a control rod that is fully in.
- A control rod partly out lets part of them through.
- Empty fuel channels and most other columns let them pass.
- Graphite and control rods only matter on the lines **between** fuel rods.

> **Put a control rod on every line between fuel rods you want to be able to stop.**
> Fuel rods with only graphite between them keep each other running, even after AZ-5.

This only shows the rule, it is not a finished core (F fuel, C control, S steam):

| F | C | F |
|:-:|:-:|:-:|
| C | S | C |
| F | C | F |

The layout in the structure preview is safe to copy: AZ-5 stops it. Only four of its fuel pairs have graphite alone between them, too few to keep it running.

## Fuel rods

| rod | made from (plus 2 Stainless Steel plates) | strength | rod melts at | RAD/s |
|---|---|---|---:|---:|
| ![](item:wfcore:rbmk_fuel_natural_uranium) Natural Uranium | 7 U-238 dust | weak | 2865 °C | 1 |
| ![](item:wfcore:rbmk_fuel_leu) Low Enriched Uranium | 6 U-238 + 1 U-235 | mild | 2865 °C | 2 |
| ![](item:wfcore:rbmk_fuel_thorium) Thorium | 7 Thorium dust | levels off; peaks mid life | 3350 °C | 1 |
| ![](item:wfcore:rbmk_fuel_plutonium) Plutonium | 6 U-238 + 1 Pu-239 | strong, hot | 2744 °C | 8 |
| ![](item:wfcore:rbmk_fuel_mox) MOX | 6 Pu-239 + 1 U-235 | strong, hot | 2815 °C | 6 |
| ![](item:wfcore:rbmk_fuel_source) Radium-Beryllium Source | 6 Beryllium + 1 Radium | starts the reaction | 700 °C | 3 |

- **Nothing starts without a source rod.** It goes in a fuel channel.
- A rod is used up after about 6.1 million neutrons. At a flux of 100 that is about 50 minutes; lower flux lasts longer.
- A used up rod becomes a ![](item:wfcore:rbmk_spent_fuel) Spent RBMK Rod (40 RAD/s). There is no way to reuse it.
- Rods are heavy and carried in both arms. They go in from the top by hand or with the [rod crane](rod-crane.md), never through buses. See [handling rods](magnox.md#handling-rods).
- To load by hand, stand on the core, look at a fuel channel and use the probe (Left Alt + scroll, then G). Open the lid, move the rod, close the lid.
- Every fuel channel has its own **lid**. The probe shows the rod under a closed one. The crane opens only the lid it needs and lets it close again.
- **An open lid over burning fuel irradiates everybody above the core**, more the closer they stand. Close lids you do not need and wear protection.

## First start

1. Fill the input hatches with water or distilled water and give the outputs somewhere to go.
2. Open the window: every control rod starts fully in.
3. Sort your control rods into colour groups (click one on the map).
4. Load the fuel, then the source.
5. Raise one group a step at a time. Watch heat and flux, and wait between steps: rods need about 18 seconds for full travel.
6. Steam starts when steam channels pass the boiling point.

## The control window

| item | use |
|---|---|
| map | hover a column for heat, rod position, fuel left, flux and xenon |
| HEAT / RODS / FUEL / FLUX / XENON | choose what the map shows |
| HEAT, FLUX, STEAM dials | hottest column, neutrons burned, steam EU/t |
| chart | heat over the last minute |
| five levers, + and - | move a colour group by 10 % (100 % = fully out) |
| AZ-5 | drive all rods in; press again to return them to the levers |
| → °C plate | how hot the core would get if you pressed AZ-5 now |
| STEAM / HIGH PRES. / SUPERHEAT / SUPERCRIT. | click to change the steam grade |

| lamp | lights when |
|---|---|
| HEAT | hottest column at 1000 °C or more |
| AZ-5 RISK | pressing AZ-5 would reach 1000 °C (amber) or 1500 °C (red) |
| FEW RODS | if the water were lost now, AZ-5 could not save the core |
| XENON | average xenon 50 % or more |
| NO STEAM | no water left, or no room for the steam: power rises |
| ROD SPENT | a used up rod is still in |
| RODS IN | AZ-5 is pressed |

The window opens from the controller. To see it on a wall, use a USB Stick on the controller, then on a Control Screen: the screen shows the same five views and has keys for the rod groups, START and STOP.

## Size and power

Steam EU/t of good cores, control rods out:

| core | fuel | FEW RODS dark | FEW RODS lit |
|---|---|---:|---:|
| example, 9 x 9 | Low Enriched Uranium | 4 000 | |
| 9 x 9 | Low Enriched Uranium | 14 000 | 16 000 |
| 9 x 9 | Plutonium, MOX | 22 000 | 25 000 to 30 000 |
| 15 x 15 | Low Enriched Uranium | 27 000 | 39 000 |
| 15 x 15 | Plutonium, MOX | 43 000 | 65 000 |
| 15 x 15, no control rods at all | MOX | | over 110 000 |

Power grows with the number of fuel rods that see each other. The core takes half a minute or more to warm up.

## Steam grades

| grade | steam channel boils above | EU per mB |
|---|---:|---:|
| Steam | 100 °C | 0.5 |
| High Pressure Steam | 300 °C | 2 |
| Superheated Steam | 450 °C | 8 |
| Supercritical Steam | 600 °C | 32 |

Better steam needs a hotter core. Put steam channels next to fuel.

## Normal running

- **Xenon** builds up in rods that get little neutrons (under about 25 flux) and weakens them. It burns away in busy rods.
- Automatic rods hold heat down by themselves.
- Keep the maintenance hatch clean: each problem cuts cooling and boiling by 10 %.

## Stopping: AZ-5

The big **AZ-5** button sits on the front above the controller (the probe calls it SCRAM). It is also in the window.

- Manual control rods have **graphite tips**. Near the end of their travel, power **goes up** for a moment before it falls. This also happens when a lever drives a rod in from far out.
- A hot core, or many rods far out, can be pushed past the limit. Check the → °C plate first.
- AZ-5 takes about 18 seconds from fully out.
- **Without water the power rises** within 5 seconds, while nothing carries the heat away. Press AZ-5 at once.
- **FEW RODS dark: AZ-5 saves the core** if you press it within 10 seconds. You then have about 3 minutes or more to bring the water back.
- **FEW RODS lit: it does not.** Too much fuel still feeds other fuel past your control rods. A strong core melts 30 to 60 seconds after the water stops, whatever you press. Put control rods on more lines, use weaker fuel or add coolers.
- AZ-5 only cuts lines that have a control rod on them.
- To stop for good, take the rods out too.

## Meltdown

| column heat | what happens |
|---:|---|
| 1000 °C | alarm and smoke; breaking the structure now destroys the reactor |
| 1500 °C | meltdown |

A meltdown is a huge explosion. Fuel columns turn to corium, the top of the core is thrown out, all rods are lost and the area is heavily irradiated. Corium melts downward and stays radioactive until dug out.

## Irradiation channel

Items come in through an item input bus and leave through an item output bus. It stops neutrons only while it holds an item that is not done.

| input | output | neutrons |
|---|---|---:|
| 3 Thorium dust | 1 Uranium 233 Billet (for [MAGNOX](magnox.md)) | 20 000 |
| 1 Uranium 238 dust | 1 Plutonium 239 dust | 40 000 |

Put graphite between the fuel and the channel. Fast neutrons count for only a fifth here.

## Radiation

- Rods in your arms irradiate you. Let the crane move used fuel.
- Corium gives 150 RAD/s when carried and irradiates the area where it lies.
- Armour with radiation protection lowers the dose, and a filtered gas mask helps against what you breathe in.

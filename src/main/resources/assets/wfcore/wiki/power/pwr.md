---
title: Pressurized Water Reactor
summary: A sealed reactor of the size you choose, with a 3D core you lay out yourself. Strong steady steam, fed by buses.
icon: wfcore:pwr
items: [wfcore:pwr, wfcore:pwr_casing, wfcore:pwr_fuel_channel, wfcore:pwr_control_channel, wfcore:pwr_coolant_channel, wfcore:pwr_heat_exchanger, wfcore:pwr_heat_sink, wfcore:pwr_reflector, wfcore:pwr_neutron_source, wfcore:pwr_rod_meu, wfcore:pwr_rod_heu235, wfcore:pwr_rod_mep, wfcore:pwr_rod_mox, wfcore:pwr_rod_thorium, wfcore:pwr_spent_meu, wfcore:pwr_spent_heu235, wfcore:pwr_spent_mep, wfcore:pwr_spent_mox, wfcore:pwr_spent_thorium]
keywords: [heavy water, sodium, pwr, pressurized, pressurised, reactor, nuclear, fuel channel, control rod, heat exchanger, coolant, scram, meltdown, steam, size]
priority: 20
---
# Pressurized Water Reactor

You fill a closed vessel with channels of your choice. It makes **Superheated Steam**, not EU. With water the steam comes out of the reactor, with other [coolants](#coolants) out of a [Coolant Heat Exchanger](coolant-heat-exchanger.md). Feed the steam to [steam turbines](steam-turbines.md). See also [Generating power](generating-power.md).

Build it at EV, after a [MAGNOX](magnox.md). The example core makes 14 000 EU/t of steam, about six times a MAGNOX.

## Building it

A box, **5 to 16 blocks** in each direction, walls included. Width, height and depth are free of each other: flat, tall and long boxes all work. The structure preview in your recipe viewer shows the middle size, 9 wide, 7 high, 7 deep.

- Walls and floor are ![](item:wfcore:pwr_casing) PWR Casing. The controller is in the middle of the front, second layer. If the width is even, either of the two middle blocks will do. A core block or empty space must be right behind it.
- Windows: Laminated Glass or casing. They start at the third layer and end two below the roof. On the side walls they keep one block from each corner post. On the front and back they fill the space beside the middle 3 blocks (4 if the width is even). A front 5 or 6 wide has none.
- The roof, the four upright corners and the block above the controller must be plain casing.
- Hatches go in the floor and the flat walls, not in windows.
- The reactor measures the box by itself. To change the size, rebuild the walls: the rods inside stay.

| hatch | count |
|---|---|
| item input bus (fuel) | 1 to 4 |
| item output bus (spent fuel) | 1 to 4 |
| fluid input (coolant) | 1 to 4 |
| fluid output (steam or hot coolant) | 1 to 8 |
| maintenance | 1 |

## The core

Everything inside the walls is core: 7 wide, 5 high and 5 deep in the middle size. Every block counts.

| block | does |
|---|---|
| ![](item:wfcore:pwr_fuel_channel) Fuel Channel | holds one fuel rod |
| ![](item:wfcore:pwr_control_channel) Control Channel | its rod stops the lines that pass through it |
| ![](item:wfcore:pwr_coolant_channel) Coolant Channel | takes heat out of the hull and makes steam |
| ![](item:wfcore:pwr_heat_exchanger) Heat Exchanger | moves heat from the core to the hull |
| ![](item:wfcore:pwr_heat_sink) Heat Sink | lets the core hold 5 % more heat in the middle size, less in a larger core |
| ![](item:wfcore:pwr_reflector) Neutron Reflector | sends neutrons back: counts as two fuel channels |
| ![](item:wfcore:pwr_neutron_source) Neutron Source | starts the reaction, you need at least one |

- Fuel looks along **six straight lines**: left, right, up, down, front, back. A line that reaches fuel or a reflector adds power.
- Other PWR blocks let the line pass. An **empty space ends it**, so leave no gaps.
- One control channel can stop **4 fuel channels**. With fewer, the window shows FEW RODS and SCRAM cannot stop the reactor.
- More fuel in one place gives far more power, and needs far more cooling.

Do not copy the core from the structure preview: it only shows where blocks may go. This one works in the 9 x 7 x 7 box (F fuel, R control, C coolant, X exchanger, H sink, S source). Each table is an upright slice seen from the front, its last row on the floor. First and fifth slice:

| | | | | | | |
|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| C | C | X | X | X | C | C |
| C | C | C | H | C | C | C |
| C | C | C | X | C | C | C |
| C | C | H | C | H | C | C |
| C | C | H | R | H | C | C |

Second and fourth slice:

| | | | | | | |
|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| F | C | F | F | F | C | F |
| X | C | C | C | C | C | X |
| F | C | X | R | X | C | F |
| F | H | H | C | H | H | F |
| F | F | C | F | C | F | F |

Middle slice:

| | | | | | | |
|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| R | C | F | F | F | C | R |
| C | R | C | X | C | R | C |
| C | H | C | S | C | H | C |
| H | C | F | R | F | C | H |
| X | F | H | F | H | F | X |

## Choosing a size

Good cores of each size with Medium Enriched Uranium, control rods out, hottest part at 50 %:

| box | core | fuel rods | steam EU/t |
|---|---|---:|---:|
| 5 x 5 x 5 | 3 x 3 x 3 | 12 | 1 600 |
| 7 x 7 x 7 | 5 x 5 x 5 | 24 | 11 800 |
| 9 x 7 x 7 | 7 x 5 x 5 | 28 | 15 700 |
| 16 wide, 5 high, 9 deep | 14 x 3 x 7 | 30 | 22 400 |
| 12 x 12 x 12 | 10 x 10 x 10 | 42 | 43 300 |
| 16 x 16 x 16 | 14 x 14 x 14 | 56 | 65 100 |

- A large core is **mostly coolant channels**. Fill it with fuel like a small one and it melts.
- From 7 x 7 x 7 up, twice the space gives less than twice the steam, so several middle-sized reactors make more than one huge one from the same blocks.
- Stronger fuel, held at the alarm limit with the control rods, gives about 40 % more in every size.
- Large vessels hold more heat but also make more. With this fuel and no cooling, the 5 x 5 x 5 box takes about 100 seconds from alarm to meltdown, all the others 30 to 45.
- Above about 20 000 EU/t use bigger fluid hatches: 65 000 EU/t is 8 100 mB of Superheated Steam a tick.

## Coolants

| coolant | power | cooling | leaves the reactor as |
|---|---|---|---|
| water or distilled water | normal | normal | Superheated Steam |
| Heavy Water | about 25 % more from the same rods | a bit better | Hot Heavy Water |
| Liquid Sodium | normal | best | Hot Liquid Sodium |

- Heavy water and sodium run in a **closed loop**: reactor, hot pipe, [Coolant Heat Exchanger](coolant-heat-exchanger.md), cold pipe, reactor. They are not used up.
- The vessel must be **filled** first: 500 mB per block inside the walls. The middle size takes 87 500 mB, the largest 1 372 000 mB. Fill a little more for the pipes.
- A half filled vessel cools half as well. Below 90 % the window shows COOLANT LOW.
- The reactor takes what is in the input hatch and keeps to it until the vessel is empty. Coolants never mix.
- To change coolant: **SCRAM**, then click the coolant gauge. The charge goes out, cold, through the output hatches. START closes the drain.
- Drain before you break the controller, or the charge is lost.
- The pumps move at most 100 000 EU/t of heat.
- Heavy Water: Distillery, circuit 5, 1 000 mB Distilled Water to 100 mB. Liquid Sodium: Extractor, 1 Sodium Dust to 144 mB.

Steam you get, after the exchanger. "Held at the limit" uses the strongest usable fuel with the control rods just far enough in to stay below the alarm.

| box | coolant | Medium Enriched Uranium, rods out | held at the limit |
|---|---|---:|---:|
| 5 x 5 x 5 | water | 1 600 | 2 300 |
| 5 x 5 x 5 | heavy water | 2 100 | 2 500 |
| 5 x 5 x 5 | sodium | 1 600 | 2 600 |
| 9 x 7 x 7 | water | 14 000 | 19 500 |
| 9 x 7 x 7 | heavy water | 17 500 | 21 200 |
| 9 x 7 x 7 | sodium | 13 600 | 22 700 |
| 16 x 16 x 16 | water | 65 000 | 91 500 |
| 16 x 16 x 16 | heavy water | 80 000 | 97 000 |
| 16 x 16 x 16 | sodium | 63 000 | 97 000 |

- **Sodium makes a meltdown worse**: a stronger blast and fire all around. Water against the vessel makes it worse again.

## Fuel rods

Example core, fed with one kind of rod:

| rod | made from (plus 2 Stainless Steel plates) | steam EU/t, control rods out | hottest part |
|---|---|---:|---:|
| ![](item:wfcore:pwr_rod_thorium) Thorium Mix | 4 Thorium + 1 U-235 | 11 400 | 41 % |
| ![](item:wfcore:pwr_rod_meu) Medium Enriched Uranium | 4 U-238 + 1 U-235 | 14 000 | 50 % |
| ![](item:wfcore:pwr_rod_mox) MOX | 4 U-238 + 1 Pu-239 | 21 000 | 75 % (alarm) |
| ![](item:wfcore:pwr_rod_mep) Reactor Grade Plutonium | 3 Pu-239 + 2 U-238 | 23 300 | 83 % (alarm) |
| ![](item:wfcore:pwr_rod_heu235) Highly Enriched Uranium | 4 U-235 + 1 U-238 | **melts** | |

- Keep the control rods 10 to 20 % in for MOX and Reactor Grade Plutonium. Highly Enriched Uranium needs 30 % or more: at 30 % it gives 19 400 EU/t.
- Rods burn **one after another**, but every loaded rod adds power. The input bus refills the reactor by itself.
- At 14 000 EU/t it uses about 20 rods an hour. Keep the input bus stocked.
- The reactor takes only the kind of rod it already holds. Press **EJECT** to change fuel.
- Rods are light enough for the inventory and work with buses and pipes.

## First start

1. Put coolant in the input hatch and give the steam, or the hot coolant, somewhere to go.
2. Put rods in the input bus. The control rods start fully in.
3. Open the window and pull the control rods out with **-10**, a step at a time.
4. Wait. The vessel is heavy: heat takes some minutes to settle after every change.

## The control window

| item | meaning |
|---|---|
| core map | one layer of the core, seen from above with the front at the bottom; the numbers below pick the layer, 1 is the floor. Point at a cell to see its block |
| CORE dial | heat in the fuel |
| HULL dial | heat in the vessel |
| FLUX, STEAM dials | neutrons, steam EU/t |
| BURNING | the rod in use and how much of it is left |
| coolant gauge | the coolant in use and how full it is. After SCRAM, click to drain |
| RODS | how far the control rods are in; the yellow mark is where they are going |
| -10, -1, +1, +10 | rods out for more power, in for less |
| EJECT | sends all rods to the output bus |

| lamp | lights when |
|---|---|
| HOT | core or hull at 70 % or more |
| NO COOLING | no coolant left, or no room for the steam or hot coolant |
| NO FUEL | no rods loaded |
| FEW RODS | too few control channels |
| VENTING | the relief valve is open |
| SCRAM | the button is pressed |

To see the PWR on a wall, use a USB Stick on the controller, then on a Control Screen. It shows one layer of the core at a time and has keys for the layer, the control rods, START and STOP.

## Stopping it: SCRAM

Press the red **SCRAM** button on the front above the controller, or the one in the window. All control rods go in within 5 seconds. The relief valve on top opens and blows off heat as steam, which is lost.

Press it again to pull it out. The rods return to where you set them.

For a normal stop, push the rods in with **+10** instead: the stored heat still becomes steam for your turbine.

## When cooling fails

1. NO COOLING lights when coolant stops or has nowhere to go. Heat climbs.
2. At **70 %** the alarm sounds, and the window counts the seconds to meltdown. **Breaking the structure now destroys the reactor.**
3. The example core gives you between 20 and 50 seconds. Strong fuel gives the least.
4. **SCRAM within 10 seconds of the alarm and it survives**, if every fuel channel is covered by control channels.
5. At 100 % it melts down: a large explosion, the fuel channels turn to corium and the area is irradiated.

A core that runs above 70 % all the time sounds the alarm all the time, and leaves you less time. Each open maintenance problem cuts cooling by 10 %.

## Radiation

| carried item | RAD/s |
|---|---:|
| fresh rod | 2 |
| spent rod | 30 |

Let buses move spent rods. Armour with radiation protection lowers the dose.

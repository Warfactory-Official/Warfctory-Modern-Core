---
title: Chicago Pile
summary: A block of graphite that turns uranium into plutonium. The first reactor you can build. Makes no power.
icon: wfcore:chicago_pile
items: [wfcore:chicago_pile, wfcore:pile_graphite, wfcore:pile_brick, wfcore:pile_fuel_port, wfcore:pile_vent_port, wfcore:pile_control_port, wfcore:pile_loader, wfcore:pile_vent, wfcore:pile_control_drive, wfcore:pile_rod_natural_uranium, wfcore:pile_rod_plutonium239, wfcore:pile_rod_reactor_grade, wfcore:pile_rod_waste, wfcore:pile_rod_thorium, wfcore:pile_rod_thorium_fuel, wfcore:pile_rod_inert, wfcore:pile_rod_source]
keywords: [chicago pile, pile, graphite, breeder, breeding, plutonium, thorium, nuclear, reactor, scram, graphite fire, air]
priority: 14
---
# Chicago Pile

You push rods through channels in the graphite. Neutrons turn them into something better, and later into something worse. The skill is to push each rod out in time.

It makes **no power**. Use it at MV to get plutonium and uranium-235 for other reactors. See also [Generating power](generating-power.md).

## Building it

The body is a box, **5 to 15 blocks each way**. Each side can differ. The structure preview shows one of 7 by 7 by 7. Loaders, vents and rod drives stand on the outside.

You choose where the channels run:

| channel | runs | put a port | and outside |
|---|---|---|---|
| fuel | front to back | ![](item:wfcore:pile_fuel_port) in the front and in the back | ![](item:wfcore:pile_loader) a loader before the front one |
| air | side to side | ![](item:wfcore:pile_vent_port) in both sides | ![](item:wfcore:pile_vent) a vent on the right side, seen from the front |
| control rods | down from the top | ![](item:wfcore:pile_control_port) in the top | ![](item:wfcore:pile_control_drive) a drive on it |

- You need at least one of each. Fill the rest of the inside with ![](item:wfcore:pile_graphite) graphite.
- Channels can not cross. A simple rule that always works: fuel in every second column and row, air and control rods in the ones between.
- No channel can run along an edge, or where the SCRAM button sits.
- An air channel cools the fuel channels in its own row and in the rows next to it.
- The controller is in the bottom row of the front, anywhere but the corners. The SCRAM button sits two above it and one to the left.
- Take a loader and its ports out, or add some, whenever you like. The other channels keep their rods.
- Hatches replace ![](item:wfcore:pile_brick) Pile Shell Brick. The four upright corners, the top edge and the brick behind the SCRAM button must stay brick.

| hatch | count |
|---|---|
| item input bus (rods) | 1 or 2 |
| item output bus (rods) | 1 or 2 |
| fluid input (air) | 1 or 2 |
| maintenance | 1 |

## Which size?

Control rods out, uranium in every slot but the sources:

| body | channels | uranium rods | time to plutonium | air per second | fire without air |
|---|---:|---:|---|---:|---|
| 5 by 5 by 5 | 4 | 16 | 9 minutes | 100 mB | after 2 minutes |
| 7 by 7 by 7 | 9 | 54 | 4 minutes | 400 mB | after 45 seconds |
| 11 by 11 by 11 | 25 | 250 | 4 minutes | 1600 mB | after 45 seconds |
| 15 by 15 by 15 | 49 | 686 | 5 minutes | 3600 mB | after 45 seconds |

A bigger pile makes more in one go, not faster.

## Rods

A channel holds one rod for each block of depth. Rods change while they sit in the reaction:

| rod | becomes | time, control rods out |
|---|---|---|
| ![](item:wfcore:pile_rod_natural_uranium) Natural Uranium | Plutonium-239 | about 4 minutes |
| ![](item:wfcore:pile_rod_plutonium239) Plutonium-239 | Reactor-Grade Plutonium | **about 30 seconds** |
| ![](item:wfcore:pile_rod_reactor_grade) Reactor-Grade Plutonium | Nuclear Waste | about 40 seconds |
| ![](item:wfcore:pile_rod_thorium) Thorium | Bred Thorium Fuel | about 6 minutes |
| ![](item:wfcore:pile_rod_thorium_fuel) Bred Thorium Fuel | Nuclear Waste | about 1 minute |

- Nothing happens without a ![](item:wfcore:pile_rod_source) **Neutron Source** rod. One is enough while the control rods are out. Put one in each column if you want to use the control rods, because they separate the columns. Sources never wear out.
- ![](item:wfcore:pile_rod_inert) Inert rods do nothing. Use them to push the last rods out.
- Put finished rods in a **centrifuge**: Plutonium-239 gives plutonium, Bred Thorium Fuel gives uranium-235.
- Nuclear Waste runs six times hotter than uranium. Push it out.

## First load

1. Put compressed **Air** in the input hatch and keep it coming: 100 mB per second for each vent.
2. Put neutron sources and uranium rods in the input bus. Rods go in the order they lie in the bus.
3. Look at a loader with your probe and choose **Push one rod**. Repeat until the channel is full, then do the next one.
4. The control rods start pulled out, so rods begin to change as soon as a source is in. To load in peace, press SCRAM first.

## Getting the plutonium out

All rods of a pile finish at about the same time, and good plutonium spoils fast. So:

1. Watch the bars in the control window.
2. When the first ones turn into plutonium, press **SCRAM**. Rods stop changing.
3. Go to the loaders with your probe. **Push one rod** takes the next rod from the input bus and moves the last one to the output bus. **Push all rods out** empties the channel.
4. Press the button again to go on.

## The control window

| item | meaning |
|---|---|
| map | the front of your pile: channels with heat and the rod that comes out next, control rods in grey, air in blue; click a channel to choose it |
| row of slots | the rods of that channel, front to back; the bar shows how far each has changed |
| HEAT, AIR, FLUX | hottest channel, air in the vents, neutrons |
| RODS | control rods; -10 pulls them out and breeds faster, +10 slows it down |

| lamp | lights when |
|---|---|
| HOT | a channel is above 600 °C |
| FIRE | the graphite burns |
| NO AIR | the vents run low, red when empty |
| NO SOURCE | no neutron source in the pile |
| WASTE | a waste rod is still inside |
| SCRAM | the button is pressed |

To see the pile on a wall, use a USB Stick on the controller, then on a Control Screen. It shows the front by heat, rods or flux, and has keys for the control rods, START and STOP.

## Graphite fire

With air, a uranium pile stays below 150 °C. **Without air it catches fire in about 45 seconds.** Always keep a tank of air in front of the hatch.

1. Above 800 °C the graphite burns. Smoke, flames and an alarm.
2. **You have 30 seconds.** Press SCRAM and get air flowing: the fire goes out.
3. After 30 seconds the air feeds the fire. Nothing stops it now. Run.
4. After one minute the pile collapses: explosion, corium and heavy radiation.

Breaking the pile while it burns makes it collapse at once.

## Radiation

| carried rod | RAD/s |
|---|---:|
| Natural Uranium, Thorium | 1 or less |
| Neutron Source | 3 |
| Plutonium-239, Bred Thorium Fuel | 4 |
| Reactor-Grade Plutonium | 6 |
| Nuclear Waste | **60** |

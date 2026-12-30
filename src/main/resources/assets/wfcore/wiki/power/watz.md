---
title: Watz Reactor
summary: A tall reactor of stacked segments with no control rods. Very strong, makes Supercritical Steam and radioactive mud.
icon: wfcore:watz
items: [wfcore:watz, wfcore:watz_pump, wfcore:watz_element, wfcore:watz_cooler, wfcore:watz_pellet_uranium, wfcore:watz_pellet_enriched_naquadah, wfcore:watz_pellet_naquadria, wfcore:watz_pellet_plutonium, wfcore:watz_pellet_boron, wfcore:watz_pellet_lead, wfcore:watz_pellet_depleted]
keywords: [watz, reactor, nuclear, pellet, segment, stack, coolant pump, mud, supercritical, naquadah, naquadria, boron, absorber, scram, meltdown]
priority: 20
---
# Watz Reactor

You stack equal segments into one tall reactor. It makes **Supercritical Steam**, not EU. Feed the steam to [steam turbines](steam-turbines.md). See also [Generating power](generating-power.md).

Build it at IV, after a [PWR](pwr.md). Three full segments make about 88 000 EU/t of steam, over six times the example PWR.

It has **no control rods**. You set its power with the pellets you put in and the speed of the pump.

## Building it

One segment is 7 wide, 3 high, 7 deep. Use the structure preview in your recipe viewer.

- The shell is Robust Tungstensteel Machine Casing. Inside are ![](item:wfcore:watz_element) Watz Pellet Channels and ![](item:wfcore:watz_cooler) Watz Coolant Channels.
- Each segment has its own controller, ![](item:wfcore:watz) Watz Reactor Segment, in the middle of its front. The block right above the controller is the SCRAM button: keep it plain casing.
- Put the next segment straight on top. **At most 8 segments** run. The controllers may face different ways.
- On the middle of the top segment stands the ![](item:wfcore:watz_pump) **Watz Coolant Pump**, with one Watz Coolant Channel on it. Without the pump nothing reacts.

Hatches go in the flat sides. They serve the whole stack, so only the maintenance hatch is needed on every segment.

| hatch | count in one segment |
|---|---|
| item input bus (pellets) | 0 to 4 |
| item output bus (depleted pellets) | 0 to 4 |
| fluid input (water) | 0 to 8 |
| fluid output (steam, mud) | 0 to 8 |
| maintenance | 1 |

The stack needs at least one input bus, one output bus, one water input and **two fluid outputs**: mud takes the lowest output hatch, steam the others.

## Pellets

One segment holds **24 pellets**. New ones go in at the top and fall through the stack. Used ones sink to the bottom and leave by the output bus.

| pellet | made from (plus 2 Graphite dust) | does |
|---|---|---|
| ![](item:wfcore:watz_pellet_enriched_naquadah) Enriched Naquadah | 4 Enriched Naquadah dust | fuel, starts by itself |
| ![](item:wfcore:watz_pellet_naquadria) Naquadria | 4 Naquadria dust | fuel, starts by itself, lasts longer |
| ![](item:wfcore:watz_pellet_plutonium) Plutonium | 4 Plutonium-239 dust | fuel, does nothing without one of the two above |
| ![](item:wfcore:watz_pellet_lead) Lead Absorber | 4 Lead dust | catches 2 % of the neutrons |
| ![](item:wfcore:watz_pellet_uranium) Uranium | 4 Uranium-238 dust | catches 3 % |
| ![](item:wfcore:watz_pellet_boron) Boron Absorber | 4 Boron dust | catches 4 % |

Absorbers calm the segment they are in. Segments heat each other: one in the middle of a stack is much hotter than one alone.

## What it makes

All with the pump at 100 % and Enriched Naquadah pellets:

| segments | pellets in each | steam EU/t | water mB/t | hottest segment | mud mB/t | pellets an hour |
|---:|---|---:|---:|---:|---:|---:|
| 1 | 4 fuel | 1 600 | 20 | 4 % | 0.4 | 1 |
| 1 | 12 fuel | 8 100 | 100 | 21 % | 2 | 3 |
| 1 | 24 fuel | 23 100 | 290 | 61 % | 6 | 9 |
| 3 | 18 fuel, 6 boron | 43 100 | 540 | 40 % | 14 | 16 |
| 3 | 22 fuel, 2 boron | 70 200 | 880 | 66 % | 20 | 26 |
| 3 | 24 fuel | 88 600 | 1 110 | 84 % (warning) | 23 | 34 |
| 8 | 22 fuel, 2 boron | 200 600 | 2 510 | 69 % | 56 | 75 |
| 8 | 24 fuel | 254 900 | 3 190 | 87 % (warning) | 67 | 96 |

**Two boron pellets in every segment** keep any stack just under the warning. Naquadria gives about the same power and needs a third fewer pellets.

## First start

1. Put water or distilled water in the input hatch. Give the steam and the mud somewhere to go.
2. Check that the pump is on top and set to 100 %.
3. Put a few pellets in the lattice of the window, or in the input bus. Start with 4 in each segment.
4. Watch the heat settle, then add more. The input bus fills **every empty place**: put absorbers in first.

## The control window

Every segment has its own window. The pump and SCRAM in it work for the whole stack.

| item | meaning |
|---|---|
| STACK | heat of every segment, this one is marked; the mud sump below |
| lattice | the 24 pellets of this segment |
| HEAT dial | this segment, share of its limit |
| FLUX, STEAM dials | neutrons in this segment, steam of the whole stack in mB/t |
| COOLANT PUMP | speed now / speed set |

| lamp | lights when |
|---|---|
| NO PUMP | no pump on the top segment |
| TOO TALL | more than 8 segments |
| PUMP OFF | the pump is set to 0 % |
| NO WATER | no water left, or no room for the steam |
| MUD | the sump is at 75 % or more |
| HOT, DANGER | a segment is at 70 %, at 90 % |
| SCRAM | the button is pressed |

The **pump has a window too**. It shows the speed, the steam and heat of the stack below, and what stops it.

| pump speed | takes out per tick | three segments, 24 fuel each |
|---:|---:|---|
| 100 % | 20 % of the heat | 88 600 EU/t, 84 % hot |
| 75 % | 15 % | 71 300 EU/t, 90 % hot (alarm) |
| 50 % | 10 % | **melts** |

A slower pump makes the reactor **hotter**, not calmer. To lower the power, take pellets out or add absorbers.

## On a screen

Use a USB stick on any segment, then on a control screen. The screen shows every segment of the stack, the pump and the mud, and has keys for the pump, START and STOP.

## Mud

Watz Mud must leave through the lowest output hatch. Each segment holds 16 000 mB. At 75 % the lamp lights. When it overflows **the whole stack is destroyed**.

16 000 mB of mud in a centrifuge (EV) give 1 tiny pile of Naquadah.

## Stopping it: SCRAM

Press the red **SCRAM** button above any controller, the one in the window, or STOP on a screen. The reaction in the whole stack stops at once. The heat left inside still becomes steam, so keep the water running.

Press it again to start.

## When cooling fails

1. NO WATER lights when water stops or the steam has nowhere to go. Heat climbs in every segment.
2. From **70 %** the alarm sounds. **Breaking the structure now destroys the reactor.**
3. At 90 % the window says MELTDOWN NEAR. Press SCRAM.
4. If one segment stays over 100 % for **10 seconds**, the whole stack melts down: explosions in every segment, corium at the bottom, mud all around and 20 000 RAD for each segment.

Each open maintenance problem cuts cooling by 10 %.

## Radiation

| carried item | RAD/s |
|---|---:|
| Plutonium pellet | 40 |
| Depleted pellet | 30 |
| Naquadria pellet | 20 |
| Uranium pellet | 5 |
| Enriched Naquadah pellet | 4 |
| Boron, Lead pellet | 0 |

Let buses move the depleted pellets.

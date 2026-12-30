---
title: MAGNOX reactor
summary: Your first power reactor. Water and carbon dioxide in, superheated steam out.
icon: wfcore:zirnox
items: [wfcore:zirnox, wfcore:zirnox_casing, wfcore:zirnox_graphite, wfcore:zirnox_wreck, "#wfcore:zirnox_rod", wfcore:zirnox_u233]
keywords: [magnox, reactor, nuclear, gas cooled, carbon dioxide, fuel rod, breeding, tritium, scram, meltdown, burst]
priority: 20
---
# MAGNOX reactor

A gas cooled reactor. It makes **Superheated Steam**, not EU. Feed the steam to [steam turbines](steam-turbines.md). See also [Generating power](generating-power.md).

Build it when you have HV and need more power than engines and boilers give. A core of 24 Uranium rods makes 2 300 EU/t of steam.

## Building it

13 x 13 blocks, 15 tall. Use the structure preview in your recipe viewer.

| part | about |
|---|---|
| ![](item:wfcore:zirnox) MAGNOX controller | front, middle, second layer |
| ![](item:wfcore:zirnox_casing) MAGNOX Casing | floor, outer wall, frame |
| ![](item:wfcore:zirnox_graphite) MAGNOX Graphite Core | 168 blocks, inside the vessel |
| Concrete Base | the vessel shell |
| steel frames, grates, steel pipe casing | as shown in the preview |

Hatches replace casing in the **second layer of the outer wall** only:

| hatch | count |
|---|---|
| fluid input | 1 to 4 (use two: water and carbon dioxide) |
| fluid output | 1 to 4 |
| maintenance | 1 |

There are no item buses and no energy hatches. Build stairs to the roof: you cannot jump while carrying a rod.

## First start

1. Fill one input hatch with water or distilled water.
2. Fill another with carbon dioxide. The reactor takes gas until it reaches the target (14 000 mB at first).
3. Give the output hatches somewhere to send steam.
4. Go to the roof. Look at the handle on one half of the cover and choose **Open** (hold Left Alt and scroll, then G). The cover takes a moment to slide.
5. Carry a rod up. Look down into a channel and choose **Insert**.
6. Close the cover.
7. Watch the panel. The core must warm up before the first steam.

With few rods the core warms slowly and makes little steam. There are 24 channels.

The reactor is on unless you stop it. Rods start reacting the moment they are in.

## Handling rods

- ![](item:wfcore:zirnox_rod_uranium) Rods are long and heavy. You carry one at a time in both arms, never in the inventory, and it counts to your weight.
- Pick up or put down with **V**. While carrying you cannot jump, sprint, attack or ride.
- Rods go into the reactor only through the top: by hand or with the [rod crane](rod-crane.md). Item buses cannot feed it.
- Right-click a bus or chest while carrying to put the rod in it.
- The cover stays open while someone stands in the hole. An open cover is a hole you can fall into.
- **While the reactor runs, an open cover irradiates everybody on the roof**, more the closer they stand. Stop the reactor or wear protection before you open it.

## The control window

Right-click the controller. Rods are shown here but cannot be taken.

| item | meaning |
|---|---|
| channel map | each rod, with a bar for fuel left (blue = breeding rod); flashes when spent |
| HEAT dial | core temperature, limit 800 °C |
| PRESSURE dial | gas pressure, limit 30 bar |
| CO2 dial | gas in the vessel and the target mark |
| EU/t plate | steam energy made now |
| Set mB plate | carbon dioxide target |
| pressure chart | the last minute |
| CO2 - / CO2 + | move the target by 1 000 mB (0 to 16 000) |
| START / STOP | run or stop the reactor |

| lamp | lights when |
|---|---|
| PRESSURE | pressure at 85 % of the limit or more |
| HEAT | heat at 85 % of the limit or more |
| LOW CO2 | gas below half the target |
| NO STEAM | hot enough to boil, but no water or no room for steam |
| ROD SPENT | a spent rod is still in |
| BURST | over the limit |

The line at the bottom shows the state: RUNNING, SCRAMMED, NO FUEL RODS, NO STEAM, DANGER, or a burst countdown.

To see this on a wall, use a USB Stick on the controller, then on a Control Screen.

## Heat and pressure

- More gas carries heat to the water better, but raises pressure.
- Heat raises pressure too. Less gas means a hotter core.
- With no gas at all the core barely cools.
- Each open maintenance problem cuts cooling and boiling by 10 %.
- With no water or a full steam output, the core heats fast.

Full core of one fuel, 14 000 mB of gas, no maintenance problems:

| fuel | steam EU/t | pressure when steady |
|---|---:|---:|
| Natural Uranium | 1 380 | 65 % |
| Thorium Fuel | 1 840 | 72 % |
| Uranium | 2 300 | 79 % |
| Plutonium | 2 990 | 88 % (danger) |
| MOX | 3 450 | 93 % (danger) |
| Uranium 235 | 3 910 | 98 % (one fault bursts it) |
| Uranium 233 | 4 600 | **bursts** |

Run strong fuels with fewer rods.

## Fuel rods

A rod reacts once for itself and once more for each fuel rod next to it on the map (two squares away along a row or column). Up to four neighbours. More reactions give more heat and wear the rod faster.

| rod | made from (with an empty rod) | heat | life in mid core | centrifuge after use |
|---|---|---:|---:|---|
| ![](item:wfcore:zirnox_rod_natural_uranium) Natural Uranium | 6 U-238 dust | 30 | 62 min | 4 U-238, 1 Pu-239 |
| ![](item:wfcore:zirnox_rod_thorium) Thorium Fuel | bred from Thorium 232 | 40 | 50 min | 3 Thorium, 1 U-233 Billet |
| ![](item:wfcore:zirnox_rod_uranium) Uranium | 5 U-238 + 1 U-235 | 50 | 50 min | 4 U-238, 1 Pu-239 |
| ![](item:wfcore:zirnox_rod_plutonium) Plutonium | 2 Pu-239 + 4 U-238 | 65 | 44 min | 3 U-238, 1 Pu-239 |
| ![](item:wfcore:zirnox_rod_mox) MOX | 2 Pu-239 + 2 U-235 | 75 | 41 min | 2 U-238, 1 Pu-239 |
| ![](item:wfcore:zirnox_rod_u235) Uranium 235 | 3 U-235 + 3 U-238 | 85 | 41 min | 3 U-238, 1 Pu-239 |
| ![](item:wfcore:zirnox_rod_u233) Uranium 233 | 2 U-233 Billets | 100 | 38 min | 3 U-238, 1 U-235 |

- "Mid core" is a rod with four neighbours. A lone rod lasts five times longer.
- Wear stops while the reactor is stopped. The centrifuge gives the empty rod back.
- Empty rod: 2 Stainless Steel plates make 2.

## Breeding rods

Breeding rods make no heat and do not feed their neighbours. They change only while fuel rods are next to them. More neighbours breed faster: with four, about 4 minutes.

| rod | made from | becomes |
|---|---|---|
| ![](item:wfcore:zirnox_rod_th232) Thorium 232 | 6 Thorium dust | Thorium Fuel rod, which starts burning where it sits |
| ![](item:wfcore:zirnox_rod_lithium) Lithium | 6 Lithium dust | Tritium rod (centrifuge: 2 000 mB Tritium) |

## Stopping it

- Press the red **SCRAM** button above the controller, or **STOP** in the window or on a control screen. The reaction stops at once.
- Press the button again ("Pull out and start") or press **START** to run.
- Keep water and gas in until the core is cool.

## Over the limit

1. The hum grows. Above 70 % the vessel hisses and groans.
2. At 85 % steam jets out and the state reads DANGER. **Breaking the controller or the structure now destroys the reactor.**
3. Above 90 % the reactor shakes.
4. Over the limit an alarm sounds and you have **30 seconds**.

To save it:

- Hit SCRAM.
- Release gas: go to the **red wheel** on the right side of the reactor (facing the front), and use **Release 1000 mB**. It vents gas and lowers the target with it.
- Check water, steam output and maintenance.

## Burst

The vessel explodes, the core turns to corium, debris is thrown, the area is irradiated and a MAGNOX Wreck is left. All rods are lost. Corium stays hot for a while, melts down through the floor and stays radioactive until you dig it out.

## Radiation

| carried item | RAD/s |
|---|---:|
| fresh or breeding rod | 2 |
| depleted or Tritium rod, U-233 Billet | 40 |
| corium | 150 |

- Spent rods are dangerous in your arms. Use the [rod crane](rod-crane.md) for them.
- Armour with radiation protection lowers the dose, and a filtered gas mask helps against what you breathe in. A Geiger Counter shows what you receive.

---
title: Research Reactor
summary: One block in a pool of water that turns capsules into isotopes. Small, cheap and slow. Makes no power.
icon: wfcore:research_reactor
items: [wfcore:research_reactor, wfcore:research_reactor_casing, wfcore:plate_fuel_u235, wfcore:plate_fuel_u233, wfcore:plate_fuel_pu239, wfcore:plate_fuel_mox, wfcore:plate_fuel_source, wfcore:plate_fuel_spent, wfcore:isotope_target_cobalt, wfcore:isotope_target_lithium, wfcore:isotope_target_uranium, wfcore:isotope_target_thorium, wfcore:isotope_target_neptunium, wfcore:isotope_target_molybdenum, wfcore:isotope_target_bismuth, wfcore:isotope_waste]
keywords: [research reactor, pool, isotope, capsule, tritium, cobalt, polonium, plutonium, nuclear, reactor, water, scram, blue glow]
priority: 15
---
# Research Reactor

Your way into nuclear at MV. Neutrons from the core slowly turn four capsules into isotopes. It makes **no power** and only small amounts. See also [Generating power](generating-power.md).

## The pool

The reactor is one block wide and three high. You build the pool, in any shape. ![](item:wfcore:research_reactor_casing) Pool Lining looks the part, but any block will do.

- Make the pool **two blocks deep**. The core sits under water and the SCRAM button stays dry.
- 14 blocks can touch it: four sides times three, one below, one above. The WATER dial counts those that hold a full block of water.
- **8 are enough.** More water cools better, less cools worse.
- Water beside the lower two blocks also stops the radiation. Any dry side there radiates while it runs.
- It boils the pool off slowly. A pool at least two blocks wide refills itself; a single hole does not.

## Starting it

Point the probe at the reactor.

1. Put plates into the middle: ![](item:wfcore:plate_fuel_u235) fuel, and one ![](item:wfcore:plate_fuel_source) **Neutron Source Plate**. Nothing happens without a source. Put the source in first: it then sits in the middle.
2. Hang a capsule on each of the four sides of the foot.
3. Open the window and press **+10** until the rods are out. The core glows blue.

Plates can only be moved while the rods are fully in. Capsules can be moved at any time.

Pipes work too, on any side of the bottom block. They put plates and capsules in, and take out only spent plates and finished capsules.

To see it on a wall, use a USB Stick on the reactor, then on a Control Screen.

## Capsules

| capsule | becomes | time, full core |
|---|---|---|
| ![](item:wfcore:isotope_target_molybdenum) Molybdenum | Technetium-99m | 4 minutes |
| ![](item:wfcore:isotope_target_cobalt) Cobalt | Cobalt-60 | 7 minutes |
| ![](item:wfcore:isotope_target_lithium) Lithium | Tritium | 14 minutes |
| ![](item:wfcore:isotope_target_neptunium) Neptunium | Plutonium-238 | 14 minutes |
| ![](item:wfcore:isotope_target_bismuth) Bismuth | Polonium-210 | 22 minutes |
| ![](item:wfcore:isotope_target_uranium) Uranium-238 | Plutonium-239 Trace | 22 minutes |
| ![](item:wfcore:isotope_target_thorium) Thorium | Uranium-233 Trace | 36 minutes |

The times are for eleven U-235 plates and four capsules. Each capsule swallows neutrons, so one capsule alone finishes in about 60 % of the time.

**Take finished capsules out.** At 125 % of the dose a capsule spoils and becomes an ![](item:wfcore:isotope_waste) Overexposed Capsule.

## Plates

Neighbouring plates feed each other, so a full core is far stronger than a few plates: five U-235 plates give about 40 % of the neutrons of eleven. In a full core with four capsules the busiest plates last about 45 minutes. A Spent Plate does nothing and blocks its place.

## When it gets hot

A full core in 8 blocks of water settles near 130 °C with capsules in, 260 °C without.

1. **Without water** a full core reaches 600 °C within half a minute. The alarm starts.
2. Press **SCRAM**, by hand or in the window. The core stops at once. Then bring the water back.
3. At 1000 °C it melts: explosion, corium and heavy radiation.

Breaking the reactor above 600 °C melts it at once.

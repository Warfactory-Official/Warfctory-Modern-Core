---
title: Stirling engine
summary: The simplest generator. Stands on a fire and makes a little power, with no water and no steam.
icon: wfcore:heat_stirling
items: [wfcore:heat_stirling, wfcore:stirling_plunger, wfcore:heat_flywheel_gear]
keywords: [stirling, plunger, hot end, glass, handwheel, first power, burst]
priority: 25
---
# Stirling engine

Gas is heated in a glass tube, cooled again, and pushes a piston each time. Fire below, power out: no water, no pipes, no fuel hatch. It makes less from the same fire than a boiler with a steam turbine.

It is a machine for the start of the game: at most about 18 EU/t, on any bed. Move on to a [Small Steam Turbine](steam-turbines.md) or a [Small Combustion Engine](combustion-engines.md) when you can.

## Building

| | Small Stirling Engine |
|---|---|
| size, width x depth x height | 3 x 3 x 3, the top layer is air |
| casing | ![](item:gtceu:steam_machine_casing) Steam Machine Casing |
| energy output hatch | 1, bottom layer |

1. Build a [heating bed](steam-turbines.md). The Fire Pit fits.
2. Put the engine on top, middle on middle.
3. Point the probe at a glass tube and fit a set of ![](item:wfcore:stirling_plunger) Stirling Plungers. One set does both tubes.
4. Light the bed, pull the lever, turn the handwheel up slowly.

## Running it

- **Hot end** dial: heat of the plungers. Hotter means more of the heat becomes power. The red part of the dial is too hot.
- **Pressure**: each bar takes more heat through the engine, and lowers what the plungers hold by 20 °C.
- The green pointer is the pressure you set, the needle the pressure it has.
- If the bed cannot keep up, the hot end cools and the engine slows. Lower the pressure or feed the fire.
- It needs about 280 °C more than the air around it to start turning. Cold places help a little, hot ones cost a little.

## Plungers

| metal | holds at 1 bar | life, hours |
|---|---:|---:|
| Bronze | 800 °C | 10 |
| Steel | 1050 °C | 20 |

Swap them with the probe when the engine stands still. Pull the lever and wait: the wheels run on for a few seconds.

## When it goes wrong

Over its limit, the engine warns you and shows the seconds left. Then the glass bursts and the plungers are gone. The engine itself survives: fit a new set. Lower the pressure, close the fire, or pull the lever to save it.

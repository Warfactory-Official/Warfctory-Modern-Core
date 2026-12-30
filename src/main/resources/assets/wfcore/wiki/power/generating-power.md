---
title: Generating power
summary: Which generator to build at which tier, what it burns, and where its power goes.
icon: wfcore:gas_turbine
items: [gtceu:lv_combustion, gtceu:mv_combustion, gtceu:hv_combustion, gtceu:lv_steam_turbine, gtceu:mv_steam_turbine, gtceu:hv_steam_turbine, gtceu:lv_gas_turbine, gtceu:mv_gas_turbine, gtceu:hv_gas_turbine, gtceu:steam_large_turbine, gtceu:gas_large_turbine, gtceu:large_combustion_engine, gtceu:extreme_combustion_engine]
keywords: [power, energy, electricity, generator, EU, engine, turbine, reactor, nuclear, steam, start here]
priority: 30
---
# Generating power

The GregTech combustion, steam and gas generators and all its boilers cannot be crafted in this pack. These machines take their place.

| machine | tier | runs on | good for |
|---|---|---|---|
| ![](item:wfcore:heat_stirling) [Small Stirling Engine](stirling-engine.md) | steam age | any heating bed | the very first power, no water or steam |
| ![](item:wfcore:steam_turbine_small) [Small Steam Turbine](steam-turbines.md) | steam age | High Pressure Steam, Steam | first real power, from [boilers on heating beds](steam-turbines.md) |
| ![](item:wfcore:engine_portable_lv) [Portable Engine](combustion-engines.md) | LV, MV | liquid fuel | one block, power far from base |
| ![](item:wfcore:engine_small) [Small Combustion Engine](combustion-engines.md) | LV | liquid fuel | steady base power, 4 to 8 cylinders |
| ![](item:wfcore:gas_turbine_small) [Small Gas Turbine](gas-turbines.md) | MV | gas | gas you would otherwise burn off |
| ![](item:wfcore:steam_turbine) [Staged Steam Turbine](steam-turbines.md) | MV | all four steam grades | boilers first, reactors later |
| ![](item:wfcore:engine_large) [Large Combustion Engine](combustion-engines.md) | EV | liquid fuel | up to a V16 |
| ![](item:wfcore:gas_turbine) [Gas Turbine](gas-turbines.md) | EV | gas | big output, exhaust heat makes more steam |
| ![](item:wfcore:zirnox) [MAGNOX reactor](magnox.md) | nuclear | fuel rods | steam for a turbine, the simpler reactor |
| ![](item:wfcore:rbmk) [RBMK reactor](rbmk.md) | nuclear | fuel rods | you design the core yourself |
| ![](item:wfcore:pwr) [Pressurized Water Reactor](pwr.md) | nuclear | fuel rods | strong steady steam, fed by buses |
| ![](item:wfcore:watz) [Watz Reactor](watz.md) | nuclear, IV | pellets | the most steam of all, no control rods |
| ![](item:wfcore:chicago_pile) [Chicago Pile](chicago-pile.md) | nuclear | uranium or thorium rods | no power: makes plutonium and uranium-235 for the others |
| ![](item:wfcore:research_reactor) [Research Reactor](research-reactor.md) | nuclear | fuel plates | no power: makes isotopes, one block in a pool |

A reactor makes no power itself. It makes steam, and a [steam turbine](steam-turbines.md) turns that into power. The [rod crane](rod-crane.md) loads the MAGNOX and the RBMK.

## Rules they all share

- **Parts wear out.** Cylinders, rotors and fuel rods are items. Their material decides limits, life and output, so a better metal upgrades the same machine.
- **Match the supply.** More fuel or steam than the machine is set up for gives less, not more.
- **Watch the lamps.** Each window has a row of warning lamps. Hover a dial or a slot for exact numbers.
- **Lubricant.** Engines and turbines need it, except the Stirling Engine, the Small Steam Turbine and engines fitted only with Cobalt Brass cylinders.
- **Failures destroy things.** A machine pushed past its last warning loses its controller, often with an explosion. Leave space around it.
- **Never take a machine apart while it is hot or spinning.**

## After the generator

- [Power lines](power-lines.md) carry power across your base and beyond.
- [AC power](ac-power.md) carries it over long distances without loss.

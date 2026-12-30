---
title: Gas turbines
summary: Burn fuel for power. Small one at MV, big one at EV. Reuse the exhaust heat for steam.
icon: wfcore:gas_turbine
items: [wfcore:gas_turbine_small, wfcore:gas_turbine, wfcore:gas_turbine_boiler, wfcore:gas_turbine_boiler_casing]
keywords: [turbine, fuel, throttle, compressor, exhaust, combined cycle, heat recovery, natural gas, benzene, lubricant]
priority: 20
---
# Gas turbines

A compressor rotor pulls in air. Burning fuel drives a turbine rotor on the same shaft.

| | ![](item:wfcore:gas_turbine_small) Small | ![](item:wfcore:gas_turbine) Big |
|---|---:|---:|
| tier | MV | EV |
| power and air, same rotor metals | 1/16 | full |
| output with 100 % rotors | 128 EU/t | 2 048 EU/t |
| fuel needed for that | 274 EU/t | 4 383 EU/t |

Build the small one first. It is also an ingredient of the big one. For other generators see [Generating power](generating-power.md) and [Combustion engines](combustion-engines.md).

## Building

| | Small | Big |
|---|---|---|
| size, width x depth x height | 3 x 6 x 3 | 5 x 12 x 5 |
| casing | ![](item:gtceu:solid_machine_casing) Solid Machine Casing | ![](item:gtceu:stainless_steel_turbine_casing) Stainless Turbine Casing |
| fluid input hatches | 2 to 4 | 2 to 4 |
| energy output hatches | 1 to 4 | 1 to 4 |
| maintenance hatch | 1 | 1 |

- Hatches replace casings in the **bottom layer** only. The shape has open air inside: check the multiblock preview.
- The controller is on the exhaust end. The air intake is at the far end.
- One input hatch for fuel, one for Lubricant.
- Power that does not fit in the energy hatches is lost. The fuel is still burned.
- Each open maintenance problem takes 10 % off the power.

## Fuels

| fuel | EU per mB | flame °C |
|---|---:|---:|
| Natural Gas | 50 | 1 100 |
| Wood Gas | 60 | 1 000 |
| Sulfuric Gas | 62 | 1 100 |
| Coal Gas | 240 | 1 150 |
| Methane | 280 | 1 200 |
| Ethylene | 320 | 1 350 |
| Refinery Gas | 400 | 1 300 |
| Ethane | 420 | 1 250 |
| Propene | 480 | 1 350 |
| Propane | 580 | 1 300 |
| Butene | 640 | 1 400 |
| Phenol | 720 | 1 450 |
| Butane | 740 | 1 350 |
| LPG | 800 | 1 300 |
| Benzene | 880 | 1 500 |
| Nitrobenzene | 3 200 | 1 800 |

## Rotors

You need two: **Compressor** and **Turbine**. The small turbine takes small rotors, the big one takes large rotors. Making them, special metals and swapping are in [Steam turbines](steam-turbines.md#rotors).

Hover a rotor to read its numbers.

| slot | the rotor decides |
|---|---|
| Compressor | air: the most fuel that can burn. Efficiency: better means less idle fuel |
| Turbine | best power. Efficiency: fuel used per EU. Metal: hottest flame it stands |

- A small compressor cannot feed a big turbine rotor. If the matched throttle is over 100 %, fit a bigger compressor.
- Heavy metals start and react slowly.
- Invar in the **turbine** slot forgives 20 % of throttle error.
- Tungsten in the turbine slot stands 250 °C more flame.
- Both wear while running, about 1 durability per second (special metals differ).

Rotors can only be swapped when the turbine has stopped **and cooled**. That takes about a minute, longer with heavy rotors or very hot fuel.

## Running it

1. Fit both rotors. Supply fuel and Lubricant. It will not start dry.
2. Press **START**. Start-up takes about 30 seconds with normal rotors. It makes no power yet, but burns fuel.
3. Set the throttle to the **matched** value. It starts at 0 %. Hover the THROTTLE dial to see it.
4. Power rises as the shaft catches up.

| control | what it does |
|---|---|
| SHAFT dial | shaft speed in % |
| FLAME dial | flame temperature. Hover: limit and site temperature |
| THROTTLE dial | fuel as a share of the compressor's air. The mark is matched |
| -10, -1, +1, +10 | change throttle, 0 to 120 % |
| START / STOP | start up or spool down |

| lamp | meaning |
|---|---|
| BLADES | too hot: throttle down |
| WORN | a rotor is 90 % worn |
| NO OIL | no Lubricant |
| NO ROTOR | a rotor is missing |
| NO FUEL | switched on with no fuel |

### Throttle

- Under matched, power falls faster than fuel: half the fuel flow above idle gives a quarter of the power.
- Over matched, the extra fuel costs you power and heats the flame. The smoke turns black.
- Over 100 % nothing more makes power, it only gets hotter.

### Heat limit

- Hotter fuel and more throttle mean a hotter flame.
- Above the turbine rotor's limit it takes damage. 100 °C over lasts about 30 seconds.
- Then the turbine explodes, starts fires and the controller is gone. Do not break the structure while BLADES is lit: that loses it too.

### Lubricant

Uses 2 mB per second. If it runs out while running, the rotors wear out many times faster.

## Climate

The site is read when the structure forms. Hover the FLAME dial to see what it does. Power never changes by more than 5 % in all.

| site | power | flame | also |
|---|---:|---:|---|
| Cold, 2.5 °C or less | +5 % | 25 °C cooler at -5 °C | start-up takes longer: +20 % at -5 °C |
| 15 °C | normal | | |
| Hot, 27.5 °C or more | -5 % | 35 °C hotter in a desert, 50 in the Nether | |
| Humid: jungle, swamp | about 1.5 % less | 15 °C cooler | |

Hot base: a turbine rotor that stands more heat, or less throttle.

## Using the exhaust

The ![](item:wfcore:gas_turbine_boiler) **Heat Recovery Boiler** turns exhaust heat into High Pressure Steam for a [steam turbine](steam-turbines.md). Together they get more power from the same fuel. It is EV tier and works on both sizes.

- Size 3 x 4 x 4, mostly ![](item:wfcore:gas_turbine_boiler_casing) Recovery Boiler Casing.
- Hatches: 1 to 3 fluid input (water), 1 to 3 fluid output (steam), 1 maintenance.
- Build it on top of the exhaust end, its controller straight above the turbine controller, at most 6 blocks up.
- A third of the fuel energy goes to the exhaust. Each 2 EU of it boils 1 mB of High Pressure Steam.
- Distilled Water is used first, plain water also works. 1 mB of water makes 40 mB of steam.
- A big turbine with 100 % rotors, matched, gives about 720 mB/t. A small one about 45 mB/t.
- If steam has nowhere to go, it stops boiling and the heat is lost.
- Each open maintenance problem on the boiler takes 10 % off the steam.

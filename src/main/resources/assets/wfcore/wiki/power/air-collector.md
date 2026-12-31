---
title: Air Collector
summary: Takes air apart into its gases. Place and height decide what is in it.
icon: wfcore:air_collector
items: [wfcore:air_collector, wfcore:intake_filter, wfcore:clogged_intake_filter]
keywords: [air, collector, gas, nitrogen, oxygen, argon, helium, neon, krypton, xenon, radon, filter, fan, cut, cold box]
priority: 28
---
# Air Collector

Three fans push air through filters into a cold box. Each gas goes to an output hatch of its own.

With plain fans and clean filters it takes in about 60 mB/t of air for about 480 EU/t. Better rotors take in more, for more power. Small energy hatches only make it slower.

## Before you start

- Put a **small turbine rotor** into each fan, in the window or with a probe. The fans must stand still.
- Put 12 ![](item:wfcore:intake_filter) **intake filters** into the drawers.
- Give it time: the cold box cools for about 10 minutes. Gas comes out from 90 %. Switched off, it stays usable for some minutes only.
- Leave the air in front of the fans open.

## The cut

| cut | air used | gases at ground level |
|---:|---:|---|
| 1 | 100 % | nitrogen, oxygen |
| 2 | 75 % | + carbon dioxide, argon |
| 3 | 50 % | + helium, neon |
| 4 | 25 % | + krypton, xenon |

A higher cut costs the same power and gives less of everything, but adds rarer gases.

A gas without a free output tank is blown off. The others keep flowing.

## Where to build

| place | effect |
|---|---|
| high up | thinner air, less dust, more helium and neon |
| more than 10 blocks below the sea, no sky | more carbon dioxide, some radon |
| under a roof | 60 % of the air |
| swamp | methane |
| desert, badlands | 2.5 times the dust |
| ocean | half the dust |
| Nether | carbon monoxide, coal gas, hydrogen sulfide, sulfur dioxide, helium-3 |

Cold biomes save up to 15 % of the power, hot ones cost as much more.

## Filters and fans

A filter lasts about an hour in clean air. Every fire, engine or gas turbine that burns within 24 blocks adds 75 % more dust.

![](item:wfcore:clogged_intake_filter) A clogged filter lets only 30 % of the air through. New filters in the input bus replace clogged ones by themselves if there is an output bus. An ore washer cleans 9 of 10.

> Without a filter the air flows freely, but so does the grit: the fan wears up to 9 times as fast. A worn out fan flies off its shaft.

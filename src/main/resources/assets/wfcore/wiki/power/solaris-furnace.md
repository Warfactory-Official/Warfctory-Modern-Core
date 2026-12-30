---
title: Solaris Furnace
summary: A tower furnace that runs on power and uses sunlight from mirrors to smelt several recipes at once.
icon: wfcore:solaris_furnace
items: [wfcore:solaris_furnace, wfcore:solaris_mirror, wfcore:solaris_aiming_tool, wfcore:solar_panel_casing]
keywords: [solaris, solar, mirror, sun, heliostat, blast furnace, coil, tower, parallel]
priority: 24
---
# Solaris Furnace

An electric blast furnace with a light receiver on top. Mirrors on the ground throw sunlight at it. More light means more recipes at once, for the power of one.

It smelts all recipes of the Electric Blast Furnace. The coils decide which ones, as usual. Light does not make a recipe faster and does not raise what the coils can melt.

## Building

| | Solaris Furnace |
|---|---|
| base, width x depth | 7 x 7, two layers |
| coil layers | 4 to 12, all of one kind |
| hatches | base only: energy, item input, item output, fluids, maintenance |

## Mirrors

1. Use the ![](item:wfcore:solaris_aiming_tool) aiming tool on the furnace.
2. Use it on each ![](item:wfcore:solaris_mirror) mirror. The mirror turns and follows the sun.

- A mirror may stand no further away than the receiver is high. A taller tower reaches further.
- Nothing may block the sky over the mirror or its way to the receiver.
- Sneak and use the tool on a mirror to free it.

| mirrors in the light | recipes at once |
|---:|---:|
| 0 | 1 |
| 4 | 2 |
| 8 | 3 |
| 16 | 5 |
| 32 | 9, the most |

At night, in rain or in shade it is a plain electric furnace.

## Too much light

Each coil layer takes only so much light:

| coil | mirrors per layer |
|---|---:|
| Cupronickel | 1 |
| Kanthal | 1.5 |
| Nichrome | 2 |
| RTM Alloy | 2.5 |
| HSS-G | 3 |

With more than that, part of the metal burns. Half too much burns 40 %, the most. What burns comes back as small dust, half of it is gone. Use better coils, add layers, or free some mirrors.

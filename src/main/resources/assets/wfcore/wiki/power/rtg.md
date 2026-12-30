---
title: RTG hatch
summary: A small power source for drills out at sea or far from base. Radioactive pellets, no fuel, no cables.
icon: wfcore:mv_rtg_hatch
items: [wfcore:mv_rtg_hatch, wfcore:hv_rtg_hatch, wfcore:rtg_pellet_strontium_90, wfcore:rtg_pellet_plutonium_238, wfcore:rtg_pellet_polonium_210, wfcore:rtg_pellet_spent, wfcore:rtg_strontium_90]
keywords: [rtg, radioisotope, pellet, offshore, strontium, plutonium, polonium, drill, rig, thermal]
priority: 20
---
# RTG hatch

A hatch with slots for radioactive pellets. The pellets get warm on their own, and the hatch turns that into power. It takes the place of an energy hatch.

## Where it fits

| machine | works with |
|---|---|
| ![](item:wfcore:drill_rig) Drilling Rig | MV or HV RTG hatch |
| MV Fluid Drilling Rig | MV RTG hatch (HV to overclock) |
| HV Fluid Drilling Rig | HV RTG hatch |

One RTG hatch per machine. It can be the only power. No other machine takes it, and it can not be wired to cables.

## Pellets

| pellet | power, each | life | power at the end |
|---|---:|---:|---:|
| ![](item:wfcore:rtg_pellet_strontium_90) Strontium-90 | 12 EU/t | 21 days | 90 % |
| ![](item:wfcore:rtg_pellet_plutonium_238) Plutonium-238 | 32 EU/t | 14 days | 94 % |
| ![](item:wfcore:rtg_pellet_polonium_210) Polonium-210 | 64 EU/t | 3 days | 35 % |

- MV hatch: 4 slots, up to 128 EU/t. Full with 4 plutonium pellets.
- HV hatch: 16 slots, up to 512 EU/t. Full with 16 plutonium pellets.
- Power over the limit is lost.
- Days are real days. The time only counts while the pellet sits in a hatch in a loaded area.
- A pellet loses power slowly. At the end it turns into a Spent RTG Pellet.
- A fluid drilling rig needs almost the full power. Weak or mixed pellets may not run it.
- Pipes and hoppers can put pellets in. They can only take spent ones out.

## Making them

| part | made from |
|---|---|
| ![](item:wfcore:rtg_strontium_90) Strontium-90 Capsule | 1 in 4 chance when you reprocess a used [MAGNOX](magnox.md) rod in a centrifuge |
| Plutonium-238, Polonium-210 | targets in the [Research Reactor](research-reactor.md) |
| pellet | 1 capsule and 2 iron plates in an assembler |

## Danger

- Pellets are radioactive. Carry them in protection.
- A loaded hatch is warm. Thermal sensors see it, even when the machine is off.

---
title: Power Substation
summary: Stores power to ride out an outage. It loses some, so it never replaces a power plant.
icon: gtceu:power_substation
items: [gtceu:power_substation]
keywords: [substation, storage, capacitor, battery, leak, loss, outage, reserve]
priority: 20
---
# Power Substation

A reserve for outages. A full one feeds a factory for about 20 minutes.

| loss | value |
|---|---|
| charging | 15 %: 100 EU in stores 85 |
| leak | 5 % of the stored energy per hour |
| wear | by power taken out; deep and frequent draining wears most |

- The leak runs while the substation is formed, also when switched off. It does not wear the capacitors.
- Every open maintenance problem adds the whole leak again: 6 problems = 7 times as fast. Fix the hatch.
- The window shows both losses and the leak in EU/t.
- The gauge on the front shows the charge: red at 20 % or less.
- Worn capacitors hold less. Restore them with Battery Refurbishment Kits.
- Modpacks set the numbers: `substation_round_trip_loss`, `substation_leak_per_hour` in `WFReactors.reactor('storage')`.

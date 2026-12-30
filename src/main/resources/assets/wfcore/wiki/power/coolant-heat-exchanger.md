---
title: Coolant Heat Exchanger
summary: Turns the hot coolant of a Pressurized Water Reactor back into cold coolant and boils water with its heat.
icon: wfcore:coolant_heat_exchanger
items: [wfcore:coolant_heat_exchanger]
keywords: [heat exchanger, coolant, heavy water, sodium, closed loop, pwr, steam]
priority: 21
---
# Coolant Heat Exchanger

Needed when a [Pressurized Water Reactor](pwr.md) runs on Heavy Water or Liquid Sodium.

| goes in | comes out |
|---|---|
| hot coolant | cold coolant, floor hatches |
| water or distilled water | Superheated Steam, roof hatches |

- It keeps **97 %** of the heat. No coolant is lost.
- One exchanger takes up to 100 000 EU/t, enough for any reactor.
- Water: 1 mB for every 10 mB of steam.

## Building it

3 wide, 3 high, 3 deep.

- Floor and roof: PWR Casing. Hatches go here.
- Middle layer: the controller in the middle of the front, PWR Heat Exchanger in the centre, PWR Casing or Laminated Glass around it.
- 2 to 4 fluid input hatches (hot coolant, water), 2 to 8 fluid output hatches. Put at least one output hatch in the floor and one in the roof.

## The loop

1. Reactor output hatch, pipe, exchanger input hatch.
2. Exchanger floor output hatch, pipe, reactor input hatch.
3. Water into the other exchanger input hatch. Steam from the roof to [steam turbines](steam-turbines.md).
4. Fill the reactor with cold coolant, then fill a few buckets more into the loop for the pipes.

The window shows the coolant, the flows and why it stands still.

---
title: Power lines
summary: Pylons and connectors strung with wire. Carry GT power or AC across any distance.
icon: wfcore:pylon_steel
items: [wfcore:connector, wfcore:connector_super, wfcore:pylon_wood, wfcore:pylon_steel, wfcore:pylon_medium_wood, wfcore:pylon_medium_wood_transformer, wfcore:pylon_medium_steel, wfcore:pylon_medium_steel_transformer, wfcore:pylon_large, wfcore:line_bushing, wfcore:shield_wire, wfcore:surge_arrester]
keywords: [pylon, cable, wire, span, overhead, connector, line bushing, stringing, sag, transmission]
priority: 20
---
# Power lines

Overhead wire between pylons. A span replaces one block of cable per metre, but needs no blocks on the ground, so it crosses rivers, valleys and other people's land.

## Pylons

| block | nodes | mount height | ground connection |
|---|---:|---:|---|
| ![](item:wfcore:connector) Electricity Connector | 1 | wall | back face |
| ![](item:wfcore:connector_super) Heavy Duty Connector | 1 | wall | back face |
| ![](item:wfcore:pylon_wood) Wooden / Steel Pylon | 1 | 5 m | all four sides of the base |
| ![](item:wfcore:pylon_medium_wood) Medium Pylon | 3 | 7 m | none (relay) |
| ![](item:wfcore:pylon_medium_wood_transformer) Medium Pylon with Transformer | 3 | 7 m | rear face of the base |
| ![](item:wfcore:pylon_large) Large Pylon | 4 | 12 m | none (relay) |
| ![](item:wfcore:line_bushing) Line Bushing | 1 | 1 block | the face it stands on |

- A **node** is one mount point, and each node is its own circuit. Two nodes on one pylon only join where they share a ground connection.
- Medium and large pylons face across your view when placed: the arm runs left to right.
- Relay pylons need no power at their base. Only the pylons where power enters and leaves need to be in loaded chunks.

## Into a transformer

Put a **Line Bushing** on an energy, dynamo or AC converter hatch on top of the machine, the hatch facing up, and string the line to it. No pylon at the machine is needed. See [Transformers](transformers.md).

## Stringing a span

1. Hold the wire: any GT wire or cable for GT power, or an [AC conductor](ac-power.md#conductors).
2. Right-click a pylon while looking at the node you want. Chat confirms which node was picked.
3. Right-click a node on another pylon. The span costs **1 wire per metre**, rounded up.

- While stringing, a hologram shows the span as it would hang. **Cyan**: it will connect (length, wire, sag). **Red**: refused, with the reason. **Amber**: not aiming at a pylon.
- Right-click the starting pylon again to cancel. The start expires after a minute.
- Every span on a node must use the same wire.
- The span hangs in a curve. If the curve would touch a block or the ground, it is refused and chat names the block. There is no fixed length limit: tighter, stronger wire sags less.
- A node may fan out to many pylons.

## Tools

| tool | on a pylon | on a wire |
|---|---|---|
| wire cutter | cut every span on the aimed node | cut that span only |
| probe | node list, wire, sag, loss | span stats, cut |

Cut and broken spans drop their wire, except in creative. Breaking a pylon drops every span on it.

Look at a pylon or wire and use the probe (hold **Left Alt** + scroll to pick an action, **G** to use it).

## GT power on a line

- Behaves like the same GT cable laid on the ground: same voltage limit, amperage limit and loss per metre.
- Too many amps heat the span. A hot span burns and is gone, like a GT cable.

## Hazards

- **Explosions** cut any span passing through the blast. The wire is lost.
- **Lightning** strikes tall pylons during thunderstorms. Taller pylons are hit far more often. See [Lightning](ac-power.md#lightning).

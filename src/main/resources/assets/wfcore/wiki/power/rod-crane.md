---
title: Fuel rod crane
summary: An overhead crane that moves fuel rods in and out of the MAGNOX and RBMK for you.
icon: wfcore:rod_crane
items: [wfcore:rod_crane, wfcore:crane_console, wfcore:crane_runway]
keywords: [crane, fuel rod, runway, gantry, automatic, hoist, camera, cooling]
priority: 19
---
# Fuel rod crane

Loads and unloads the [MAGNOX](magnox.md) and the [RBMK](rbmk.md), even while they run. You stay away from spent fuel. MV power, 120 EU/t while moving.

## Building it

Two parts: the **machine** on the floor and two **runways** overhead.

Machine:

- Console: 3 wide, 3 tall, with the controller in the middle and ![](item:wfcore:crane_console) Crane Console Casing around it.
- Rod container behind the console: 7 wide, 4 deep, 3 tall, open box of Solid Steel Casing.

| hatch (replaces container casing) | count |
|---|---|
| item input bus | 1 to 2 |
| item output bus | 1 to 2 |
| energy hatch | 1 to 2 |
| maintenance | 1 |

Runways (![](item:wfcore:crane_runway) Crane Runway):

| rule | value |
|---|---|
| shape | two straight, parallel lines at the same height |
| length | 5 to 64 blocks |
| between them | at least 6 blocks; each within 32 blocks of the container |
| height above the container floor | 5 to 24 blocks |
| supports | a block under each end of each runway |
| covered area | the container and the reactors must lie between them |

- Leave at least 3 blocks between a runway and the nearest rod, and 2 blocks from a runway end.
- The mast reaches **20 blocks** down.
- MAGNOX on the same floor level: runways 14 to 24 blocks up. 16 to 20 is comfortable.
- Keep about 8 blocks clear above the runways.
- A reactor's controller may stand up to 16 blocks outside the runways. Up to 8 reactors.

## Working it

Right-click the console screen or the sticks with an empty hand. Sneak and right-click the controller for the plain machine window. A USB Stick shows the same console on a Control Screen.

Lamps on the desk: green = moving, amber = works on its own, red = stopped, the screen says why.

| on screen | meaning |
|---|---|
| rod map | the chosen reactor; red tint = out of reach; flashing = ordered |
| From above | pick a reactor by its number; lines show where the grab is |
| Grab, Mast | rod held, how deep the mast is |
| Fresh, Spent | rods in the container, 16 places each |
| Orders, Hot | jobs waiting; rods cooling and seconds left |

| key | does |
|---|---|
| SWAP | click a channel to replace its rod |
| LOAD | click an empty channel to fill it |
| UNLOAD | click a rod to take it out |
| AUTO | automatic mode on or off (on at first) |
| CLEAR | cancel orders |

By hand: the left stick (or arrows) moves the crane. The right stick lowers (push), raises (pull) and grabs (side). The crane waits 5 seconds after your last move before working again.

## Fresh and spent rods

1. Put fresh rods in the crane's input bus (right-click it while carrying a rod).
2. The crane stores them on the fresh side. With several reactors it keeps at most 8 of one kind.
3. Spent rods go to the spent side and **cool for 120 seconds**.
4. Cooled rods leave through the output bus. Keep it empty.

## Automatic mode

- Removes spent rods.
- Refills a channel with the **same kind** of rod that burned out there.
- Never fills a channel you have not used. Load a new core with LOAD orders or by hand.
- A Thorium 232 rod that has bred stays in, as it is now fuel.

The crane opens the MAGNOX cover by itself. A hoist camera on the console looks down along the mast, with infrared in the dark.

## When it stops

| message | fix |
|---|---|
| NO RUNWAYS OVER THE CONTAINER | add the two runways |
| RUNWAYS TOO SHORT OR TOO CLOSE | make them longer or further apart |
| RUNWAY ENDS NEED A LEG BELOW | add a block under each end |
| CONTAINER OUT OF REACH | move or widen the runways, or lower them |
| SOMETHING IN THE WAY | remove the block in its path |
| NO POWER | feed the energy hatch |
| SPENT SIDE FULL | empty the output bus |
| NO FITTING ROD ON THE FRESH SIDE | supply that kind of rod |

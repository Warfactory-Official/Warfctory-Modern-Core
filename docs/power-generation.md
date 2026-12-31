# Power generation: design

Status: six reactors, engines, turbines, boilers, heating beds, Stirling, portables in; balance by play open. AC backbone: `ac-power.md`.

## Rulings (user, 2026-12-27)
- Cables below HV: low amperage lossless; loss ramps with amperage. AC = the real answer to distance.
- Batteries + substation wear by discharge; deep / frequent discharge punished; refurbishing lossy.
- Chemistry tradeoff: sodium = less capacity, longer life; lithium = more capacity, wears faster.
- Storage smaller; target: big factory ~20 min.
- Battery wear in bulk, never per item per tick.
- Steam in four pressure grades (table below); nuclear feeds the same steam line.
- Steam main: own pipe, high pressure grades only, very high throughput, cheaper per mB than GT pipe.
- Climate: batteries worse in very cold and very hot biomes; engines get a small constant. Site choice = playstyle, pack-wide.
- Nuclear from NTM into GT multiblocks: RBMK, ZIRNOX named; others open.
- Combustion engine: visible cylinders, injection timing, real cycle, failure blows a cylinder out. Cylinders from any material, as turbine rotors.
- Gas + steam turbines: fuel flow must match fuel energy + rotor (GT5 style); overfeed wasted.
- Large turbines: own multiblocks, shaped, not a box; several 3D spinning rotors, big + small, on one machine.
- Own portable single-block engine, same cylinder rules.
- Stirling engine on a heater = first step into power. Heat from below (firebox -> machine on top).
- Reactors: all GT multiblocks; stock NTM meshes + textures through GemRender. Overrides GT pixel plates for reactors.
- Meltdowns have consequences; poor operation and skipped maintenance lead there.
- Research reactor = entry to nuclear: isotopes for the research system, poor yield by design; bulk = big reactors + normal processing.
- NTM looks reworked to fit GT: scaffolding + catwalks cut, working parts kept, pipes rerouted, reactor shell in wfcore concrete (ZIRNOX done, 13x13x15).
- Every reactor number settable from KubeJS (`WFReactors`).
- UI, two kinds: big linked screens + crane console = ncurses (`screen.client.Terminal`); small built-in windows = desk themed after the machine, Minecraft resolution, Warfactory fonts (`DeskPaint.write`). Radars, racks, drones keep the dark glass.
- Physical SCRAM on every reactor (probe).
- Machines from GT casings + CTM; grid-aligned walls = real blocks, only angled parts = mesh. IO on flat faces.
- Randomness (`PlacementQuirk`) changes how the best result is reached, never how good it is. Secret per save XOR world seed. Beds + both big engines only.
- Protect players from what they can not see, never from what they set or ignore. Once set right: supplies, wear, maintenance only.
- MAGNOX (id `zirnox`): no item buses; rods by hand from the top or crane; sliding cover. U-233 keeps bursting. Alarm 30 s before burst.
- RBMK rods by crane or hand; item buses, bottom row, only for irradiation. Irradiation recipes: thorium + uranium only, KubeJS.
- Reactor rods 4 blocks long, 90 / 60 kg, two-handed carry.
- Pile breeds plutonium, no power; rods leave only at loaders, by probe.
- Engines: V shape, two sizes, life x3, fuel traits, specialist cylinders, swap by probe only while off.
- Stirling: starter only, ~18 EU/t cap.
- Smoke: WF particles, no gas simulation. Chimneys need clear sky; roofed room fills, cough + slow, no damage.
- Altitude effect within 15 %, punishes depth (bunkers).
- GT large steam + gas turbines + single-block generators: crafting removed in the pack (`kubejs/server_scripts/power/gt_generators.js`), blocks stay. Plasma turbine kept.

- 2026-12-30: ICF, solar panels, solar boiler, nuclear submarine = not now. RTG = hatch only, whitelisted offshore machines (`WFRtg`), extra thermal signature.
- 2026-12-30: NTM substation pylon out; Large Transformer MV, active transformer LuV (as WFLite). Substation = outage cover, never a plant.
- 2026-12-30: single-use batteries cheap; low rechargeables plentiful after some setup; lithium where density + efficiency count.

- 2026-12-30: Solaris = tower + free mirrors (NTM); light -> parallels, never speed or tier; over the coils' limit => metal burnt.
- 2026-12-30: greenhouse = growing tower; trays planted one by one, monoculture wears soil, warmth, exhaust gas.
- 2026-12-30: mob farmer -> glyphid farm; air collector by place + height, fan wall + cold box, fan wears, filters clog.
- 2026-12-30: farm = captive queen, first one only from a raided nest; feed picks the caste; breach => real colony. Eggs hatch in ~1 h unless cold, backpack included. Incubator best half full. End disabled => pearls + stars must be ample. No metals from eggs. Black nickel casing.

## Reactors (measured, EU/t)

| Reactor | Size | Output |
|---|---|---|
| Chicago Pile | 5..15 | 0; 5^3: 16 rods / 9 min, 15^3: 686 / 5 min |
| MAGNOX | fixed | 1 120 on one titanium turbine |
| PWR | 5..16 | 5^3 1 600; 9x7x7 14-15.7k; 16^3 65k |
| RBMK | up to 15x15 | FEW RODS dark: 9x9 22k, 15x15 43k; lit 65k; no control rods > 110k |
| PWR heavy water / sodium, held at the alarm limit | 5..16 | 5^3 2.5k / 2.6k (water 2.3k); 9x7x7 21k / 22.7k (19.5k); 16^3 97k / 97k (91.5k); simulated |
| Watz | 1..8 segments | 23k one; 70k three safe; 200k eight |

- PWR heavy water, rods out: +25 %; heat-limited +9 %. Sodium = best heat-limited, worse breach. Closed loops: coolant only lost in a meltdown.
- RBMK `heat_pace` 0.2 scales every thermal rate, `eu_per_degree / heat_pace` => output unchanged, dynamics 5x slower.
- RBMK FEW RODS = dry run 6000 ticks ahead, AZ-5 at 200 ticks, peak > meltdown. Refresh 7.5 s, only while a desk / screen reads.

## Traps
- GT `CustomItemStackHandler.deserializeNBT` forces the saved size back to the constructor's => `ResizableStorage` for variable machines.
- `Level.getSeaLevel()` = 63 whatever the generator.
- Masked casings block light => model needs its own.
- Screen / desk data publishes every 10-20 ticks => game tests wait, never assert at once.
- WFLib ignores a second probe press by the same player within its interval => fresh `FakePlayer` per press.

## Measured (2026-12-27, delivered at the cable end, defaults)

| Plant | EU/t |
|---|---|
| Firebox + Stirling | 12 |
| Large engine, diesel, steel cylinders | 630 |
| ZIRNOX, 24 uranium rods -> one steam turbine, 3 titanium rotors | 1 120 of 2 300 in steam |
| 2 160 mB/t supercritical (full Watz) -> one turbine, 4 HSS-E rotors (takes ~990 mB/t) | 18 000 |
| same -> one turbine, 4 neutronium rotors | 34 800 |

- MAGNOX, 24 uranium rods, no steam consumer: cold -> limit ~11 s => alarm = vessel holds `burst_alarm_ticks` past its limit; a forecast cannot give 30 s.
- Uranium rods: ~20% burnup in 9 min before life x1.5.
- Rotor flow, inertia ~ `power^3`: linear => no material takes Watz steam (GT power span 100-400 %). Titanium sized to ZIRNOX.
- ZIRNOX turbine needs > 1 HV energy hatch (1 024 EU/t); less => slow overspeed.
- GT pipes + hatches deliver in bursts => `steam_chest_ticks`; without it matched supply counts as starved.

## Proposed (not ruled)
### Cable loss, ULV-MV insulated (in; figures not ruled)
| size | 1x | 2x | 4x | 8x | 16x |
|---|---|---|---|---|---|
| loss, x material base | 0 | 0 | 1 | 2 | 3 |

- Bare wire: GT loss. HV+: GT loss.
- Loss is integer EU: 1 EU at LV = 3.1 % per block, no finer step.
- Open: parallel 1x / 2x lines = lossless amperage.

### Storage wear (in; figures not ruled)
- `wear += EU * stress(level) * rate * heat / (nominal * life)`; low near full, steep near empty; no cycle counting.
- `usable = nominal * 0.7^refurbs * (1 - 0.4 * wear)`; `wear = 1` => dead, refurbish only.
- Battery cap `V * 12000 t`; substation block `V * 16 A * 24000 t / 162` => EV 4.85M (GT 150M).
- Buffer: one pooled charge; any slot access writes back. wflib EMP drains items => flush first.
- Substation: one wear value per battery type, kept by controller position. Replaces the GT passive drain: 15 % lost on charging, leak 5 %/h x (maintenance problems + 1).
- Gaps: battery-consuming recipes launder wear (crystals + orbs: `#wfcore:unworn_ingredient` refused once worn or refurbished; pack drops the lapotronic unpacking recipes); moving the controller resets substation wear; energy above shrunken capacity lost; pool rebuilt per read while a screen / Jade is open; no JEI entry for refurbishing.

### Early + single-use batteries (in; figures not ruled)
| item | LV | MV | wear rate |
|---|---|---|---|
| lead-acid | 50k | 200k | 2 |
| single-use | 60k | 240k | none |

- `chargeable = false` => no pool, wear, refurbishing; buffer charge skips it.
- Untagged: no `gtceu:batteries/*`.
- Pack research `batteries`: cadmium, lithium, vanadium, lapotronic orb + cluster. Crystals: anomaly artefact as seed + lithium (user, 2026-12-30).

### Tool battery swap (in)
- Gaps: recipes consuming a tool lose its battery; so does a break outside `ToolHelper.damageItem`.
- Breaking with a swapped battery => power unit of 0 capacity. Broken by crafting => battery replaces the power unit.

### Climate (in; figures not ruled)
- `Climate#ambient` = one source; read on load / form, never per tick.
- Gas turbine `±5 %`, reference 15 °C. Engines: site `< 5 °C` => `-3 %`, cold start `4 t/°C`.
- Transformer: `T_amb = 293 + (site - 19)`, `T_max` absolute. Nether: uncooled rated load trips.
- Cold => less usable battery capacity, slower charge. Heat => faster wear.

### Steam main (in; figures not ruled)
- HP / superheated / supercritical only; `64 000 mB/t`; no buffer => split, save, unload conserve steam.
- Tessellate: worker push -> owned neighbours only; cross-region = level tick pull, endpoints leased.
- Gap: push-only source -> foreign-region sink gets nothing.
- Burst under pressure = puff only; damage not ruled.

### Steam grades
| grade | EU/mB | source |
|---|---|---|
| steam (GT) | 0.5 | any boiler, turbine exhaust |
| high pressure | 2 | steel boiler+, reactor |
| superheated | 8 | superheater on HP |
| supercritical | 32 | late boiler |

- Turbine exhaust = next grade down: 1 mB -> 3 mB lower grade + 1/4 of its EU. NTM uses x10 per grade; x4 here.
- Reactor output = HP; superheating it needs separate heat.

### Turbines
Oracle: `GTNewHorizons/GT5-Unofficial@f07520bf4` `TurbineStatCalculator`, `MTELargeTurbine*`; NTM `TileEntityMachineTurbineGas`.

- Stage = one rotor, own optimal flow (GT5 curve): under => `flow^2/opt`; over => consumed, falling efficiency.
- Steam: stages in series, one per grade; exhaust of a stage feeds the next. Volume x3 per grade => rotor size grows down the shaft. Weakest stage limits; surplus -> bypass hatch, no room => vented.
- Gas: compressor rotor -> air -> max fuel; turbine rotor -> optimal EU/t. Flame temperature > rotor limit => wear.
- Gas exhaust = heat -> recovery boiler -> high-pressure steam -> steam turbine. Combined cycle = player-built, no single block.
- Inertia: slow spin-up on fuel, flywheel run-down. Overspeed on load loss => trip, or rotor thrown.
- Lubricant required; none => bearing wear.
- Numbers through KubeJS as reactors.
- Open: fixed length vs player-chosen stages; governor (auto valve) as upgrade.

### Combustion engine
- Settings: injection timing, fuel per stroke. Ideal timing from fuel + rpm.
- Early => knock -> cylinder damage -> blowout. Late => low output, hot exhaust.
- Server: one aggregate step per engine; strokes client-only.

## Open
- `ev_fluid_drilling_rig` needs 1 920 EU/t > HV RTG hatch => not whitelisted.
- PWR primary pump cap 100k EU/t (flattens sodium at 16^3), exchanger 97 % + superheated steam: not ruled.
- PWR controller broken => coolant charge lost.
- RTG pellets Sr-90 12 EU/t 21 d, Pu-238 32 EU/t 14 d, Po-210 64 EU/t 3 d: not ruled.
- Glyphid farm in (`WFGlyphids`); yields, pace, strain figures: not ruled. Air collector in (`WFAir`, `WFReactors` `air_collector`); yields, power, filter life: not ruled.
- Growing tower yields, light + burn figures of Solaris: not ruled.
- Refurbish loss (30 % proposed).

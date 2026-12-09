# Worldgen preview + wfworld editor

Live viewer of the world's real generator (any datapack) + in-game wfworld editor. Port target: `worldgen-workspace` (Go): generator (`internal/world`, `roads`, `econ`) and preview page (`web/index.html`).

## Rulings (user, 2026-11-29)
- Goal: 100% feature parity with the Go app (settings, terrain sliders, bands, resource layers/veins, zones, chunk paint, anomalies, ore-distribution generator, export/save/load).
- Placement: Create World screen (Preview + Warfactory "Customize") + in-game. Dedicated server: viewer only, server CPU, tiles streamed (op 2).
- Native code permitted, avoided: GL 4.3 compute + JVM.
- Create World default world type = `wfcore:warfactory`.
- Apply (Create World) -> pack in temp datapack dir as `file/wfworld`, `wf_worldgen` deselected; vanilla copies it into the world.

## Generator port (`common/worldgen/wfworld/`)
- Registry-free; parity `WfPackParityTest` vs Go fixtures (`WFWORLD_JAVAPORT=1 go test ./internal/build -run JavaPort`): every pack file by value, README text, problem texts, road network; 42 cases (presets, WF2 configs, sea 120, circle, lobes 0, injectors, rock modes, relief, anomalies, invalid, 24 layouts).
- Bit parity needs Go's amd64 math: `GoMath` = asm `Hypot`/`Log`, Cephes `Sin`/`Cos`/`Atan2`; `java.lang.Math.hypot` => 22/42 cases 1 ulp off (mutation check).
- Go asm `log`: `cmpnlt` => `f1 <= sqrt2/2`, source says `<`.
- Go constants fold exactly: `4/Pi`, `(0.126+0.177)/2`, `(63-136.16)/144` via BigDecimal; `java` double ops differ.
- `GoRand` = rand/v2 PCG-DXSM (roads), `PyRandom` = CPython MT (layout).
- `Econ` vs Go `econ.Generate`: resources within 1e-12 rel, report lines as a set (`EconParityTest`). Go sums over random map order, `sort.Slice` unstable => not bit-stable in Go either.
- Econ input = derived snapshot `assets/wfcore/wfworld/econ.json` (ages, demand, veins, yields, default params; `WFWORLD_JAVAPORT=1 go test ./internal/econ -run JavaPort`); raw economy.json 8.8 MB not shipped. Regenerate after gt-economy changes.

## Live session (`wfworld/live/`, `client/preview/editor/`)
`WfConfig` -> `WfPack` (memory) -> `MemoryPack` over base packs (generated packs `wf_worldgen`, `file/wfworld` excluded) -> `RegistryDataLoader` reload of density_function, noise, noise_settings, wfcore rock_layers (noise_settings refs it), lithostitched worldgen_modifier -> lithostitched wraps (private registries: no restore) -> `RandomState` -> `PreviewEngine` + `AllocationIndex` (every pack's resource_allocation + this config's).
- Terrain reused while only resources/anomalies change (Go terrainKey); roads by Go roadKey.
- Overview grid (Go Report): EvalIDs at `(floor x, 64, floor z)`, plain compute via `PreviewEngine.points`; classes, height stats, land/river %.
- Roads routed on the export grid (288 over 1.22 R) => preview == exported network; Go preview routes on its overview grid.
- SP catalog: WarforgeAPI via `server.submit`.
- Editor allocation: `AllocationIndex.build(.., strict=false)` => unknown targets = problems only (Go); server build strict => same pack throws in-game.
- Econ deposits: 15 gt-economy `wfcore:*_deposit` types = `WFDeposits.ECONOMY` (GT raw-ore drill output), `stock(false)` => allocation-only, stock scatter mix unchanged.
- Econ claim veins: 12 `wf2.veins.*` = `Warfactory-2/config/warforge/veins.toml` ids 7-18 (GT raw ores; overworld weight = share x 0.45, dim total <= 1.0 or WarForge drops veins). WarforgeAPI = server thread only => Create World reads `config/warforge/veins.toml` (file WarForge loads); absent => unchecked.
- No `mushroom_fields`: generator (Go + Java) wraps router `continents` with `max(marker, -1.04)` (vanilla mushroom band [-1.2, -1.05]); router only => terrain unchanged. Go Python-parity test exempts the file; `TestMatchesJava` dumps recaptured (`mc-harness` `wf_density_recapture.mjs`).
- Viewer fallback: engine built inside the wrap window, `captureRegistryFields` wires every registry DF before `restore` => field views wrapped; biome injectors applied.
- Biome injectors: `LithostitchedCompat.injectBiomes` = `BiomeInjectorManager` per stem (unwraps a live `InjectorBiomeSource` first). Harness: `injectors` fixture config, preview biomes == created world at 1154 points (21 river).
- Starting config: top generated pack's `wfworld.json`, else `layout.json` config (wfworld build), else defaults.

## Divergences from Go preview
| Go | wfcore |
|---|---|
| height = `144*topography+136.16` | map: exact `final_density` column scan; stats/roads/chunk window: Go formula |
| biome classes map | View `classes` (overview grid) + real biomes (`BiomeSource.getNoiseBiome`) |
| +z up | +z down (MC); hillshade light flipped to stay NW |
| page fields float32, JS `toFixed`, MAGMA/VIRIDIS fixed scales | doubles, Java `%.Nf`, auto-range field colours (ruling 2026-11-29: last-digit/cosmetic parity not pursued) |
| fixed n^2 overview maps | tiled slippy map; overview grid only for stats, layer tint, contours |
| eager spline points | lazy: only bracketing points run |
| two maps side by side | one map, View = biomes / classes / terrain (+ layer tint) / density / richness / zone |
| click moves chunk window | shift-click (left-drag pans) |
| catalog file | live registries (`ResourceCommands.catalog`) |
| export = dist dir or zip | zip `<gamedir>/wfworld/<ns>_worldgen.zip`; save/load `<gamedir>/wfworld/*.json` |

## Pipeline (VM)
`randomState.router()` (wired) -> `DfLowering` -> `DfGraph` (hash-consed) -> `VmCompiler` -> `VmProgram` -> `CpuVm` | `vm.comp`.
- Stages: COLUMN (y-independent, once/column, live to end) -> CORNER/BLOCK per y of height scan -> CLIMATE, FIELD. Stages independent except COLUMN values.
- Height = `iterateNoiseColumn` at cell corners: INTERP = `lerp(dy/cellH, lo, hi)` of corner values.
- Climate lowered NoiseChunk mode (flat_cache y=0); FIELD plain mode (== `compute`, F3 debug).
- Unknown DF type -> `JAVA` op (calls `compute`) => CPU only.

## Measured (WF2 pack seed 0, lithosphere 1.8.1, 2026-11-29)
| | |
|---|---|
| CPU VM vs vanilla | heights 512/512 == `getBaseHeight(OCEAN_FLOOR_WG)-1`; 39 fields bitwise == |
| router DAG | 765 nodes, 41 regs, 11 column values, 2 interp, 50 noises |
| CPU column | 97 us (1 thread) vs `getBaseHeight` 19 ms |
| CPU tile 130^2 | 64 ms, 23 threads |
| GPU tile 130^2 (7900 XTX, radeonsi) | 8-10 ms; 7-38x CPU |
| Java pack build | 10-450 ms per config (layout raster dominates) |

## Status
| part | state |
|---|---|
| lowering, compiler, CPU VM | done, bit-exact (`/wfcore_preview selftest`, harness `wf_preview_selftest.mjs`) |
| GLSL VM `vm.comp` | done; `/wfpreview gpucheck`: biomes ==, heights <= 3/16900 off by 1 (f32) |
| viewer: biomes/terrain/field, hillshade, roads, grid, inspector, profile, teleport | done, `wf_preview_client.mjs` |
| generator port + roads + econ | done, Go parity tests |
| editor (Create World Preview/Customize, `/wfpreview edit` SP what-if) | done, harness `wf_editor_create.mjs`: build, reroll, layer+zone, 6 views, panels, anomalies, econ attempts, export, apply -> create -> in-game reads `file/wfworld` |
| allocation fields + inspector picks | done; Create World via `AllocationIndex.build(seed, ...)` |
| dedicated server `PreviewNet` (op 2) | written, unverified; viewer only |

## Gaps
- FastNoise configs unbound.
- Sample spacing >= cellWidth; corners only => exact.
- Aquifers/lava lakes not drawn: water = top solid < seaLevel-1.
- GPU: `JAVA` ops (unknown DF types, end islands) => whole program CPU.
- GPU coords float: |x| > 2^24 inexact.
- Overview/roads/chunk-window fields CPU only (`PreviewEngine.points`).

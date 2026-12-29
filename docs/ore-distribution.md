# Ore distribution on wflib `world`

GT systems, deposit lists and the gt-economy generator plug into wflib `world.api` (`integration/wflib/world/`); generator/editor docs: WF-Ballistics `docs/world.md`.

- Econ input = derived snapshot `assets/wfcore/wfworld/econ.json` (ages, demand, veins, yields, default params; `WFWORLD_JAVAPORT=1 go test ./internal/econ -run JavaPort`); raw economy.json 8.8 MB not shipped. Regenerate after gt-economy changes.
- New-world default rules = `econ.json` default params, empty seed suffix (`wf2_auto.json` zone seeds); layout follows level seed. `wf2_auto.json` not read: dial changes reach new worlds via regenerated `econ.json`.
- `Econ` vs Go `econ.Generate`: resources within 1e-12 rel, report lines as a set (`EconParityTest`). Go sums over random map order, `sort.Slice` unstable => not bit-stable in Go either.
- `WfPackParityTest` stays here: Go fixtures name `gtceu:*` / `wfcore:deposit` systems => needs them registered (`WorldTestSystems`).
- Econ deposits: 15 gt-economy `wfcore:*_deposit` types = `WFDeposits.ECONOMY` (GT raw-ore drill output), `stock(false)` => allocation-only, stock scatter mix unchanged.
- Econ claim veins: 12 `wf2.veins.*` = `Warfactory-2/config/warforge/veins.toml` ids 7-18 (GT raw ores; overworld weight = share x 0.45, dim total <= 1.0 or WarForge drops veins).

# Keys

- New bind: unbound + menu item, unless combat-frequent.
- In-world bind: `KeyContext` / `ScopedKeyContext` (wflib), never `IN_GAME` by reflex. `matches()` ignores context => `isActiveAndMatches`.
- Two actions on one key in one context: the situational one `KeyClaims.claim`s; the other checks `taken`.
- Third-party default: `WFKeyDefaults`.
- Default menu: `assets/wfcore/minemenu/menu.json`, seeded only when absent; edits never reach existing menus. Wrong field name (`clickAction` != `action`) => slot reset, log `missing a click action`.
- Existing `options.txt` binds win; new defaults need Reset Keys.
- Player list: unbound; menu `toggle` entry (vanilla draws only while held).
- Chat on Enter: repeats dropped (`ChatKeyRepeatMixin`), else held Enter closes and reopens chat.
- Player docs follow a default change: `assets/wfcore/wiki/controls.md` (by hand), sheet below.
- Player sheet: `wf2-ui-theme/docs/controls/`; `keys.json` = in-game dump (name, category, categoryTitle, title, default key, default modifier, context), then `python3 gen.py`. Wheel rows are hand-listed in `gen.py`.

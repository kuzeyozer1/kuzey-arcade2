# Fracture Bedrock tests

Test scripts for a Bedrock Dedicated Server. They are **not** part of the add-on:
`build.sh` only packs `packs/`, so players never get these files.

- `selftest.js`: menu, coins, health, presets, powers, economy and other features (`/scriptevent ftest:go`)
- `ktest.js`: kit rules: ops-only kits, inventory replace, cooldowns, no cooldown for ops (`/scriptevent ftest:kits`)

How to run them:
1. Copy both files into `packs/Fracture_BP/scripts/` on a **test** server only.
2. Add `import "./selftest.js";` and `import "./ktest.js";` at the end of `main.js`.
3. Add `{"module_name": "@minecraft/server-gametest", "version": "1.0.0-beta"}` to the
   dependencies in `manifest.json`, and turn on Beta APIs for the world.
4. Start the server and run the scriptevent. Results print as `TEST PASS ...` / `KTEST PASS ...`.

Undo steps 1 to 3 before building a release.

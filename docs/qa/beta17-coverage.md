# Beta.17 Friends.7 coverage audit

Reviewed exact production base `1cbc918fddff96ee5aec4ef61c9c0d7114d1531c` (Minecraft 26.1.2 / Java 25).
This is a tester candidate, not exhaustive release certification.

- Static registration inventory: 256 distinct concrete `ModuleManager.register(new ...)` calls in `ChromaVisualsClient.registerModules`. `FeatureGroups` declares 31 possible menu groups; groups are wrappers around existing parts, not 31 additional gameplay functions. They are installed only if at least two existing visible parts match.
- The documented Info fixture covers 74 of those 256 concrete registrations (all matching `AssistModule` classes), not all concrete features. Re-run: 74 × 8 states plus toggle lifecycle, 721 assertions, PASS. It checks menu/player/target/clock/dimension/disconnect/rejoin data transitions with small game API doubles, not pixels or an actual Minecraft world.
- Other concrete modules (182) are outside that fixture. They are **not** all untested: separate Gradle checks and earlier actual Fabric scenarios cover specific renderer, HUD, profile, social, minimap, media/state-machine and world transitions. Do not add the 74 fixture count to the old lifecycle pass count; they overlap and measure different conditions.
- Historical RC.4 lifecycle run had 167 PASS / 119 SKIP / 0 FAIL; that is not a fresh .7 measurement or exhaustive feature testing. .7 real-client aggregate includes the specific [backup preview/undo/overwrite scenario](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52031560376), not blanket certification.

## Persistence/transition regressions

The profile-persistence fixture exercises production setting classes, Module/ModuleManager/ModuleGroup, both config stores, and LocalProfiles on an isolated temporary filesystem with synthetic modules. No user profile or connected account is used. Checks: partial configuration before onEnable, group mirroring, keep/import of nested and module keybinds, both config files reloaded, Undo, failure of an enable callback, failure to write each of the two files, an unverifiable disk rollback, corrupted-primary backup reload, untouched unrelated data, and nonportable device-only permission exclusion from capture, export, comparison, import and ordinary config load/save. It does not establish GPU rendering, actual module-specific callbacks, permissions of a particular user's filesystem, or raw multi-file atomicity during power loss.

## Priority gaps requiring distinct acceptance tests

- Real GPU / low-memory devices and arbitrary Sodium/Iris combinations or shaderpacks. Headless/offline pixel and selected-shader checks do not measure physical FPS or latency.
- Real multiplayer/server lifecycle and server rules; the social fixture uses synthetic local relay accounts. Session retirement is tested in Info and specific world/render/HUD scenarios, not every optional module or packet ordering.
- Native OS integrations (system audio, recording, volume hotkeys, presence/Discord) cannot be inferred from pure Java callbacks or a Linux headless smoke. No external communication is required by these fixture tests.
- All visual option combinations, every event-triggered effect, uncommon items/biomes/entities, and real key conflicts with other mods. A toggle pass only establishes that the tested toggle didn't fail in that scene.
- Existing user-specific files, arbitrary modpacks, and unknown server-specific/network cases are intentionally not accessed by this audit.

See the [74 Info matrix](assist-beta16.md), [historical component evidence](beta16-rc.md), and [release checklist](../RELEASE-CHECKLIST.md) for exact limitations and remaining gates.

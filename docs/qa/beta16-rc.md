# Beta.16 RC.4 integrated QA / Объединение QA

RC.4 stages additional focused corrections on exact RC.3 production baseline `bc1b782afa0334e30a1fdaf1fc182a88e2d6af77` ([RC.3 build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51827904087)). No test-only client fixtures enter the runtime JAR.

| Component | Exact production commit and component build | Actual isolated-client evidence |
|---|---|---|
| Ender-chest identity | [715d977b](https://github.com/ONLINELIBHTML/ChromaVisuals/commit/715d977b26f50f77f109401eb15f83f9b476e7d9) · [build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51834000923) | [6/6 stages](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51834107788) on test-only child `3712ee19dbabfe1113c6d70b6c96642eb2ac334b` |
| HUD notice lanes | [bfceaea7](https://github.com/ONLINELIBHTML/ChromaVisuals/commit/bfceaea78535f97be47bcc256ec4c5e7edc41b24) · [build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51834190488) | [8/8 HUD cases and disconnect](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51834283658) on test-only descendant `6296c74528ef6d0c8f949bc19ddd6b558380a966` |
| Custom Sky / Iris | [38ebe9f7](https://github.com/ONLINELIBHTML/ChromaVisuals/commit/38ebe9f7655c0261849606ddd588f658c261b5a6) · [build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51834573413) | [Four-profile normal-frame pixels + occlusion + cleanup](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51834676488) on test-only child `267cf197d5bb010645cb3968db1028421bb428ad` |

The two-world test creates two disposable local saves with the same displayed name, captures different exact stacks by opening vanilla ender chests, re-enters both worlds, and compares the original shared history byte-for-byte. New local snapshots are a dedicated ChromaVisuals JSON sidecar in each save root, keyed by player UUID. No absolute paths are serialized and no vanilla save data is changed. Old `world:<name>` records cannot reliably be attributed to any one save and remain untouched by the local code. **Open your ender chest once per local save after upgrading.** Existing remote keys retain their format; remote persistence is covered by Java storage regression, not a live multiplayer session.

HUD placement now avoids the standard right-side vanilla toast lane, watermark and the Dynamic Island when their visible bounds intersect. A notice owned by the island is not drawn again by Notifications; other queued notices still appear. The real HUD fixture checks the narrow viewport, vanilla toast coexistence, duplicate notice pixels, and the existing focused HUD scenarios. Saved custom positions are retained; intentionally crowded manually placed widgets can still overlap.

Custom Sky now gets its own glow pipeline when Iris is loaded, using the optional public sky-program API if present. The general-purpose in-world glow pipeline remains unchanged. Four actual local client profiles (plain Fabric, Sodium 0.9.4, Iris shader off and the tested minimal pack active) compare normal frame pixels for Horizon Glow, Aurora and snowfall; a wall checks occlusion, and disconnect checks resource cleanup. The fix restores previously missing sky effects in the tested active-Iris profile. It does not promise compatibility with arbitrary shader packs.

Regular CI now verifies the versioned runtime JAR plus its matching sources JAR. The sources gate checks the complete tracked main Java/resource tree, permits only the documented exact version-placeholder substitution in fabric.mod.json, rejects missing/extra/changed files, and prints a SHA-256 for the sources artifact. Five added unit tests cover positive, missing, extra, changed and version-expansion cases. The runtime gate remains independent.

The component runs above establish their specific sources, not blanket assurance on arbitrary hardware/modpacks. Consult RC.4's exact normal build and separate post-merge client tests for the combined snapshot. Public-server behavior and measured GPU/low-memory performance remain separate checks.

<a id="rc4-artifacts"></a>
## RC.4: файлы и результаты / Files and results

**For testers / Для тестеров.** [Точный код / Exact source tree](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/d56190c7b4322a9eaf7b622fcdbb05f843597610) · [Сборка / Build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51835104625) · [Архив CI / Tester artifact](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51835104625/artifacts/17868220972). The Actions artifact can require GitHub sign-in and can expire; it is not an anonymous public release page. / Для скачивания артефакта может требоваться вход в GitHub; срок хранения ограничен. Публичный релиз этой ссылкой не заменяется.

| File / Файл | SHA-256 |
|---|---|
| `ChromaVisuals-1.0.0-beta.16-rc.4.jar` (install / в папку mods) | `0410487ab7a3333a26d4392d0c5c24e9065e320171434c47885a5cd6aed11078` |
| `ChromaVisuals-1.0.0-beta.16-rc.4-sources.jar` (source only / не устанавливать) | `cde001fea171b5f6a25eadb3f11b4e54f469b0c51f9c6bc226f1c13041b87246` |

**Что проверено / What was tested on RC.4**

| Test / Проверка | Result / Результат |
|---|---|
| [Isolated Fabric client / Локальный Fabric](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51835295359) | Lifecycle: 167 passed, 119 skipped, 0 failed. A toggle/lifecycle pass is not a full gameplay test of a feature. / Успех запуска/отключения не доказывает работу функции во всех игровых сценариях. |
| [Active Iris and plain Fabric / Iris с тестовым паком и обычный Fabric](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51835165951) | Normal-frame comparison passed for sky, aurora and occlusion in the tested scenes. / Сияние, небо и перекрытие блоками проверены на игровых кадрах. |
| [HUD](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51835160795) · [Local saves / Локальные миры](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51835197534) | HUD 8/8; isolated same-name saves 6/6. / HUD: 8 из 8; раздельные сохранения с одинаковым именем: 6 из 6. |

**Один пользовательский тест на ПК, 26 декабря 2026.** За 5–10 минут с визуалами игрок не заметил сбоев, лагов или вылетов. Сообщено 40 FPS без визуалов и 48 с ними. Данные P99, параметры сцены и точная конфигурация для этих двух замеров не записаны в отчёте; из них нельзя заключить, что мод ускорил игру. Производительность на других устройствах, реальный мультиплеер, произвольные шейдерпаки и нативные медиафункции Windows этим не проверены.

**One player test on a physical PC, 26 December 2026.** No noticeable problems, lag or crashes during 5–10 minutes with visuals enabled. The report gave 40 FPS without visuals and 48 with them. It did not include P99, matched scene settings or the exact system configuration; these numbers do not establish a performance gain. Other devices, real multiplayer, arbitrary shader packs and native Windows media were not validated by that test.

## Historical RC.3 integration

This release-candidate branch is not the stable release. The exact base is cd131923d8caa492646c46642a42ef34cb3f5edd.
The six QA component histories are preserved in merge parents:

| Area | Component commit |
|---|---|
| Info | `26b57aa95b632070d919a45a09b7a4972b7c4b5a` |
| Render core | `e6e827bf7c0b13d938c8fd0f8cc4c6ab0e3bd73c` |
| HUD and media | `518661e3b10bbfe693829c8db0ab08a9899cf9d7` |
| Visual / effects | `bacf5d044ccaa380eb2da69940c2a3db1acf6600` |
| Config / GUI | `847bf29c521f8c6b17222e689346f33bf0b92a9c` |
| Utility / world | `f050277ba44c7438af2e8fae63b057f227ff43c8` |

The integration also connects the media shutdown routines to the client stop callback
and registers all additional QA checks under Gradle's `check` lifecycle.

Automated layers:
- Gradle build against the real Fabric 26.1.2 API with Java 25.
- Headless Java regression suites (registered under `check`).
- `python3 -B scripts/qa/assist_fixture.py`: all 74 registered information-module callbacks on game API doubles.
- Package verifier unit tests and inspection of the exact runtime JAR.

The current workflow run is available under Actions. CI conclusions apply only
to the exact commit they build. A real Minecraft/GPU session, multiplayer server
rules and measured performance are separate acceptance criteria. See
[release checklist](../RELEASE-CHECKLIST.md).

[Information QA matrix](assist-beta16.md).

## RC.1 → RC.2: real-client disconnect crash

RC.1 `b2ecdb9a3846bb9912ae5005f99c21a78c45e702` passed the
[build and package gates](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51823722886)
(17 Gradle regression entry points, 721 fixture assertions, 13 package verifier
unit tests). The subsequent [actual-client smoke (FAIL)](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51824293004) on a test-only descendant of RC.1 revealed a native crash on leaving
the world: the disconnect hook could run on a Netty IO thread and called GPU
resource cleanup from there. The review also identified similar disconnect-time
thread risks in the hand shader and world-render buffer cleanup. RC.2 carries
the production fixes and requires the
same build gates plus a fresh actual-client smoke on its exact source snapshot.
The synthetic/headless gates alone cannot establish this result.

## RC.2 → RC.3: independent functional regressions

RC.2 `4377f89d4b4b57e5f36273a4db50673466c3fd12` passed
[build and package validation](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51825005263)
and [the actual local client smoke](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51825043020).
Follow-up tests intentionally exercised data and rendering transitions rather than
only toggling modules. The [actual Assist functional run](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/51826332092) passed 16 stages, including
real local packets and delayed heartbeats, dimension transfer, long item names,
HUD viewport, and death/rejoin. It also observed two stale panel handles after
disconnect, prompting the additional session cleanup.

Six focused production fixes are merged in RC.3. Their source parents are:

- Assist HUD: `c2a8666e300acded42ab142bdff04d801f0ed8df`
- Calculator: `e6054566f912dcd6c1619a64a20f6adc8a0be914`
- Status HUD bars: `02790254520320d8dc875aa8fe6920cc8d7ae17b`
- Sodium compatibility: `718ca623a5d5e460e893b7373b4b23048f4274c6`
- Studio localization: `72e2832da5e61ec883bc57895c1134c792967bc3`
- Iris-active hand resources: `00fa5371a133384d2237c1ecbdfe02d04708415f`

Independent test-only descendants
exercise the final production snapshot and are not packaged in the runtime JAR.

| Area | Functional defect fixed |
|---|---|
| Assist HUD | Release stale data and owned world/player/session references on disconnect, ignoring late prior-connection events |
| Calculator | Exponentiation precedence including signed powers |
| Status HUD bars | Keep the drawn rectangle and editor hit bounds within the viewport without changing saved coordinates |
| Sodium compatibility | Ignore late world callbacks for an already retired renderer session |
| Studio localization | Keep expanded RU/EN strings within narrow control bounds |
| Iris-active hand rendering | Retire glint resources when a delayed render callback follows disconnect, even with an active Iris shader pack |

Actual test runs are valid only for their exact code snapshot. Remaining cases
requiring a real second multiplayer client, arbitrary hardware, OS integrations,
or public-server rules cannot be inferred from these local runs.

## Residual risks / Остаточные риски

ChatTranslatorModule and FunTimeHelperModule were left unchanged. Future work should
review whether asynchronous translation output can survive a connection change and
whether server-specific event/cooldown displays can retain stale context. No
external translation request, live server test, or server-rules change is included.


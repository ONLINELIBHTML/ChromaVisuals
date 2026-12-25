# Beta.16 RC.1 integrated QA / Объединение QA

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

## Residual risks / Остаточные риски

ChatTranslatorModule and FunTimeHelperModule were left unchanged. Future work should
review whether asynchronous translation output can survive a connection change and
whether server-specific event/cooldown displays can retain stale context. No
external translation request, live server test, or server-rules change is included.


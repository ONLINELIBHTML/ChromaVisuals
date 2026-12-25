# Beta.16 RC.1 integrated QA / Объединение QA

This release-candidate branch is not the stable release. The exact base is cd131923d8caa492646c46642a42ef34cb3f5edd.
The six QA component histories are preserved in merge parents.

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

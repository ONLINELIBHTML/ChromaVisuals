# ChromaVisuals — release-кандидат / release candidate

Этот чек-лист относится к Minecraft Java Edition **26.1.2** и текущей тестовой сборке: её версия берётся из `gradle.properties`, SHA коммита указывается в `build-manifest.json`.
Он описывает критерии выпуска, **а не подтверждённые результаты тестов в игре**.
A build that passes the package checks is not yet a GPU-tested release.

<a id="player-help"></a>
## 1. Установка и помощь / Install and troubleshoot

**RU**

1. Создайте отдельный экземпляр Minecraft **Java Edition 26.1.2** в привычном
   лаунчере. Используйте Java 25 и Fabric Loader 0.19.5+ для этой версии игры;
   рекомендуемые версии сборки указаны в gradle.properties. Установите совместимый
   Fabric API. Loader 0.19.5 — нижняя граница из метаданных; Friends.13 прошла
   [отдельный smoke-тест](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52329156618)
   с Fabric API 0.155.5+26.1.2 на программном GPU (главный экран, J и одиночный мир).
   Рекомендуем версию сборки 0.20.1; это не проверка всех эффектов и модпаков.
   Minecraft 1.21.x, Bedrock, Forge/NeoForge не заявлены совместимыми.
2. Закройте игру. В папку mods экземпляра добавьте runtime-файл
   ChromaVisuals-<version>.jar. Не устанавливайте -sources.jar, ZIP артефакта
   Actions или одновременно две версии мода. Установку выполняйте из официальных
   источников проекта: https://github.com/ONLINELIBHTML/ChromaVisuals.
   Preview — не стабильный релиз; сборки Actions предназначены для тестеров.
3. Зайдите в одиночный мир, нажмите J, откройте Studio. Для слабого ПК:
   Performance → Optimization → Laptop 4 GB; при необходимости Potato.
4. Если Minecraft не запускается, проверьте версию игры, Java, Loader и Fabric API
   в сообщении загрузчика. Если J не открывает меню, проверьте привязку клавиш
   ChromaVisuals. Если проблема появляется только с Iris, сначала выключите
   shader pack. Некоторые эффекты намеренно уступают активному паку Iris.
5. Не удаляйте настройки при первом сбое. После выхода из игры сохраните копии
   config/chromavisuals, options.txt и, при наличии, настроек Sodium/Iris.
   Проверьте чистый отдельный экземпляр. Для отката верните один предыдущий JAR
   и старую копию настроек вместе. При использовании истории эндер-сундука сохраните также сам мир: файл `chromavisuals-enderchest-v1.json` лежит в папке соответствующего сохранения.
6. Для обращения в [Issues](https://github.com/ONLINELIBHTML/ChromaVisuals/issues)
   подготовьте версии мода, игры, Loader, API, список остальных модов, модель GPU
   и драйвер, рецепт воспроизведения и нужные строки logs/latest.log или crash-reports.
   Уберите из журнала токены, переписку, приватные адреса и идентификаторы
   перед публикацией. Не нужно отключать антивирус или менять Java вне экземпляра.

**EN**

1. Create a separate **Minecraft Java Edition 26.1.2** instance in your usual
   launcher. Use Java 25, Fabric Loader 0.19.5+ and a compatible Fabric API.
   Loader 0.19.5 is the declared minimum; Friends.13 passed a
   [separate smoke test](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52329156618)
   with Fabric API 0.155.5+26.1.2 on a software GPU (title, J menu and single-player).
   Prefer the build's 0.20.1; this does not test every effect or modpack.
   Minecraft 1.21.x, Bedrock, Forge and
   NeoForge compatibility is not claimed.
2. Exit the game. Put the runtime ChromaVisuals-<version>.jar in that instance's
   mods folder; do not install the sources JAR, the Actions ZIP, or multiple
   versions of ChromaVisuals. The [official repository](https://github.com/ONLINELIBHTML/ChromaVisuals)
   is the source of download information; previews are tester builds.
3. Enter a single-player world and press J. Open Studio. On low-end hardware use
   Performance → Optimization → Laptop 4 GB, or Potato if needed.
4. If launch fails, read the loader's version/dependency error. If J does not
   open the menu, check keybindings. If an issue is specific to Iris, disable its
   active shader pack first; some ChromaVisuals effects deliberately yield to it.
5. Before changing anything, exit the game and back up config/chromavisuals,
   options.txt and Sodium/Iris configs. Try a fresh separate instance. Restore the
   previous runtime JAR together with its matching config copies to roll back. Back up the world as well if you use ender-chest history: `chromavisuals-enderchest-v1.json` lives in that world's save folder.
6. Report issues with versions, GPU/driver, other mods, steps to reproduce and
   relevant logs/latest.log or crash-reports. Remove tokens, private addresses,
   chats and identifiers from the report. Never disable antivirus to install.

### Удаление / Uninstall

**RU.** Если игра открывается, сначала выключите **Optimization**, пока мод установлен: это запускает восстановление прежних настроек. Завершите игру обычным способом. Уберите только `ChromaVisuals-<version>.jar` из `mods` и запустите тот же экземпляр. Оставьте Fabric API и остальные моды на месте: они могут быть нужны друг другу. Не удаляйте миры или `config/chromavisuals`: там могут быть ваши профили, музыка, заметки и точки маршрута. Если игра не запускается, закройте её, сделайте копии файлов из шага 5 и уберите JAR; при необходимости верните сохранённые до установки настройки.

**EN.** If the game opens, switch **Optimization** off while the mod is installed so it can restore your previous settings. Quit normally. Move only `ChromaVisuals-<version>.jar` out of `mods`, then restart the same instance. Leave Fabric API and other mods in place because they may depend on one another. Keep your saves and `config/chromavisuals`: the latter can contain profiles, music, notes and waypoints. If the game cannot start, quit, make the backups in step 5 and remove the JAR; restore your pre-install settings if necessary.

### Короткий баг-репорт / Short bug report

Скопируйте строки ниже в отчёт, заполните только известное. Не отправляйте весь мир или папку настроек. / Copy these fields into a report and fill in what you know. Do not attach an entire save or config folder.

```text
ChromaVisuals / Minecraft / Java / Fabric Loader / Fabric API:
Sodium / Iris / shader pack (name + version, or off):
Steps and chosen profile / Шаги и профиль:
Expected → actual / Ожидалось → произошло:
For stutter / Для просадок: GPU, resolution, FPS cap, FPS + P99 (ms):
Redacted screenshot or relevant log excerpt / Очищенный скриншот или фрагмент лога:
```

Офлайн-тест: оставьте Chat Translator и FunTime Helper выключенными. Chat Translator при включении может передавать текст чата стороннему сервису. / For an offline test, leave Chat Translator and FunTime Helper off. Enabling Chat Translator can send chat text to a third-party service.

## 2. Build gate / Проверка сборки

For CI and local developers (Python **3.11+**, JDK 25):

    python3 -B scripts/verify_changelog.py
    ./gradlew build
    python3 -B scripts/qa/assist_fixture.py
    python3 -B -m unittest discover -s scripts -p 'test_verify_*_jar.py'
    python3 -B scripts/verify_release_jar.py
    python3 -B scripts/verify_source_jar.py
    python3 -B -m unittest discover -s scripts -p 'test_package_release_candidate.py' -v
    python3 -B scripts/package_release_candidate.py
    (cd build/candidate-bundle && sha256sum -c SHA256SUMS)

Run from the repository root. On Windows use gradlew.bat and the corresponding
Python 3.11+ command. The verifier defaults to the exact runtime filename
derived from gradle.properties instead of picking the first JAR or accepting
a sources artifact. A custom path can be provided:

    python3 -B scripts/verify_release_jar.py 'path/to/ChromaVisuals-<version>.jar'

Replace <version> with the actual version in gradle.properties.

The verifier checks ZIP integrity, ID and version, Java/client/game/dependency
metadata, mixin classes and client entrypoint, representative UI resources and
core Java 25 classes, embedded MP3 decoder, and the project, font and JLayer notice/license resources together with the embedded upstream JLayer source archive.
It prints SHA-256 only if all checks pass. It does not launch Minecraft, validate
every Java instruction or prove compliance with third-party licensing.

Source JAR verification additionally checks every Git-tracked src/main Java file and resource against the source archive, with only the exact documented Gradle mod-version expansion permitted in fabric.mod.json. It rejects missing or unexpected source entries and prints the source archive SHA-256.

RU: команды выше проверяют готовый runtime JAR и соответствие архива исходников рабочему дереву точного коммита. После
./gradlew build их нужно запускать **до** выгрузки артефакта в CI. Совпадение
SHA-256 подтверждает байты, а не работоспособность эффекта на GPU.

### Windows: исходники без замены переводов строк / Preserve checkout bytes

**RU.** Для обычной сборки распакуйте полный `-full-source.zip` нужной версии.
В корне запустите `.\gradlew.bat build`, затем `python -B scripts/verify_release_jar.py`.
Первый запуск скачивает зависимости; `--offline` работает только с заполненным кешем.
Для сверки с Git или повторной упаковки нужен чистый клон. Включённый
`core.autocrlf=true` может заменить LF на CRLF, в том числе в файле лицензии,
байты которого проверяются по SHA-256. Не отключайте проверку и не меняйте
контрольную сумму. Создайте новый клон с локальной настройкой ниже.

**EN.** To build, extract the matching full-source ZIP, run `.\gradlew.bat build`
and then `python -B scripts/verify_release_jar.py` at its root. The first build needs
dependencies; offline mode requires a warm cache. For Git-based verification
or repackaging, make a fresh clone with the setting below. Automatic CRLF checkout
conversion can alter packaged source and resource bytes, including the
hash-pinned upstream license. Keep the verifier and its expected digest unchanged.

```text
git clone --config core.autocrlf=false https://github.com/ONLINELIBHTML/ChromaVisuals.git ChromaVisuals-build
git -C ChromaVisuals-build checkout --detach COMMIT_SHA
```

Замените `COMMIT_SHA` на SHA из `build-manifest.json`. Настройка относится
только к новому клону. / Replace `COMMIT_SHA` with the commit from
`build-manifest.json`. The setting applies only to this clone.

### Что получает тестер / Tester handoff

В `Artifacts` одного успешного запуска: устанавливаемый JAR, соответствующий
`-sources.jar`, ZIP всего исходного проекта, `build-manifest.json` с SHA
коммита и `SHA256SUMS`. В папку `mods` устанавливается только обычный JAR.
Упаковщик берёт содержимое ZIP из Git выбранного коммита, сверяет имена,
байты и права всех файлов. Локальные нетрекнутые файлы не включаются. Для
новой попытки выберите пустой путь назначения через `--out` (сама директория
не должна существовать). Автоматическая сборка не публикует GitHub Release,
не разворачивает сетевой сервис и не заменяет проверку живого меню/GPU.

The manifest records the checked-out commit, mod/Minecraft versions, and artifact
sizes and SHA-256 digests. Install **only** the runtime JAR. The full-source ZIP
also includes build scripts, resources, tests and docs. A clean tracked checkout
and fresh output directory are required. Add `[verify-source-zip]` to the pushed head commit message for a release-candidate
smoke test: before upload CI extracts the full ZIP outside the checkout, runs an
offline Gradle build using the runner’s warmed dependency cache and verifies the
rebuilt runtime. Ordinary pushes skip this extra build. The hashes detect byte changes; they
are not signatures or proof that rebuilding later with different dependencies or JDK will
produce an identical binary. Public release remains a separate manual decision.

## 3. Воспроизводимая матрица / Repeatable acceptance matrix

Создавайте отдельные копии одного экземпляра и мира; не тестируйте на
пользовательском основном экземпляре. Запишите точные версии/оборудование
перед стартом. Use separate instance and world copies. Pin and record exact
mod versions and hardware.

| ID | Instance / экземпляр | Required gate / проверка |
|---|---|---|
| A | Fabric Loader + Fabric API only, plus ChromaVisuals | Clean install, J/Studio, UI, rendering, restart |
| B | A + compatible Sodium (Sodium Extra optional, tested separately if used) | Same as A; change profile, disable Optimization and confirm restoration |
| C | B + compatible Iris, shader pack OFF | Same as B; Chroma effects retain expected behavior |
| D | C, shader pack ON (name/version recorded) | Same as C; Chroma post-processing yields; no layered/black frame, no crash |
| E | Clone A with valid beta.12 config files, options.txt and existing HUD positions | Migration, style/keybind/HUD persistence; restore previous copies if rollback |
| F | HP 4 GB / iGPU, with the same 4 GB physical RAM (not Java heap); first A, then B if compatible | Laptop 4 GB, Potato fallback, frame-time comparison, at least 15 min stress |

For each row record **PASS / FAIL / NOT RUN**. Record the exact Iris, Sodium,
Fabric API versions and shader pack if used; if unavailable for this Minecraft
release, mark the relevant row NOT RUN with a reason. No blanket support claim
for arbitrary modpacks. If the HP cannot meet the base Minecraft 26.1.2
requirements, record that limitation rather than claiming the mod is compatible.

**Общий smoke test / Common smoke test**

1. Load a copied fixed-seed Creative world. Verify menu J, search, Studio
   Drift/Aurora/Nova previews, palette choice, undo, settings persistence.
2. Select Effects → Aura → Shape: Wings → Aura Finish: Silk; switch first and
   third person, walk, turn, jump, compare Particles and Jewels; switch to
   several other existing effects and toggle them. Inspect for missing geometry,
   stale buffer errors, shader failures or black frames.
3. Spawn fireworks in single-player Creative, including repeated bursts and
   simultaneous effects. Continue flight/walking, exit/re-enter the world and
   change dimension, then switch effects again. Stress test for 15 min on F;
   verify no crash, runaway particles or persistent GL errors.
4. Change a HUD position, keybind, theme, and one effect. Restart and confirm
   settings. In B/E toggle Optimization on and off and confirm that the
   pre-Optimization vanilla/Sodium settings return. In E verify copies of the
   old beta.12 choices and HUD are not silently reset before/after restart.

RU: в A–F проверяйте поиск и отмену в Studio, выбор Wings/Silk, отрисовку
при смене перспективы, фейерверки и смену мира, восстановление настроек;
в E сравните прежний HUD/конфиги, в D исключите конфликт постобработки Iris.

**Протокол FPS / FPS protocol**

- For the HP, record model, CPU/GPU, actual RAM, OS, driver, resolution and
  JVM max heap; use 1280×720 or the native lower resolution, no shader pack
  in the low-end baseline. Do not assign all 4 GB physical RAM to Java;
  if the game cannot start without starving the OS, record it as unsupported
  on that configuration. Keep the device plugged in and background load fixed.
- Use one saved copy of a Creative flat world (fixed seed such as 413,
  same time, weather, FOV, render/simulation distances, camera, and frame cap).
  Run a fixed 20-second route from the same marker: for 10 seconds walk
  straight with the same view direction, then turn and return for 10 seconds.
  Avoid new chunk loads by pre-warming: repeat the route twice before measuring.
- First hold Optimization and the effective vanilla/Sodium options fixed
  at the chosen profile. Benchmark visual FX OFF vs Drift with minimal
  details. Keep the same HUD and other options. Open **J → Studio → Chroma Engine → Benchmark FPS and P99 (20 s)**. Close the menu, keep Minecraft in the foreground in the same world, wait through 2 seconds of warmup, then follow the route for the measured 20 seconds. Opening a screen, losing focus or changing world during sampling invalidates the run. Reopen Studio after completion and choose **Copy result and settings**; use the measured result, not the live FPS. The local report includes duration, frame count, average FPS, P95/P99, frames ≥50 ms and settings at both ends. Record shader pack and hardware separately. Repeat each mode 3 times, alternating OFF/on, and report median
  average FPS and median P99 frame time (ms, lower is better). If optimization
  itself changes settings, measure its ON/OFF effect in a **separate** series
  and document the changed settings; do not attribute that improvement to FX.
- New release target for the light scene: median P99 no worse than OFF by
  more than 10% with the same actual options; no crashes in the smoke test.
  This target is not a measurement or an absolute FPS promise. Do not claim
  superiority over another mod without controlled, comparable measurements.

RU: кнопка замера находится в **J → Studio → Chroma Engine → Замер FPS и P99**, а не в модуле Optimization. Закройте меню и дождитесь 2 секунд прогрева. Затем держите окно игры активным 20 секунд в том же мире; не открывайте экран. Вернитесь в Studio и нажмите «Скопировать результат и настройки». Для сравнения используйте последний замер, а не текущий FPS. На HP отдельно замерьте одинаковый прогретый маршрут, по 3×20 сек на
каждый режим, с одинаковыми эффективными настройками и разрешением.
Сначала сравнивайте только OFF/Drift FX; включение самого Optimization
измеряйте отдельно. Для лёгкого пресета цель — P99 не выше OFF на 10%.
Это критерий приёмки, не обещание FPS.

### Run record / Протокол (copy once per row)

    Candidate commit / SHA:
    Workflow run:
    Runtime JAR SHA-256:
    Matrix ID:
    Hardware, OS, GPU driver, Java heap, resolution:
    Fabric Loader / API / optional mods / shader:
    Game options / profile / test world seed:
    Smoke / stress / config migration: PASS / FAIL / NOT RUN
    OFF FPS, P99 (3 runs):
    Drift FPS, P99 (3 runs):
    Medians and P99 delta:
    Reproduction notes / log excerpt (redacted):

## 4. Distribution gate / Выпуск и распространение

RU: мод бесплатный. Для локальных визуалов и HUD не нужны подписка, ключ
или регистрация в ChromaVisuals. Обычная лицензия Minecraft остаётся отдельной.
Для переписки откройте **J → Друзья**. Если Chroma Social выключен, открытие меню
не подключает к сервису. При первом явном подключении создаётся профиль
с игровым ником, указанным клиентом; сервис не
подтверждает владение этим ником. Переписка не имеет сквозного шифрования,
поэтому оператор сервиса может её читать. Доступ бесплатный, но это не открытая лицензия на
код или ресурсы. Условия проекта — [LICENSE](../LICENSE): авторы сохраняют
права; получать мод и ссылаться на официальный файл можно, перепубликовывать
без разрешения нельзя. Сохраняйте лицензии сторонних компонентов.

EN: the mod is free. Local visuals and HUD features need no subscription, key
or ChromaVisuals registration. Minecraft's own license is separate. For chat,
open **J → Friends**. If the optional Chroma Social service is off, opening the menu
does not connect it. Your first explicit connection creates a service profile
for the Minecraft nickname supplied by the client; the service
does not verify ownership of that nickname. Chats are not end-to-end encrypted
and can be read by the service operator. Free access is not
an open-source license. Follow [LICENSE](../LICENSE), including the restrictions
on redistribution; retain all bundled third-party licensing obligations.

Before any public candidate distribution:

- [ ] Build the exact intended commit and pass the build gate.
- [ ] Verify the runtime JAR and source archive and record both SHA-256 values. Do not ship a sources JAR
      as an installer or ZIP containing both files.
- [ ] Complete the manual matrix and document known limitations. Do not call
      a preview stable or claim hardware/loader/mod combinations not tested.
- [ ] Check the third-party notices and attribution (including Roboto and
      the embedded JLayer decoder; package presence alone is not license review). RC.5 includes the Roboto OFL text and a [JLayer notice](../src/main/resources/META-INF/licenses/jlayer-1.0.1/NOTICE.txt) with the license text and the original published source archive. The RC.4 package did not include the standalone JLayer text; do not substitute its artifact for RC.5. Inspect the files in the actual release JAR.
- [ ] Ensure download link, metadata version and actual filename match, and
      describe dependencies plus the changelog. The Modrinth slug was not publicly
      available at preparation; do not link to a nonexistent listing.
- [ ] When maintainers authorize publication, use an official public channel
      (e.g. GitHub Releases with a pre-release marker for test builds, later a
      verified Modrinth listing). Download anonymously from the actual public
      page and verify the runtime JAR hash before calling it accessible to everyone.
      An Actions artifact is a useful CI handoff, not the public distribution hub.
- [ ] Keep the last tested artifact and a rollback route. Provide issue reporting
      and installation instructions in RU/EN.

RU: после разрешения авторов публикуйте проверенный runtime-JAR с SHA-256,
версиями зависимостей и известными ограничениями через официальный канал.
Проверьте анонимное скачивание. До публикации используйте этот список и
тестовый артефакт, не называйте его общедоступным стабильным релизом.

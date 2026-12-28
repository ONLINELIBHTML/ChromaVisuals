# Журнал изменений / Release notes

Изменения доступны без интернета: слева вверху главного меню или прямо из игры: **J → Изменения**. Стрелки перелистывают страницы, «Архив» показывает предыдущие версии, «Назад» и Esc возвращают на прежний экран. На узком экране нажмите верхнюю плашку, чтобы прочитать журнал полностью.

Both entry points read the same bundled [catalog](../src/main/resources/assets/chromavisuals/releases.json). Edit it once: prepend a release with its exact Gradle version, a concise unique label and ordered, player-facing RU/EN notes. Retain older releases for the archive. Do not copy cumulative README bullets into a new release: only describe changes that actually shipped in that version. No runtime GitHub or remote lookup is made.

The title card groups up to three recent small releases (no more than seven items each and fifteen combined). A large newest release is shown on its own. Lines wrap by actual font width; page count depends on usable size, not a fixed number of bullet points. The narrow title screen uses a compact, focusable summary above the vanilla logo. The reader and expanded title card use at most 70% of screen height.

Run `python3 scripts/verify_changelog.py` before pushing. CI also verifies that the same catalog is inside the runtime JAR, that the first entry matches the build version and that RU/EN, newest-first series and uniqueness constraints hold. `./gradlew check` runs the layout fixture for short and long histories in both languages. The ordinary build produces a tester bundle, not a public GitHub Release.

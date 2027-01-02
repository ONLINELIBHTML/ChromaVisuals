# ChromaVisuals

Авторы: **STRAXVDUSHE**, **x3demco** · Версия этой ветки: **1.0.0-beta.18** · Лицензия: **Все права защищены** (см. LICENSE)

Клиентский мод для Minecraft **26.1.2** (Fabric): своё меню, информационные панели HUD, визуальные эффекты,
текст песен в мире и оптимизация для слабых ПК.

Неофициальный мод, не связан с Mojang или Microsoft. / Unofficial mod, not associated with Mojang or Microsoft.

Сообщить об ошибке: https://github.com/ONLINELIBHTML/ChromaVisuals/issues

**Beta.18 · Сбои подключения Chroma Social / Social connection diagnostics.** Страница входа или промежуточный ответ HTTP 401 больше не считается отказом в доступе к аккаунту. Меню различает проблемы DNS, соединения, ожидания и TLS, сохраняя локальный профиль. Это не новый адрес: в этой сборке активен только прежний официальный сервис. / A gateway or captive portal response no longer offers destructive profile recovery. DNS, connection, timeout and TLS failures have distinct messages. The existing official service is still the only production route; regional connectivity has not been established. [Local gateway prototype](social-service/gateway-stage/README.md) and [route policy lab](social-service/route-lab/README.md) are source-only and not active in this build.

**Friends.26 · Бинд друзей и мягкие тени HUD / Friends shortcut and soft HUD shadows.** G открывает общий экран Друзей из игры; в настройках управления Minecraft клавишу можно переназначить или отключить. Стеклянные панели HUD используют мягкую закруглённую тень с плавным затуханием, без полноэкранного размытия. / G opens the shared Friends window directly from gameplay; rebind or disable the key in Minecraft Controls. Glass HUD panels use rounded soft falloff shadows without full-screen blur. This is a tester candidate, not a public stable release.

**Friends.25 · Два режима друзей / Two friends modes.** J → Друзья: локальный список игровых ников проверяет только TAB текущего сервера без регистрации; Chroma Social остаётся добровольным подключением с взаимными заявками и межсерверными сообщениями. Локальный список и облачные друзья не смешиваются, источник HUD выбирается отдельно. / J → Friends: local nicknames check only the current server’s TAB roster without registration; Chroma Social remains opt-in with mutual invitations and cross-server messages. The local and cloud address books stay separate; the HUD source can be selected independently. This is a tester candidate, not a public stable release.

**Friends.24 · Восстановление Sodium / Sodium restoration.** Проверено после настоящего сохранения в меню Sodium 0.9.2, выключения интеграции, повторного включения и двух процессов, включая Iris 1.11.4 без шейдерпака. Пять исходных параметров восстанавливаются; посторонние настройки и изменения при успешно выключенной интеграции остаются. / Verified with actual Sodium 0.9.2 Apply, integration off/on, and cold restart, including Iris 1.11.4 with shaders off. Only owned preferences are repaired. No hardware FPS claim.

**Friends.23 · Восстановление графики / Graphics restoration.** Отключение Optimization и обычный выход сохраняют исходные ванильные параметры графики в следующем запуске, не записывая посторонние временные настройки. Если сохранение невозможно, резервная копия остаётся. / Disabling Optimization and quitting normally preserve the original vanilla graphics settings for the next launch without persisting unrelated transient settings. Failed safe restoration retains the backup. Настройки, потерянные ранее после очистки резервной копии, автоматически не восстанавливаются. / Previously lost preferences cannot be reconstructed from an already cleared backup.

**Friends.22 · Атмосферные частицы / Ambient particle searches.** Круги дождя, пыльца и искры лавы прекращают поиск после исчерпания общего лимита частиц; обычные условия появления сохранены. / Rain ripples, pollen and lava embers stop searching once the shared particle budget is exhausted; ordinary spawn eligibility remains unchanged.

**Friends.21 · Лимит атмосферных частиц / Ambient particle budget.** Если общий лимит эффектов на тик исчерпан, светлячки и падающие листья перестают искать новые места; существующее свечение продолжает естественное старение. / Ambient fireflies and falling leaves skip futile habitat searches once the shared per-tick particle budget is exhausted; existing lights still age normally.

**Friends.20 · Свои названия и заметки / Literal saved text.** Названия профилей и меток, заметки, задачи и места больше не подменяются переводом; переносы и обрезка используют фактические символы. / Saved profile and waypoint names, notes, tasks and places retain their literal text; wrapping and clipping use the displayed glyphs.

**Friends.19 · Плавный неон, ввод и плащ / Smooth neon, input and cape.** Color Flow теперь меняет акцент плавно; введённый текст отображается без перевода, а левая кромка плаща имеет правильный порядок вершин. / Color Flow moves smoothly, typed text stays literal, and the left cape edge uses the corrected vertex winding.

**Friends.18 · Обновление текста / Text refresh.** После смены ресурс-пака или языка ширина и порядок текста в меню и HUD пересчитываются без перезапуска игры. / Menu and HUD text widths and visual order now refresh when resource packs or the game language change, without restarting the game.

**Friends.17 · Названия биомов / Biome titles.** При переходе в биом HUD показывает название из текущего языка Minecraft, включая переводы ресурс-паков; если перевода нет, отображается читаемое имя. / When you enter a biome, its title uses Minecraft’s active language and resource-pack translations, with a readable fallback for untranslated biomes.

**Friends.16 · Скрытый HUD / Hidden HUD.** Миникарта приостанавливает сканирование, пока HUD скрыт через F1 или выключен в Chroma. При возвращении HUD карта обновляется в текущем месте на первом игровом тике. / The minimap pauses terrain scans while F1 hides the HUD or Chroma’s HUD is off, then refreshes around your position on the first visible game tick.

**Friends.15 · Миникарта / Minimap.** При движении миникарта заполняет всё своё окно: по краям больше не образуются пустые полосы, когда игрок смещается внутри ранее просканированной области. / While moving within the scanned terrain, the minimap fills its entire viewport without empty strips at the edges.

**Friends.14 · Подключение и сообщения / Connection and messages.** Тестовая сборка. При первом подключении Chroma Social теперь выдерживает паузу, если сервер перегружен или не отвечает. Если при отправке сообщения пропало соединение, сначала проверьте историю: сервер мог успеть принять его. Клиент сам сообщение не повторит. / Tester build. First-time connections now honor the relay’s retry window. If the connection drops while sending a message, check the chat history before retrying: the relay may have received it. The client won’t resend it automatically.

**Friends.13 · Друзья / Friends.** Нажмите **J → Друзья** внизу справа, слева от «Изменения». При первом входе нажмите «Подключиться к Chroma Social», только если хотите пользоваться сетью. Добавляйте по игровому нику во вкладке **Заявки**; после принятия откройте чат во вкладке **Друзья**. Локальный список без подключения остался в настройках HUD → Friends → Manage friends. / Press **J → Friends**, just left of Changelog. The first visit opens the opt-in screen. Send a Minecraft nickname under **Requests**; once accepted, open the chat under **Friends**. The offline local list remains under HUD → Friends settings → Manage friends.

**Friends.12 · Журнал изменений / Changelog.** На главном экране Minecraft журнал находится слева вверху. Откройте «Читать» (на маленьком экране нажмите плашку) или кнопку **J → Изменения** прямо в мире. Стрелки листают страницы; «Архив» открывает прошлые версии. Данные встроены в JAR, интернет не нужен. / Open the upper-left release notes on the title screen or choose **J → Changelog** in-world. Use the arrows to page through notes and Archive for older versions. No network required. [Как обновить журнал / Authoring & checks](docs/CHANGELOG.md).

**Friends.11** — тестовая сборка для Minecraft 26.1.2. В `J → Friends` перетаскивай окна списка друзей и Chroma Social за заголовок; ПКМ возвращает их в центр. Крылья Jewels закреплены на корпусе, а не на направлении взгляда. У China Hat корпус в стилях Color, Gradient, Neon и Glass рисуется из 32 четырёхугольников вместо 192; у Hacker и Galaxy исправлен стык, а звёзды Galaxy мерцают в фиксированных точках. Ползунок прозрачности цветов неба и тумана теперь смешивает оттенок с исходным цветом; прозрачность сияния и ночного горизонта учитывается при отрисовке. Сеть, аккаунты и сервер друзей эта версия не меняет. Нижний край свечения горизонта плавно затухает вместо резкой полосы.

**Friends.11 is a test build for Minecraft 26.1.2.** Under `J → Friends`, drag either Friends window by its title; right-click the title to center it. Jewel wings follow torso rotation instead of the camera. The Color, Gradient, Neon and Glass hat bodies use 32 quads instead of 192; Hacker/Galaxy patterns meet at the seam and Galaxy stars twinkle at fixed points. Sky and fog tint opacity blends with the original color; aurora and night horizon honor the selected alpha. Friend accounts, networking and the backend are unchanged. The lower edge of the horizon glow now fades out rather than ending at a hard line.

<details><summary>Предыдущая сборка / Previous build (Friends.10)</summary>

**Friends.10** — тестовая сборка, не публичный стабильный релиз. После успешной синхронизации Chroma Social убирает устаревшее сообщение о временной недоступности сервиса. При ошибке сохранения отключения мод прекращает новые опросы на текущий запуск и сохраняет явное предупреждение: старый файл может вновь подключить профиль или показ сервера после перезапуска. Можно отдельно повторить локальное сохранение отключения без переподключения. Исправления Friends.9 сохранены. Motion Art, Winter и Particle Theme освобождают историю и ссылки на покинутый мир/игрока при выходе в главное меню, не выключая эффекты и не сбрасывая настройки. Исправления Friends.8 сохранены. Discord RPC по умолчанию выключен; разрешение и раскрытие отдельных полей хранятся только на устройстве и не переносятся через профили. Если запись настроек после применения профиля не удалась, интерфейс откатывает изменения и предупреждает о непроверенном состоянии диска. После выхода из мира миникарта освобождает устаревшую текстуру и ссылку на завершённый мир; при возвращении обновляется заново. Исправления Friends.7 сохранены. Обрезанные подписи элементов и длинные статусы Chroma Social доступны полностью при наведении. Буфер геометрии мира выделяется только по запросу слоя и освобождается после двух секунд без запросов. При повреждении основного файла локального профиля можно явно применить проверенную резервную копию после предпросмотра; настройки до подтверждения не меняются. Сохранение исправного профиля не затирает валидную резервную копию повреждённым основным файлом. Исправления Friends.6 сохранены. В выпадающих списках неподвижная мышь больше не мешает управлению клавишами; работают Home/End и Page Up/Down. Миникарта пропускает обновление текстуры, когда сканирование не обнаружило изменений. После явного отказа сервиса (401) можно по подтверждению забыть только недействительный локальный профиль; повторное подключение остаётся добровольным. Исправления Friends.5 сохранены. В поиске настроек есть страницы, а выход из настройки возвращает к месту в списке. Motion Blur пропускает ненужный проход при строго неподвижной камере и неизменной проекции. После подтверждённого удаления или блокировки друга его статус и открытая переписка исчезают даже при сбое обновления списка. Для обычных визуальных эффектов не нужны подписка, ключ или отдельный аккаунт. [Chroma Social](docs/FRIENDS.md) включается отдельно по желанию.

**Friends.10 is a test build, not a stable release.** Chroma Social clears stale temporary-unavailable feedback after a successful sync. If saving a disconnect fails, polling stops for the current game session, with a persistent warning that the saved connection or server-sharing preference may return on restart. Retry the local save without reconnecting. Friends.9 fixes remain. Motion Art, Winter and Particle Theme retire histories and old world/player references at the title screen without disabling the effects or resetting settings. Friends.8 fixes remain. Discord activity is off by default and device-local disclosure permissions cannot be imported. Failed settings persistence rolls back the applied profile and explicitly reports unverified disk state. The minimap releases the old world reference and texture at the title screen and recreates them on reconnect. Friends.7 fixes remain. Clipped controls and long Chroma Social statuses have full-text hover help. World geometry allocation is lazy and idle storage is retired after two seconds without geometry requests. A usable backup of a damaged local settings profile can be previewed and explicitly applied; saving a valid profile no longer rotates invalid profile data into the backup. Friends.6 fixes remain. Dropdown keyboard navigation no longer loses selection to a stationary pointer. The minimap skips a texture upload when scanned terrain pixels are unchanged. After an authenticated 401 rejection you may explicitly forget that relay’s local profile; reconnect separately to create a new profile. Settings search is paged and remembers your position when you return. Motion Blur skips its pass for an unchanged camera and projection. Once removal or blocking is confirmed, a failed list refresh no longer keeps the former friend or open conversation visible. [Global friends](docs/FRIENDS.md) are opt-in.

</details>

## Быстрый старт / Quick start

**Какой файл брать? / Which file?** Для игры нужен только обычный JAR. Архив `-sources.jar` нужен для просмотра кода, а не для запуска. / Install the runtime JAR only; keep `-sources.jar` outside `mods`. [Предыдущая проверенная сборка / Previous verified tester](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53163190472) · [Её исходники / Exact previous source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/8dd4a92dc67aaa1f0f44e27718accaa91a512a3a) · [Сборка Friends.25 / Older verified tester](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53161784491) · [Исходники Friends.25 / Exact Friends.25 source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/52d5fa71fbeb9940da4900a4feb5ed7bef00b19b) · [Нативная проверка меню Friends.25 / Native Friends.25 test](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53161832954). [Friends.24: сборка / previous build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53109638983) · [Friends.24: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/109b1e08a3325bc9724687969752ffb08091b258). В Artifacts есть обычный JAR, полный ZIP исходников и SHA256SUMS. / Artifacts include the runtime JAR, full source ZIP and SHA256SUMS. Это временный артефакт CI для тестеров, не общедоступный релиз. / This is a temporary CI artifact for testers, not a public release. [Откат на Friends.23 / Friends.23 rollback (known Sodium-restoration issue)](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53096892841) · [Friends.23: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/a8e3ea4c40f493fab7512d519dba8163088597c6). При откате восстановите сохранённую до обновления копию настроек. / If rolling back, restore your pre-upgrade config backup. [Friends.21: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53070544645) · [Friends.21: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/3581f3f2c81857fc5d28a9c18a8c87971e4ce127). [Friends.20: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53056771301) · [Friends.20: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/d064695b34a80e3f2dd87d7402e697d3e1e33c2b). [Friends.19: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/53042649238) · [Friends.19: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/72770e0312912a1ee9d130504f08a14162791981). [Friends.18: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52532768880) · [Friends.18: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/b5e7c31cea92dce65e13c9d68f80dc96c8649368). [Friends.17: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52512513936) · [Friends.17: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/582ccd0a2bc842b7c909e0a9f444541d303b9c0b). [Friends.16: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52492771506) · [Friends.16: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/9e9e03d80b328ed4c089fc4d2ec1642367287e10). [Friends.15: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52474365579) · [Friends.15: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/66904144e64deb60c404ecfd2fbd3c8c7d36756f). [Friends.14: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52455417317) · [Friends.14: исходники / source](https://github.com/ONLINELIBHTML/ChromaVisuals/tree/541a4360cb4b3f9c35cc8c4c3c787a85ffa651cb). [Friends.13: сборка / older build](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52327785065). [Откат на Friends.11 / Optional Friends.11 rollback](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52062437983).

**RU**
1. Создайте отдельный экземпляр **Minecraft Java Edition 26.1.2** с Java 25 и Fabric Loader 0.19.5+. Рекомендуемая проверенная сборка: Loader **0.20.1**, Fabric API **0.155.5+26.1.2**. На Friends.13 минимальный Loader 0.19.5 прошёл [отдельный smoke-тест меню и одиночного мира](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52329156618); не гарантирует совместимость любых модпаков. На сервер мод ставить не нужно.
2. Поместите совместимый Fabric API и `ChromaVisuals-1.0.0-beta.18.jar` (не `-sources.jar`) в папку `mods`
   вашего экземпляра игры. Не оставляйте две версии ChromaVisuals; перед тестом сохраните копию конфигов.
3. Войдите в одиночный мир и нажмите **J**. Для слабого ПК включите Performance → Optimization и выберите **Laptop 4 GB**. Начните без шейдерпака со сценой **Drift** (Studio → Drift → Применить B); если всё ещё тормозит, попробуйте **Potato**. «4 GB» в названии не означает, что Java нужно отдать всю память компьютера.

**EN**
This free test build requires no subscription or license key. Visuals work without registering for the optional social feature.
1. Create a separate **Minecraft Java Edition 26.1.2** instance using Java 25 and Fabric Loader 0.19.5+. Recommended tested build: Loader **0.20.1**, Fabric API **0.155.5+26.1.2**. Minimum Loader 0.19.5 passed on Friends.13 a [separate menu and single-player smoke test](https://github.com/ONLINELIBHTML/ChromaVisuals/actions/runs/52329156618); arbitrary modpacks are not guaranteed. No server installation is needed.
2. Add a compatible Fabric API and `ChromaVisuals-1.0.0-beta.18.jar` (not the sources JAR) to your instance's
   `mods` folder. Keep just one ChromaVisuals version and back up your configs before testing.
3. Enter a single-player world and press **J**. On a low-end PC, enable Performance → Optimization and select **Laptop 4 GB**. Start without a shader pack and try **Studio → Drift → Apply B**; if it still stutters, try **Potato**. The profile name is not a recommendation to allocate all 4 GB of system RAM to Java.

[Сбои, удаление и откат / Troubleshooting, uninstall and rollback](docs/RELEASE-CHECKLIST.md#player-help).

## Discord Rich Presence / Приватность Discord

Discord RPC требует отдельного локального согласия в настройках модуля; старое состояние «включено» и импортированные профили не разрешают отправку. По умолчанию дополнительные сведения выключены. По желанию можно явно разрешить адрес сервера, имя мира, ник и UUID-URL аватара, число игроков, прошедшее время, статус записи, вторую строку (измерение/здоровье/текущий трек) и внешнюю HTTPS-картинку. Discord получает активность через свой локальный IPC и может показывать её другим или загрузить внешнее изображение с указанного хоста, включая mc-heads.net для аватара. Число игроков передаётся только текстом, без идентификатора/хэша адреса. Разрешения хранятся отдельно на устройстве, без ников или серверных адресов. После выхода из мира прежний статус очищается; общий статус меню остаётся только при разрешённой передаче. Отключение разрешения останавливает новые отправки и по возможности очищает активность, но не отзывает ранее переданные данные. Настройки оформления (например, язык и ключ картинки) сохраняются отдельно.

Discord RPC is optional. Enable the module and explicitly allow sharing in its settings; legacy saved module state and portable profiles cannot grant device-local consent or private data scopes. Optional fields can disclose server address, world name, Minecraft nickname and UUID-based avatar URL, player count, elapsed time, recording, dimension/health/music metadata, and configured HTTPS image URL. Discord receives activity through local IPC and may display it to others or fetch external images (including mc-heads.net for avatars). Counts are text only; no address-derived party ID. Permission is stored separately on this device without nicknames or server addresses. Leaving a world retires the previous activity; generic menu presence is only used while sharing remains allowed. Revocation stops new sends and attempts to clear activity; it cannot undo previously received data.

## Требования
- Fabric Loader 0.19.5+, Fabric API
- Java 25
- Необязательно: Sodium (Optimization временно управляет пятью проверенными параметрами Sodium 0.9.2/0.9.4; Sodium Extra и другие версии остаются без автоматического изменения). / Optional Sodium: only the five reviewed 0.9.2/0.9.4 settings are temporarily managed; Sodium Extra and other versions remain untouched.
- Пока временная интеграция включена, выбранное вручную значение, совпадающее с ограничением Optimization, невозможно отличить от самого ограничения. Для изменения этих настроек сначала выключите Sodium Integration и убедитесь, что исходные значения вернулись. При ошибке сохранения резервной копии не изменяйте защищённые параметры до успешного восстановления. / Turn off Sodium Integration and verify the original values return before changing managed settings. If journal persistence failed, wait for a successful restoration before editing those preferences.
- Незавершённые старые резервные копии не удаляются автоматически, если принадлежность изменения неизвестна. / Unresolved legacy backups are kept rather than guessed.

## Сборка
```
./gradlew build
python3 -B scripts/qa/assist_fixture.py
python3 -B -m unittest discover -s scripts -p 'test_verify_*_jar.py'
python3 -B scripts/verify_release_jar.py
python3 -B scripts/verify_source_jar.py
```
Требуется JDK 25 и Python 3.11+. CI проверяет точное имя, метаданные, классы и целостность runtime JAR, а также содержимое sources JAR и SHA-256 обоих файлов перед выгрузкой.

## Управление
- **J** - меню мода (закрывается той же клавишей)

## Лицензия
© 2026 STRAXVDUSHE, x3demco. Все права защищены. Код открыт только для прозрачности и сообщений об ошибках:
перезаливать мод, изменять и использовать код или ресурсы без разрешения авторов нельзя.

JLayer 1.0.1, встроенный декодер MP3, сохраняет собственную лицензию. Заголовки исходных файлов указывают GNU Library General Public License версии 2 или более поздней. [Сведения о JLayer, полный текст и исходники / JLayer notices, license and source](src/main/resources/META-INF/licenses/jlayer-1.0.1/NOTICE.txt) включены в сборку; лицензия ChromaVisuals их не заменяет.


## Оформление и производительность

В меню J откройте Performance → Optimization. Включите модуль и выберите режим.
Для ноутбука с 4 ГБ оперативной памяти начните с Laptop 4 GB. При сильных просадках попробуйте Potato.

| Режим | Чанки | Симуляция | Частицы мода за тик | FPS в фоне |
|---|---:|---:|---:|---:|
| Balanced | 12 | 8 | 64 | 30 |
| Performance | 8 | 6 | 32 | 20 |
| Maximum FPS | 5 | 5 | 12 | 10 |
| Adaptive | до 12 | 6 | 12–48 | 20 |
| Potato | 3 | 5 | 4 | 5 |
| Laptop 4 GB | 4 | 5 | 16 | 10 |

В таблице указаны верхние границы. Adaptive меняет детализацию до изменения дальности.
Profile Limits ограничивает ручные настройки сущностей, частиц игры и фоновых FPS.
Limit Visual FX управляет лимитом частиц мода и детализацией неона.
На трёх самых лёгких профилях Skip Heavy Passes пропускает постобработку WorldFx, сохраняя настройки модулей.

В Visuals → Neon Studio выберите Aurora для фиолетово-бирюзовых переливов или By Server для смены
цветов на FunTime, HolyWorld и ReallyWorld. Определение по домену локальное. Проверьте версию игры
и правила конкретного сервера. Для переливов меню выберите стандартную тему и исходный акцент
RGB 119, 0, 238. Для HUD включите Glass, синхронизацию акцента и блик, выключите Rainbow.

## Studio

Нажмите J и выберите первую вкладку Studio. Drift оставляет лёгкую ленту и волну при прыжке.
Aurora добавляет переливы вокруг персонажа и двойные дуги. Nova включает кристаллы и звёздную пыль.
Выбор одного из трёх пресетов создаёт эскиз B, не меняя активные настройки. Сравните **A: сейчас** и **B: пресет**;
**Применить B** записывает выбранную сцену, **Сбросить B** оставляет активную без изменений.
Пять палитр и шесть переключателей работают сразу вне режима сравнения. Auto выбирает цвет по домену сервера.
Кнопка «Эскизы: без движения» делает предпросмотр статичным. Это схематичный предпросмотр, а не отрисовка мира.
Кнопка «Включить 4 ГБ» включает профиль Laptop отдельно от пресета. «Отменить» возвращает
предыдущую правку Studio, доступно до 12 шагов в текущем запуске игры.

В карточках модулей показываются три основные настройки. Нажмите «Все настройки» для полного списка.
Поиск всегда открывает подробный вид. Для обычных частиц отключите Glow Effects.

## Beta.16 RC.5: что изменилось / What changed

- **Замер:** J → Studio → Chroma Engine → «Замер FPS и P99». Закройте меню: после 2 секунд прогрева идёт 20-секундная выборка. Не переключайте окна или мир во время замера. В Studio текущий FPS отделён от последнего результата; «Скопировать результат и настройки» сохраняет отчёт в ваш буфер обмена, не отправляя его в сеть.
- **Adaptive:** профиль не пытается достигнуть цели выше заданного лимита FPS или лимита режима батареи.
- **Ввод текста:** курсор и клик совпадают в длинных полях поиска и профилей. Удаление символов за пределами BMP не разрывает суррогатную пару; недопустимый ввод не стирает выделенное число.
- **Установка:** уточнены инструкции по настройке, удалению и откату. Лицензия и исходники JLayer доступны внутри JAR.

**EN.** In J → Studio → Chroma Engine, start the benchmark and close the menu. A 2-second foreground warmup precedes 20 seconds of measured frames. Stay in one world without opening a screen or switching windows. Return to Studio for **Last run**, distinct from **Live**, and choose **Copy result and settings** to copy a local report. Adaptive now respects the FPS and battery caps. Long text-field clicks/edits, non-BMP character handling and rejected numeric input are corrected. Installation/rollback information and JLayer notices and sources are included. [Repeatable test procedure / Протокол сравнения](docs/RELEASE-CHECKLIST.md).

## Beta.16 RC.4: дополнения QA / QA refinements

- **Ender Chest Contents:** история одиночного мира привязана к самому сохранению и игроку, а не к отображаемому имени. Два одноимённых мира больше не смешивают содержимое. После обновления **откройте эндер-сундук один раз в каждом локальном мире**. Старый общий `config/chromavisuals/enderchest.json` не импортируется и не удаляется локальной функцией; серверный формат сохранён.
- **HUD:** Dynamic Island и Notifications не повторяют одну карточку, стандартные уведомления и Watermark учитываются при размещении. Сохранённые позиции пользователя не изменяются. При намеренном плотном ручном размещении виджетов возможны пересечения.
- **Custom Sky + Iris:** отдельный sky pipeline восстанавливает видимость Horizon Glow и Aurora при активном shader pack в проверенной конфигурации Iris, не затрагивая обычное свечение в мире и перекрытие снегопада блоками.
- CI проверяет соответствие всех упакованных исходников и ресурсов файлам точного коммита. Пара runtime JAR и sources JAR получает отдельные SHA-256.

RC.4 additionally isolates local ender-chest memory per save and player fixes notice placement and duplicate cards, and restores Horizon Glow/Aurora under the tested active Iris shader pack. Open an ender chest once in each local world after upgrading; ambiguous old records remain in the shared file and are never silently migrated. Saved HUD positions and multiplayer behavior are preserved. Exact component tests and limitations are listed in [the QA report](docs/qa/beta16-rc.md). This is a free candidate, not a stable release.

## Beta.16 RC.3: проверка работоспособности / QA

Дополнительные функциональные запуски после RC.2 выявили ещё шесть узких проблем.
В RC.3 исправлены хранение состояния информационных панелей после отключения,
приоритет математических операций калькулятора, положение HUD-полос на краях экрана,
очистка рендера при позднем вызове Sodium, освобождение ресурса подсветки руки при активном Iris,
а также вмещение локализованных подписей 
в Studio на узком экране. Настройки игрока, оформление и доступность мода бесплатно сохранены.

Further functional testing after RC.2 found six focused issues. RC.3 fixes
Assist HUD session retirement, calculator power precedence, viewport bounds for
status bars, late Sodium world-render callbacks, active-Iris hand-glint teardown, and compact localized Studio labels.
It remains a free release candidate; the exact build and live validation evidence
is recorded separately.

В первом запуске настоящего клиента RC.1 обнаружился сбой при выходе из мира:
ресурсы WorldFx освобождались вне потока отрисовки. RC.2 исправляет этот жизненный
цикл, включая освобождение текстуры рук и буфера рендера мира. Сохраняется
статус тестового кандидата, а не стабильного релиза.

RC.1's actual-client smoke exposed an unload crash: WorldFx resources were released
off the render thread. RC.2 fixes this disconnect lifecycle, including the hand
texture and world-render buffer cleanup. This remains a test
candidate rather than a stable release.

- Исправления затрагивают визуальные эффекты, контекст рендера, конфиги, ввод, HUD, плеер, игровые информационные панели и вспомогательные модули.
- Сборка под Fabric 26.1.2 проверяет Java-код и ресурсы; отдельные регрессии проверяют вычисления и переходы состояния. Тестовый стенд Info вызывает код всех 74 зарегистрированных модулей на контролируемых данных.
- [Объединённый отчёт QA](docs/qa/beta16-rc.md) и [матрица Info](docs/qa/assist-beta16.md).
- Запуск Minecraft на реальном GPU, серверные правила, совместимость с произвольным набором модов и производительность ноутбуков проверяются отдельно. RC не означает гарантированное отсутствие ошибок.

The RC integrates QA fixes across the renderer, visuals, configuration, input,
HUD, media and informational/utility modules. The regression suites and
artifact inspection do not replace a real Minecraft launch or GPU testing.
Use the [QA report](docs/qa/beta16-rc.md) and the [release checklist](docs/RELEASE-CHECKLIST.md).
The mod remains free.

## Изменения beta.16 Preview.1 / Previous beta.16 changes

| Функция / Feature | Путь в меню / Menu path |
|---|---|
| Точные контуры и заполнение сложных блоков / Exterior block-shape contours | Visuals → Block Outline → Fill, Smooth Move, Contrast Outline |
| Визуализация действительного звукового сигнала / Actual audio-spectrum visualization | Media → Music Visualizer → Audio Source: Auto / Local Chroma / System Output (Windows) |
| Асинхронная загрузка локальных фонов инвентаря и узнаваемые знаки редкости / Safe local inventory backgrounds and rarity markers | Visuals → Inventory Theme; Utility → Rarity Slots → Rarity Marker |
| Более мягкие экранные эффекты и режимы снижения движения / Smoother screen cosmetics and motion options | Visuals → Hurt Flash / Lightning Flash / Film Grain / Scanlines / Speed Lines / Rain on Screen / Lens Flare / Cinematic Bars / Vignette |
| Плавные анимации рук, мягкое свечение и корректная сила шейдера / Refined hand animations and glow | Visuals → Custom Hand (Apply To Offhand, No Cooldown Dip, Block Hit); Hand Shader |
| Единая геометрия и живой предпросмотр прицела / Shared crosshair geometry and live preview | Visuals → Custom Crosshair → Size, Offset X/Y, Outline |

Для рук соблюдается настройка второй руки, плавность смены предмета и возврат после Block Hit. Hand Shader учитывает Strength; свечение имеет ограничения детализации и частоты обновления текстуры. F3+T перечитывает ресурс.

Для экранных эффектов обновлены затухание и бюджеты детализации; Calm Motion, Static Grain и Center Glow доступны как локальные опции. Новые полноэкранные проходы не добавлены.

Локальные изображения фона ограничены размером и разрешением, декодируются в рабочем потоке, а текстура загружается в потоке отрисовки. Rarity Marker отличает редкость формой и количеством черточек, не только цветом.

Music Visualizer использует доступный реальный сигнал выбранного источника, а не искусственное колебание. Системный источник доступен только при наличии поддерживаемого захвата в Windows. При исчезновении сигнала эффект плавно затихает; 12/24/48 полос в зависимости от детализации.

Block Outline заполняет внешние участки составной формы вместо общего ограничивающего куба;
геометрия кэшируется, переход ограничен по времени, особо сложные формы остаются ванильными.
Custom Crosshair масштабируется настройкой Size (6 = прежний размер) и отображает смещение
в игровом режиме и в предпросмотре; нулевые длины не оставляют ложных линий.

Block Outline uses cached outer geometry and falls back to vanilla drawing for exceptional shape
complexity. Crosshair and preview share size, offsets, active spread and contrast. All changes are cosmetic.

## Из ранее интегрированной beta.15 / Previous beta.15 changes

| Функция / Feature | Путь в меню / Menu path |
|---|---|
| Обновлённый замер FPS/P95/P99 и адаптация / Improved frame-time feedback and adaptive profile | Studio → Chroma Engine → Benchmark FPS and P99; Performance → Optimization |
| Мягкие градиентные ореолы, направленные кометы / Gradient glows and velocity-shaped comets | Effects → Glow Effects (прежние формы сохранены / prior shapes preserved) |
| Новые силуэты искр, разлёт и затухание / Procedural impact spark silhouettes | Visuals → Neon Studio → Impact Sparks, Spark Shape: Crystal / Star / Heart / Cross |
| Обновлённые стили вспышек / Refined kill-effect cosmetics | Visuals → Kill Effects → Supernova / Dissolve / Ascension |
| Компактная навигация и поиск функций/настроек по словам / Compact navigation and token search | J → поиск / Search (All / On / Pinned / Settings) |
| Vitals: читаемый Target HUD, анимация потери здоровья / Target card with damage echo | HUD → Target HUD → Style: Vitals («Smooth Health» включает плавность) |

Замер 20 секунд показывает время кадра P95/P99 и число кадров от 50 мс; при прерывании появится сообщение. Сначала пройдите маршрут для прогрева.
Адаптация учитывает паузы и неактивный экран, сохраняет старые профили и предлагает Laptop 4 GB/Potato для малой памяти.

Glow Effects использует мягкое затухание у камеры и на расстоянии, более плавное движение и ограничение числа частиц при отрисовке (192/640/1600 по детализации; максимум 640 при малой памяти). Это бюджет, не измеренный FPS.

Искры и вспышки имеют ограниченное количество фрагментов, адаптивную детализацию и плавное затухание. Это локальные косметические эффекты.

На узких экранах меню сворачивает категории; поиск понимает несколько слов, например Aura radius,
может фильтровать включённые/закреплённые функции и открывает найденную настройку. Back возвращает контекст поиска,
кнопки закрепления и настройки всегда видны на карточке.

Vitals показывает текущее здоровье числом и заполнением шкалы, эффект недавнего урона — штрихованным
эхом, состояние — подписью. Щит и броня вынесены отдельно; анимацию можно отключить.
Старые стили Classic / Spectrum / Segments сохранены. Информация основана на уже существующем выборе цели в игре.

The new Vitals card shows actual health, a fading hatched damage echo, absorption, armor and explicit
state labels. Disable Smooth Health for instant feedback. Previous styles remain available.

## Из ранее интегрированной beta.14 / Previous beta.14 changes

| Функция / Feature | Путь в меню / Menu path |
|---|---|
| Плавающий Koi и переработанные Butterfly/Wisp / Floating koi, layered butterfly wings and wisp ribbons | Effects → Motion Art → Companion: Koi / Butterfly / Wisp |
| Северное сияние с мягкими занавесами / Layered aurora curtains | Visuals → Custom Sky → Aurora |
| Галактическая полоса мягких звёзд / Galactic star belt | Visuals → Custom Sky → Extra Stars |
| Светящиеся вихри вокруг игрока / Luminous drifting wisps | Effects → Ambient Mist → Mist Type: Wisps |
| Сумеречные светлячки с ограниченной детализацией / Bounded twilight fireflies | Effects → Fireflies → Style: Luminous (или/or Vanilla) |
| Локальные профили: сравнение, применение и отмена / Safe local profile comparison and undo | Studio → Chroma Engine → Local Profiles (также/also Settings → Configs) |
| Кинематографическая реакция камеры на локальный трек / Gentle cinematic music dolly | Media → Chroma Director → Music Dolly (0–8%, по умолчанию выключено/off by default) |

Локальный профиль можно предварительно сравнить с текущим, не меняя активные настройки; Apply применяет
изменения, Undo возвращает предыдущее состояние. Клавиши сохраняются по умолчанию, при перезаписи
профиля Save просит повторное нажатие. Это локальные настройки без аккаунтов и сетевой синхронизации.

Новые косметические компаньоны используют процедурную геометрию с адаптивной детализацией. Они плавно следуют
за персонажем в третьем лице; это локальная косметика, не игровые сущности. Старые режимы сохранены.
Music Dolly реагирует на амплитуду локального трека, выключен по умолчанию и не меняет базовую механику камеры.

Северное сияние, звёзды и природные частицы используют ограниченное число элементов на каждом уровне детализации. Светлячки Luminous меняют активность в сумерках и дождь.

Local profiles offer an inspect-before-apply workflow, undo and overwrite confirmation.
The new sky uses layered aurora curtains and a galaxy-like field with detail-dependent budgets.
The new companions are local procedural cosmetics, with bounded geometry and adaptive detail. Music Dolly
is an optional, smooth camera effect linked to the currently playing local track.

## Из ранее интегрированной beta.13 / Previous beta.13 changes

| Функция / Feature | Путь в меню / Menu path |
|---|---|
| Призматические крылья Silk / Prism silk wings | Effects → Aura → Shape: Wings → Aura Finish: Silk |
| Магический круг / Layered rune halo | Visuals → Neon Studio → Jump Halo, Halo Style: Runes |
| Плавный призматический шлейф / Holographic prism trail | Effects → Trails → Style: Prism (или/or Electric) |
| Сравнение эскизов без смены настроек / A/B preset sketches | Studio → Drift, Aurora или/or Nova → A: current / B: preset → Apply B |
| Статичные эскизы / Reduced preview motion | Studio → Sketches: still |
| Dynamic Island: читаемые подписи и значки, спокойная анимация / distinct source glyphs | HUD → Dynamic Island → Layout: Signal, Reduce Motion |
| Контрастный хотбар без смещения маркера / Fixed slot marker | HUD → Custom Hotbar → Preset: Focus Rail |

Silk, Runes и Prism меняют геометрию в зависимости от уровня детализации. Старые режимы сохранены;
повреждённые NaN-значения числовых настроек не должны ломать геометрию; подписка не требуется. Это новые реализации, а не подтверждённое измерениями преимущество перед другими модами.
На слабых ПК начните с Drift и Laptop 4 GB.

## Приёмка preview / Preview checks

Матрица зависимостей, сценарии и протокол FPS: [RELEASE-CHECKLIST.md](docs/RELEASE-CHECKLIST.md).
Сборка, автотесты и проверка JAR не заменяют проверку Minecraft на реальном GPU.
Minecraft 1.21.x, Bedrock, Forge/NeoForge не заявлены совместимыми.

- В отдельной копии одиночного мира проверьте Wings/Silk в первом и третьем лице; сравните Particles и Jewels.
- Проверьте Runes при повторных прыжках и смене мира, Prism/Electric при движении, неподвижности и телепорте.
- В Studio сравните A/B, сбросьте B без изменений, затем примените B и отмените; проверьте сохранение после перезапуска.
- В Dynamic Island проверьте уведомления и ширину на разных GUI Scale; сравните Focus Rail при смене слотов.
- Загрузите копию старого конфига beta.12, проверьте HUD и восстановление параметров при снятии Optimization.
- Сравните Fabric API, Sodium и Sodium + Iris; при активном shader pack своя постобработка ChromaVisuals уступает ему.
- На слабом ПК проверяйте фейерверки, смену мира и FPS/P99 по одному протоколу. Реальные замеры ещё необходимы.

Validate Wings, Runes, Prism/Electric, Studio A/B and undo, Dynamic Island and Focus Rail, migration of beta.12
configs, compatible optional mods and frame times in the same route using the checklist. No in-game or
hardware performance guarantee is implied by the automated tests. This branch is a tester candidate,
not a published stable release or public download hub.

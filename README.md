# ChromaVisuals

Авторы: **STRAXVDUSHE**, **x3demco** · Версия: **1.0.0-beta.13-preview.1** · Лицензия: **Все права защищены** (см. LICENSE)

Клиентский мод для Minecraft **26.1.2** (Fabric): своё меню, информационные панели HUD, визуальные эффекты,
текст песен в мире и оптимизация для слабых ПК.

Сообщить об ошибке: https://github.com/ONLINELIBHTML/ChromaVisuals/issues

**Preview** — тестовая сборка, не стабильный релиз. Мод бесплатный: для использования функций ChromaVisuals
не нужны подписка, лицензионный ключ или отдельная учётная запись ChromaVisuals.

## Быстрый старт / Quick start

**RU**
1. Запустите Minecraft Java Edition 26.1.2 с Fabric Loader 0.19.5+ и Java 25.
2. Поместите совместимый Fabric API и `ChromaVisuals-1.0.0-beta.13-preview.1.jar` (не `-sources.jar`) в папку `mods`
   вашего экземпляра игры. Не оставляйте две версии ChromaVisuals; перед тестом сохраните копию конфигов.
3. Войдите в одиночный мир и нажмите **J**. На слабом ПК выберите Performance → Optimization → Laptop 4 GB;
   если этого мало, попробуйте Potato. Откройте Studio, чтобы настроить эффекты.

**EN**
This is a free preview, not a stable release. No subscription, license key or separate ChromaVisuals account is required.
1. Use Minecraft Java Edition 26.1.2, Fabric Loader 0.19.5+ and Java 25.
2. Add a compatible Fabric API and `ChromaVisuals-1.0.0-beta.13-preview.1.jar` (not the sources JAR) to your instance's
   `mods` folder. Keep just one ChromaVisuals version and back up your configs before testing.
3. Enter a single-player world and press **J**. Try Performance → Optimization → Laptop 4 GB (or Potato)
   on low-end systems, and open Studio to customize effects.

## Требования
- Fabric Loader 0.19.5+, Fabric API
- Java 25
- Необязательно: Sodium, Sodium Extra (функция Optimization настраивает их автоматически)

## Сборка
```
./gradlew build
```

## Управление
- **J** - меню мода (закрывается той же клавишей)

## Лицензия
© 2026 STRAXVDUSHE, x3demco. Все права защищены. Код открыт только для прозрачности и сообщений об ошибках:
перезаливать мод, изменять и использовать код или ресурсы без разрешения авторов нельзя.

Внутри jar лежит библиотека [JLayer](https://github.com/umjammer/jlayer) 1.0.1 (декодер MP3 для встроенного плеера), она распространяется по лицензии LGPL 2.1 и на неё правила выше не распространяются.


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
Пять палитр и шесть переключателей работают сразу. Auto выбирает цвет по домену сервера.
Кнопка «Включить 4 ГБ» включает профиль Laptop отдельно от пресета. «Отменить» возвращает
предыдущую правку Studio, доступно до 12 шагов в текущем запуске игры.

В карточках модулей показываются три основные настройки. Нажмите «Все настройки» для полного списка.
Поиск всегда открывает подробный вид. Для обычных частиц отключите Glow Effects.

## Проверка preview / Preview test checklist

В этой ветке исправляется диагностика сбойных слоёв рендера, исключается копирование кадра ради невидимых солнечных
лучей, а Effects → Aura → Shape: Wings → Aura Finish: Silk получает новую призменную геометрию крыльев.
Автотесты не заменяют проверку на видеокарте. Следующие сценарии пока не означают подтверждённую совместимость:

- Одиночный мир: переключите первое / третье лицо, пройдитесь и повернитесь с Silk Wings; затем сравните Particles и Jewels.
- В старом конфиге beta.12 проверьте меню, HUD и выбор Aura; переключите пресет Laptop 4 GB и обратно.
- Сравните обычную игру, Sodium и Sodium + Iris (с совместимыми версиями); при активном пакете шейдеров Iris
  постобработка ChromaVisuals должна уступать ему.
- На слабом ПК выпустите фейерверк, проверьте прыжки, фризы и FPS с / без Optimization в одной и той же сцене.
- При ошибке приложите версию игры/мода, GPU, список модов, шаги воспроизведения и фрагмент `logs/latest.log`.

Test the Wings/Silk visual in first- and third-person, old beta.12 configs, the Laptop 4 GB preset and fireworks in
single-player. Repeat with compatible Sodium/Iris builds. Compare the same scene with Optimization on and off.
For issues, include your game/mod versions, GPU, other mods, reproduction steps and relevant `logs/latest.log` lines.
These are manual acceptance scenarios, not claims of verified GPU performance.

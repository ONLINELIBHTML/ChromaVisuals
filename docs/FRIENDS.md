# Chroma Social + Friends · preview

**Глобальные друзья.** Меню (клавиша **J**) → **HUD → Friends → настройки → Chroma Social**. Всем участникам нужен один доверенный HTTPS-сервис. Встроенного общедоступного сервиса в этой предварительной сборке нет; [запуск своего сервиса](../social-service/README.md). Адрес должен быть адресом Chroma Social, а не игрового Minecraft-сервера. Пока пользователь сам не подключится, клиент ничего в сеть Chroma Social не отправляет.

Выбери псевдоним и подключись, скопируй свой публичный код. Во вкладке заявок можно пригласить друга по его коду. После принятия заявки появляются статус, межсерверные личные сообщения и, только если друг отдельно разрешил, адрес его текущего публичного игрового сервера. Онлайн означает «подключён к Chroma Social»; одиночные миры и локальные адреса не публикуются. При потере связи интерфейс не выдаёт устаревшее состояние за онлайн/офлайн. Для удаления друга/блокировки открой его карточку. Переписку может прочитать оператор выбранного сервиса: сквозного шифрования нет. Chroma ID не подтверждает владение Minecraft-ником. Не передавай файл из `.chromavisuals-private/`: это приватный доступ, не код друга.

**Global friends.** J → HUD → Friends settings → Chroma Social. Connect to the same trusted relay as your friends; this preview does not bundle a hosted public endpoint. Add each other by public code; accepted friends can exchange private messages even on different Minecraft servers. Sharing your current public server address is a separate opt-in. The secret is private to that relay and is not a Minecraft login. A signed-in relay operator can read stored messages. Use profile controls to disconnect without deleting or to delete your social account.

**HUD.** При включённом Chroma Social виджет показывает только принятых друзей этого сервиса. По умолчанию видны только онлайн (зелёный). Чтобы видеть отсутствующих, включи «Показывать офлайн» (серый); оба цвета настраиваются независимо. Открой чат: ЛКМ перетаскивает, колёсико масштабирует, ПКМ переключает страницы длинного списка.

## Локальный режим без сервиса / Local-only mode

**Русский.** Открой меню (по умолчанию **J**) → **HUD → Friends → шестерёнка → Управление друзьями**. Введи игровой ник и нажми «Добавить» или Enter. Добавить можно и отсутствующего игрока. Чтобы удалить такого друга, включи «Показывать офлайн», затем нажми «Удалить» у нужной строки.

По умолчанию видны только друзья из **списка игроков текущего сервера (Tab)**, их ники зелёные. «Офлайн» означает «нет в этом списке», а не «не играет в Minecraft». Имена в сети и не в сети имеют отдельные настройки цвета; начальный цвет офлайн — серый. В чате перетащи виджет левой кнопкой, измени масштаб колёсиком. Если строк много, ПКМ в чате переключает страницы HUD; полный список в меню прокручивается.

Список хранится только на этом компьютере в `config/chromavisuals/friends.json`. Ники и UUID не отправляются в сторонние сервисы и не входят в экспортируемые профили мода. Как только ник совпадёт с одним профилем в Tab, дальнейшая проверка идёт по UUID, в том числе после смены ника. Серверы с другими UUID (например, offline-mode) могут не распознать того же игрока. Нет приглашений, аккаунтов или межсерверного отслеживания.

**English.** Open the menu (**J** by default) → **HUD → Friends → settings → Manage friends**. Enter a Minecraft username and press Add friend or Enter. Enable **Show offline** to include or remove absent friends. Online names default to green and offline names to gray; both colors are independent. Open chat to drag the HUD, use the wheel to scale it and right-click it to turn a page when the list is long.

Presence means listed on this connection, not global Minecraft activity. The local address book binds known profiles by UUID, never saves presence and is not shared with module profiles. A server providing a different UUID will not be treated as the same bound friend.

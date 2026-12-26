# Friends · preview

**Русский.** Открой меню (по умолчанию **J**) → **HUD → Friends → шестерёнка → Управление друзьями**. Введи игровой ник и нажми «Добавить» или Enter. Добавить можно и отсутствующего игрока. Чтобы удалить такого друга, включи «Показывать офлайн», затем нажми «Удалить» у нужной строки.

По умолчанию видны только друзья из **списка игроков текущего сервера (Tab)**, их ники зелёные. «Офлайн» означает «нет в этом списке», а не «не играет в Minecraft». Имена в сети и не в сети имеют отдельные настройки цвета; начальный цвет офлайн — серый. В чате перетащи виджет левой кнопкой, измени масштаб колёсиком. Если строк много, ПКМ в чате переключает страницы HUD; полный список в меню прокручивается.

Список хранится только на этом компьютере в `config/chromavisuals/friends.json`. Ники и UUID не отправляются в сторонние сервисы и не входят в экспортируемые профили мода. Как только ник совпадёт с одним профилем в Tab, дальнейшая проверка идёт по UUID, в том числе после смены ника. Серверы с другими UUID (например, offline-mode) могут не распознать того же игрока. Нет приглашений, аккаунтов или межсерверного отслеживания.

**English.** Open the menu (**J** by default) → **HUD → Friends → settings → Manage friends**. Enter a Minecraft username and press Add friend or Enter. Enable **Show offline** to include or remove absent friends. Online names default to green and offline names to gray; both colors are independent. Open chat to drag the HUD, use the wheel to scale it and right-click it to turn a page when the list is long.

Presence means listed on this connection, not global Minecraft activity. The local address book binds known profiles by UUID, never saves presence and is not shared with module profiles. A server providing a different UUID will not be treated as the same bound friend.

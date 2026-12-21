package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.developer.chromavisuals.util.NotifySounds;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Помощник для FunTime. Только показывает то, что сервер и так прислал или что известно
 * из правил сервера: ничего не нажимает, не пишет команды и не использует предметы сам.
 *
 * Кулдауны: сервер ставит перезарядку особых предметов обычным пакетом кулдауна,
 * мод запоминает её длину и показывает обратный отсчёт.
 * Трапки и пласты: сколько ещё простоит своя клетка или стена (15 / 20 / 60 секунд по вики сервера).
 * Ивенты: сервер пишет в чат о появлении ивента, координаты приходят через 3 минуты.
 * Мод узнаёт ивенты сервера по названию, показывает фазу, редкость, координаты,
 * направление и расстояние, а для глобального Смертельного вагона считает время до 16:00 и 20:00 МСК.
 */
public class FunTimeHelperModule extends AssistModule {

    public static FunTimeHelperModule INSTANCE;

    private static final String[] RARITIES = {"Any", "Rich", "Elite", "Legendary"};

    // ---------------------------------------------------------------- настройки

    private final BooleanSetting cooldowns = register(new BooleanSetting(
            "Item Cooldowns", "Countdown for items on cooldown: traps, layers, disorientation and other special items, pearls, apples", true));
    private final BooleanSetting onlySpecial = register(new BooleanSetting(
            "Only Special Items", "Show only items from the list below, not pearls and other ordinary items", false));
    private final TextSetting specialNames = register(new TextSetting(
            "Special Items", "Names of special items, separated by commas (any part of the name works)",
            "Трапка, Пласт, Дезориентация, Явная пыль, Огненный шар, Снежок, Божья аура", "трапка, пласт", 300));
    private final BooleanSetting readySound = register(new BooleanSetting(
            "Ready Sound", "Quiet sound when a special item is ready again", false));

    private final BooleanSetting trapTimers = register(new BooleanSetting(
            "Trap Timers", "How long your own trap or layer will stand after you used it", true));
    private final NumberSetting trapTime = register(new NumberSetting(
            "Trap Time", "How long a trap stands", 5, 60, 1, 15, "s"));
    private final NumberSetting wallTime = register(new NumberSetting(
            "Layer Wall Time", "How long a layer placed as a wall stands", 5, 120, 1, 20, "s"));
    private final NumberSetting floorTime = register(new NumberSetting(
            "Layer Floor Time", "How long a layer placed flat (looking up or down) stands", 5, 120, 1, 60, "s"));

    private final BooleanSetting events = register(new BooleanSetting(
            "Event Timers", "Events from chat: name, rarity, phase, coordinates and how long it has been going", true));
    private final ModeSetting minRarity = register(new ModeSetting(
            "Min Rarity", "Hide events with lower loot rarity (when the server names it)", RARITIES, 0));
    private final BooleanSetting markers = register(new BooleanSetting(
            "World Markers", "Events with coordinates are shown as a marker in the world with the name, timer and distance instead of a line in the list", true));
    private final BooleanSetting markerBeam = register(new BooleanSetting(
            "Marker Beam", "Light column above the event marker, easy to see from far away", true));
    private final BooleanSetting edgeArrow = register(new BooleanSetting(
            "Edge Arrow", "When the event is behind you or off screen, an arrow at the screen edge shows where to turn", true));
    private final ColorSetting markerColor = register(new ColorSetting(
            "Marker Color", "Color of the event markers", 255, 170, 60, 255));
    private final NumberSetting markerScale = register(new NumberSetting(
            "Marker Size", "Size of the marker text", 0.5f, 2f, 0.05f, 1f, "x"));
    private final BooleanSetting eventSound = register(new BooleanSetting(
            "Event Sound", "Sound when a new event appears and when its coordinates arrive", true));
    private final BooleanSetting nextEvent = register(new BooleanSetting(
            "Next Event", "Approximate time of the next regular event (they come every 15 minutes)", true));
    private final BooleanSetting globalEvents = register(new BooleanSetting(
            "Death Wagon", "Countdown to the global Death Wagon event at 16:00 and 20:00 Moscow time", true));
    private final NumberSetting globalBefore = register(new NumberSetting(
            "Wagon Show Before", "Show the Death Wagon countdown this long before it starts", 5, 240, 5, 60, "min"));
    private final NumberSetting maxTime = register(new NumberSetting(
            "Event Max Time", "How long to show an event after it really started, if the server did not say it ended. Regular events come every 15 minutes, so one never lasts longer", 3, 15, 1, 10, "min"));
    private final TextSetting extraWords = register(new TextSetting(
            "Extra Event Words", "Your own words for new events, separated by commas. A message with such a word and a time or coordinates becomes a timer",
            "", "новый ивент", 200));

    // ---------------------------------------------------------------- ивенты сервера

    /** Вид ивента: как узнать в чате, иконка, через сколько придут координаты, фазы и подсказка. */
    private record Kind(String en, String ru, Pattern match, Item icon, boolean regular, int coordsDelay,
                        String hint, int[] phases, String[] phaseEn, String[] phaseRu,
                        boolean teleport, String waitEn, String waitRu) {
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static final int[] NONE = {};
    private static final String[] NO_NAMES = {};

    private static Kind regular(String en, String ru, String regex, Item icon, int coordsDelay, String hint) {
        return new Kind(en, ru, p(regex), icon, true, coordsDelay, hint, NONE, NO_NAMES, NO_NAMES,
                false, "coords in", "коорд. через");
    }

    /** Ивент, на который попадают телепортом: он всегда в списке, а не меткой в мире. */
    private static Kind teleport(String en, String ru, String regex, Item icon, boolean regular, int waitSeconds, String hint) {
        return new Kind(en, ru, p(regex), icon, regular, waitSeconds, hint, NONE, NO_NAMES, NO_NAMES,
                true, "portal in", "портал через");
    }

    private static Kind summoned(String en, String ru, String regex, Item icon, int coordsDelay,
                                 int[] phases, String[] phaseEn, String[] phaseRu) {
        return new Kind(en, ru, p(regex), icon, false, coordsDelay, "", phases, phaseEn, phaseRu,
                false, "coords in", "коорд. через");
    }

    /** Ивенты FunTime по вики сервера (funtime.wiki, декабрь 2026). */
    private static final List<Kind> KINDS = List.of(
            // стандартные: каждые 15 минут, о появлении пишут сразу, координаты через 3 минуты
            regular("Volcano", "Вулкан", "вулкан", Items.MAGMA_BLOCK, 180, ""),
            regular("Meteor Shower", "Метеоритный дождь", "метеорит", Items.FIRE_CHARGE, 180, ""),
            regular("Killer Beacon", "Маяк убийца", "маяк\\S*[\\s-]+убийц", Items.BEACON, 180, ""),
            teleport("Hell Massacre", "Адская резня", "адск\\S*\\s+резн", Items.NETHERRACK, true, 180, "/warp portal"),
            teleport("Death Chest", "Сундук смерти", "сундук\\S*\\s+смерти", Items.CHEST, true, 0, "/darena"),
            regular("Geyser", "Гейзер", "гейзер", Items.LAVA_BUCKET, 180, ""),
            regular("Cursed Cemetery", "Проклятое кладбище", "проклят\\S*\\s+кладбищ", Items.SKELETON_SKULL, 180, ""),
            // призывные: их ставят игроки
            summoned("Mystic Chest", "Мистический сундук", "мистическ\\S*\\s+сундук|(?<![а-яё])мистик", Items.ENDER_CHEST, 180,
                    NONE, NO_NAMES, NO_NAMES),
            summoned("Airdrop", "Аирдроп", "аир-?\\s?дроп|airdrop|эйрдроп", Items.BARREL, 0,
                    new int[]{60}, new String[]{"falls in"}, new String[]{"упадёт через"}),
            summoned("Undead Altar", "Алтарь нежити", "алтар\\S*\\s+нежит", Items.WITHER_SKELETON_SKULL, 0,
                    new int[]{60, 600}, new String[]{"gates open in", "mobs, ends in"}, new String[]{"врата через", "мобы, конец через"}),
            summoned("Mysterious Beacon", "Загадочный маяк", "загадочн\\S*\\s+маяк", Items.LODESTONE, 0,
                    new int[]{60}, new String[]{"coins in"}, new String[]{"монеты через"}),
            // глобальный: 16:00 и 20:00 МСК
            teleport("Death Wagon", "Смертельный вагон", "смертельн\\S*\\s+вагон", Items.MINECART, false, 0, "/warp wagon")
    );
    private static final Kind GENERIC = new Kind("Event", "Ивент", p("ивент|event"), Items.BELL, false, 0,
            "", NONE, NO_NAMES, NO_NAMES, false, "coords in", "коорд. через");
    private static final Kind WAGON = KINDS.get(KINDS.size() - 1);

    private static final Pattern RARITY = p("(обычн|солидн|богат|элитн|легендарн)");
    private static final Pattern END = p("заверш|окончен|закончил|исчез");
    private static final Pattern GENERIC_WORD = p("ивент|событи|event");

    private static final Pattern TIME_MIN_SEC = p("(\\d{1,3})\\s*(?:мин\\S*|m\\b|min\\S*)\\s*(?:(\\d{1,2})\\s*(?:сек\\S*|s\\b|sec\\S*))?");
    private static final Pattern TIME_SEC = p("(\\d{1,4})\\s*(?:сек\\S*|s\\b|sec\\S*)");
    private static final Pattern TIME_CLOCK = p("(?<![\\d:])(\\d{1,2}):(\\d{2})(?![\\d:])");
    private static final Pattern COORDS = p("(-?\\d{1,7})[\\s,;/]+(-?\\d{1,3})[\\s,;/]+(-?\\d{1,7})");
    private static final Pattern COORDS_XZ = p("[xх]\\s*[:=]?\\s*(-?\\d{1,7}).{0,24}?z\\s*[:=]?\\s*(-?\\d{1,7})");
    /** Сообщение игрока: "[G] Ник: текст" или "Ник » текст". Такие не считаем объявлениями. */
    private static final Pattern PLAYER_CHAT = Pattern.compile("^.{0,40}?(?<![A-Za-z0-9_])[A-Za-z0-9_]{3,16}\\s*(?::|»|⇨|➥|->|→)\\s");

    /** Активный ивент. */
    private static final class Event {
        final Kind kind;
        int rarity = -1;
        final long firstMillis; // первое сообщение о нём, дальше не сдвигается
        long startMillis;    // когда начнётся (по времени из сообщения), 0 если неизвестно
        long coordsMillis;   // когда ждём координаты, 0 если не ждём
        long phaseStart;     // от этого момента считаются фазы призывных ивентов
        Integer x;
        Integer y;
        Integer z;

        Event(Kind kind, long now) {
            this.kind = kind;
            this.firstMillis = now;
        }
    }

    /** Кулдаун предмета: когда начался (тики клиента), сколько длится, как выглядит. */
    private record Cooldown(int duration, long startTick, Item icon, String name, boolean special) {
    }

    /** Своя трапка или пласт: до какого тика стоит. */
    private record Placed(String name, Item icon, long endTick) {
    }

    private final Map<Identifier, Cooldown> active = new LinkedHashMap<>();
    private final List<Placed> placed = new ArrayList<>();
    private final Map<Kind, Event> eventsByKind = new LinkedHashMap<>();
    private long lastRegularMillis;
    private long clientTicks;

    public FunTimeHelperModule() {
        super("FunTime Helper", "Helper for FunTime: item cooldowns, trap and layer timers, event markers in the world and the next event countdown",
                Category.PVP, false);
        INSTANCE = this;
        this.panel.setIndex(0);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                this.onGameMessage(message);
            }
        });
    }

    @Override
    protected void onDisable() {
        this.active.clear();
        this.placed.clear();
        this.eventsByKind.clear();
        this.lastRegularMillis = 0;
    }

    @Override
    public void onTick() {
        this.clientTicks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            this.active.clear();
            this.placed.clear();
            return;
        }
        Iterator<Cooldown> it = this.active.values().iterator();
        while (it.hasNext()) {
            Cooldown c = it.next();
            if (this.clientTicks - c.startTick() >= c.duration()) {
                it.remove();
                if (c.special() && this.readySound.get()) {
                    NotifySounds.play(7, 0.5f, 1.6f);
                }
            }
        }
        this.placed.removeIf(t -> this.clientTicks >= t.endTick());

        long now = System.currentTimeMillis();
        this.eventsByKind.values().removeIf(e -> now > this.endOf(e));
        for (Event e : this.eventsByKind.values()) {
            // координаты так и не пришли: перестаём ждать, но ивент ещё показываем
            if (e.coordsMillis > 0 && now > e.coordsMillis + 60_000) {
                e.coordsMillis = 0;
            }
        }
    }

    /**
     * Когда ивент по-настоящему начался: по времени из сообщения, по приходу координат,
     * по открытию портала (для резни) или по объявлению.
     */
    private static long activeStart(Event e) {
        if (e.startMillis > 0) {
            return e.startMillis;
        }
        if (e.phaseStart > 0) {
            return e.phaseStart;
        }
        return e.firstMillis + e.kind.coordsDelay() * 1000L;
    }

    /**
     * Когда убрать ивент, если сервер не написал о конце. Считается от начала ивента,
     * а не от последнего сообщения о нём: повторные напоминания в чате не продлевают его бесконечно.
     */
    private long endOf(Event e) {
        int phases = 0;
        for (int s : e.kind.phases()) {
            phases += s;
        }
        long show = Math.max(Math.round(this.maxTime.get() * 60_000L), phases * 1000L + 30_000L);
        return activeStart(e) + show;
    }

    // ---------------------------------------------------------------- кулдауны и трапки

    /** Сервер поставил перезарядку (из миксина на ItemCooldowns, только для своего игрока). */
    public static void onCooldownStarted(Identifier group, int ticks) {
        FunTimeHelperModule m = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || mc.player == null || ticks <= 0) {
            return;
        }
        // имя и иконку берём у предмета этой группы из инвентаря (у трапки своё имя на обычном предмете)
        ItemStack found = ItemStack.EMPTY;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.isEmpty() && group.equals(mc.player.getCooldowns().getCooldownGroup(s))) {
                found = s;
                if (s.has(DataComponents.CUSTOM_NAME)) {
                    break;
                }
            }
        }
        Item icon = found.isEmpty() ? itemFromGroup(group) : found.getItem();
        String name = found.isEmpty() ? new ItemStack(icon).getHoverName().getString() : found.getHoverName().getString();
        boolean special = matchesAny(name, m.specialNames.get());

        if (m.trapTimers.get()) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("трапк") || lower.contains("trap")) {
                m.place(ru() ? "Трапка стоит" : "Trap stands", icon, m.trapTime.get());
            } else if (lower.contains("пласт") || lower.contains("layer")) {
                // пласт ставится по взгляду: смотришь вверх или вниз - горизонтальный, иначе стена
                boolean flat = Math.abs(mc.player.getXRot()) > 45f;
                m.place(ru() ? (flat ? "Пласт (пол)" : "Пласт (стена)") : (flat ? "Layer (floor)" : "Layer (wall)"),
                        icon, flat ? m.floorTime.get() : m.wallTime.get());
            }
        }
        if (!m.cooldowns.get() || (m.onlySpecial.get() && !special)) {
            return;
        }
        m.active.put(group, new Cooldown(ticks, m.clientTicks, icon, name, special));
    }

    private void place(String name, Item icon, float seconds) {
        this.placed.removeIf(t -> t.name().equals(name));
        this.placed.add(new Placed(name, icon, this.clientTicks + Math.round(seconds * 20)));
    }

    public static void onCooldownEnded(Identifier group) {
        FunTimeHelperModule m = INSTANCE;
        if (m != null) {
            m.active.remove(group);
        }
    }

    private static Item itemFromGroup(Identifier group) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(group).orElse(Items.CLOCK);
    }

    // ---------------------------------------------------------------- чат

    private void onGameMessage(Component message) {
        if (!this.isEnabled() || !this.events.get()) {
            return;
        }
        String text = message.getString().replace('\n', ' ');
        if (text.length() <= 400) {
            this.handle(text, System.currentTimeMillis());
        }
    }

    /** Разбор одной строки чата от сервера. */
    void handle(String text, long now) {
        Kind kind = null;
        Matcher km = null;
        for (Kind k : KINDS) {
            Matcher m = k.match().matcher(text);
            if (m.find()) {
                kind = k;
                km = m;
                break;
            }
        }
        if (kind == null) {
            if (!GENERIC_WORD.matcher(text).find() && firstMatch(text.toLowerCase(Locale.ROOT), this.extraWords.get()) == null) {
                return;
            }
            kind = GENERIC;
        }
        // "[G] Steve: вулкан 100 70 200" пишет игрок, а не сервер: такому не верим
        Matcher pc = PLAYER_CHAT.matcher(text);
        if (pc.find() && (km == null || pc.end() <= km.start())) {
            return;
        }

        long seconds = parseSeconds(text);
        if (END.matcher(text).find() && seconds < 0) {
            this.eventsByKind.remove(kind);
            return;
        }
        int[] xyz = parseCoords(text);
        if (kind == GENERIC && seconds < 0 && xyz == null) {
            return; // просто слово "ивент" в каком-то сообщении
        }

        Event e = this.eventsByKind.get(kind);
        boolean fresh = e == null;
        if (fresh) {
            e = new Event(kind, now);
            this.eventsByKind.put(kind, e);
        }
        Matcher r = RARITY.matcher(text);
        if (r.find()) {
            e.rarity = rarityIndex(r.group(1).toLowerCase(Locale.ROOT));
        }
        if (seconds >= 0) {
            e.startMillis = now + seconds * 1000;
        }
        boolean coordsNew = false;
        if (xyz != null) {
            coordsNew = e.x == null;
            e.x = xyz[0];
            e.y = xyz[1] == Integer.MIN_VALUE ? null : xyz[1];
            e.z = xyz[2];
            e.coordsMillis = 0;
            if (e.phaseStart == 0) {
                e.phaseStart = now;
            }
        } else if (fresh && kind.coordsDelay() > 0 && seconds < 0) {
            // о появлении пишут сразу, а координаты сервер присылает позже
            e.coordsMillis = now + kind.coordsDelay() * 1000L;
        }
        if (fresh && kind.phases().length > 0 && e.phaseStart == 0) {
            e.phaseStart = now;
        }
        if (fresh && kind.regular()) {
            this.lastRegularMillis = now;
        }
        if (this.eventSound.get() && (fresh || coordsNew) && this.passesRarity(e)) {
            NotifySounds.play(fresh ? 3 : 4, 0.6f, fresh ? 1.0f : 1.4f);
        }
    }

    /** Время из сообщения в секундах или -1: "через 5 минут", "4 мин 30 сек", "45 сек", "04:30". */
    static long parseSeconds(String text) {
        Matcher m = TIME_MIN_SEC.matcher(text);
        if (m.find()) {
            return Long.parseLong(m.group(1)) * 60 + (m.group(2) == null ? 0 : Long.parseLong(m.group(2)));
        }
        if ((m = TIME_SEC.matcher(text)).find()) {
            return Long.parseLong(m.group(1));
        }
        if ((m = TIME_CLOCK.matcher(text)).find()) {
            int a = Integer.parseInt(m.group(1));
            int b = Integer.parseInt(m.group(2));
            return b < 60 ? a * 60L + b : -1;
        }
        return -1;
    }

    /** Координаты x y z или x ~ z (y = MIN_VALUE), либо null. Числа времени не путаем с координатами. */
    static int[] parseCoords(String text) {
        String clean = TIME_MIN_SEC.matcher(text).replaceAll(" ");
        clean = TIME_SEC.matcher(clean).replaceAll(" ");
        clean = TIME_CLOCK.matcher(clean).replaceAll(" ");
        Matcher full = COORDS.matcher(clean);
        if (full.find()) {
            int y = Integer.parseInt(full.group(2));
            if (y >= -64 && y <= 320) {
                return new int[]{Integer.parseInt(full.group(1)), y, Integer.parseInt(full.group(3))};
            }
        }
        Matcher xz = COORDS_XZ.matcher(clean);
        if (xz.find()) {
            return new int[]{Integer.parseInt(xz.group(1)), Integer.MIN_VALUE, Integer.parseInt(xz.group(2))};
        }
        return null;
    }

    private static int rarityIndex(String word) {
        if (word.startsWith("легенд")) {
            return 3;
        }
        if (word.startsWith("элит")) {
            return 2;
        }
        if (word.startsWith("богат")) {
            return 1;
        }
        return 0;
    }

    private boolean passesRarity(Event e) {
        return e.rarity < 0 || e.rarity >= this.minRarity.index();
    }

    // ---------------------------------------------------------------- панель

    @Override
    public void collectLines(List<String> out) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        String sec = ru() ? "с" : "s";
        for (Cooldown c : this.active.values()) {
            float left = (c.duration() - (this.clientTicks - c.startTick()) - partial) / 20f;
            if (left > 0) {
                out.add(withItem(c.icon(), shortName(c.name()) + ": " + String.format(Locale.ROOT, "%.1f ", left) + sec));
            }
        }
        for (Placed t : this.placed) {
            float left = (t.endTick() - this.clientTicks - partial) / 20f;
            if (left > 0) {
                out.add(withItem(t.icon(), t.name() + ": " + String.format(Locale.ROOT, "%.1f ", left) + sec));
            }
        }
        if (!this.events.get()) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean ru = ru();
        boolean pendingRegular = false;
        for (Event e : this.eventsByKind.values()) {
            if (!this.passesRarity(e)) {
                continue;
            }
            if (e.kind.teleport()) {
                // на такие ивенты попадают командой: в списке с подсказкой
                out.add(withItem(e.kind.icon(), this.title(e, ru) + ": " + this.status(e, now, ru) + "  " + e.kind.hint()));
            } else if (e.x == null) {
                // координат ещё нет: это и есть следующий ивент
                pendingRegular |= e.kind.regular();
                if (this.nextEvent.get()) {
                    out.add(withItem(e.kind.icon(), (ru ? "След. ивент: " : "Next event: ") + this.title(e, ru)
                            + ", " + this.status(e, now, ru)));
                }
            } else if (!this.markers.get()) {
                out.add(withItem(e.kind.icon(), this.title(e, ru) + ": " + this.status(e, now, ru)
                        + "  " + e.x + ' ' + (e.y == null ? "~" : e.y.toString()) + ' ' + e.z + this.directionText(e, mc, ru)));
            }
        }
        if (this.nextEvent.get() && this.lastRegularMillis > 0 && !pendingRegular) {
            long next = this.lastRegularMillis + 15 * 60_000L;
            if (next > now) {
                out.add(withItem(Items.CLOCK, (ru ? "След. ивент: ~" : "Next event: ~") + clock((next - now) / 1000)));
            }
        }
        if (this.globalEvents.get() && !this.eventsByKind.containsKey(WAGON)) {
            long left = secondsToWagon();
            if (left <= this.globalBefore.get() * 60) {
                out.add(withItem(Items.MINECART, (ru ? WAGON.ru() : WAGON.en()) + ": " + clock(left) + "  /warp wagon"));
            }
        }
    }

    /** Название ивента с редкостью. */
    private String title(Event e, boolean ru) {
        String name = ru ? e.kind.ru() : e.kind.en();
        return e.rarity >= 0 ? name + " [" + rarityName(e.rarity, ru) + "]" : name;
    }

    /** Что сейчас с ивентом: отсчёт до начала, до координат, фаза или сколько уже идёт. */
    private String status(Event e, long now, boolean ru) {
        if (e.startMillis > now) {
            return (ru ? "через " : "in ") + clock((e.startMillis - now) / 1000);
        }
        if (e.x == null && e.coordsMillis > now) {
            return (ru ? e.kind.waitRu() : e.kind.waitEn()) + " " + clock((e.coordsMillis - now) / 1000);
        }
        String phase = phaseText(e, now, ru);
        if (phase != null) {
            return phase;
        }
        long from = activeStart(e);
        return (ru ? "идёт " : "on for ") + clock(Math.max(0, now - from) / 1000);
    }

    private String directionText(Event e, Minecraft mc, boolean ru) {
        if (mc.player.level().dimension() != Level.OVERWORLD) {
            return "";
        }
        double dx = e.x + 0.5 - mc.player.getX();
        double dz = e.z + 0.5 - mc.player.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        return "  " + arrow(dx, dz, mc.player.getYRot()) + ' ' + dist + (ru ? "м" : "m");
    }

    // ---------------------------------------------------------------- метки в мире

    private final double[] proj = new double[3];

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!this.events.get() || !this.markers.get() || this.eventsByKind.isEmpty() || mc.player == null
                || mc.options.hideGui || !ModConfig.hudEnabled || mc.player.level().dimension() != Level.OVERWORLD
                || !WorldProjector.begin(mc)) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        Vec3 eye = mc.player.getEyePosition(partial);
        long now = System.currentTimeMillis();
        boolean ru = ru();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        for (Event e : this.eventsByKind.values()) {
            if (e.x == null || e.kind.teleport() || !this.passesRarity(e)) {
                continue;
            }
            double x = e.x + 0.5;
            double z = e.z + 0.5;
            // высоту сервер иногда не пишет: тогда метка на уровне глаз
            double y = e.y != null ? e.y + 1.0 : eye.y;
            double dist = Math.sqrt((x - eye.x) * (x - eye.x) + (y - eye.y) * (y - eye.y) + (z - eye.z) * (z - eye.z));
            String title = this.title(e, ru);
            String timer = this.status(e, now, ru);
            String meters = Math.round(dist) + (ru ? " м" : " m");
            if (WorldProjector.project(x, y, z, this.proj)
                    && this.proj[0] >= 0 && this.proj[0] <= screenW && this.proj[1] >= 0 && this.proj[1] <= screenH) {
                if (this.markerBeam.get()) {
                    this.drawBeam(g, x, y, z);
                }
                this.drawMarker(g, mc, e, (float) this.proj[0], (float) this.proj[1], title, timer, meters);
            } else if (this.edgeArrow.get()) {
                this.drawEdge(g, mc, e, x, y, z, title, meters, screenW, screenH);
            }
        }
    }

    /** Светлый столб над меткой: видно издалека. */
    private void drawBeam(GuiGraphicsExtractor g, double x, double y, double z) {
        double[] top = new double[3];
        if (!WorldProjector.project(x, y + 60, z, top) || !WorldProjector.project(x, y, z, this.proj)) {
            return;
        }
        double ppb = WorldProjector.pixelsPerBlock(this.proj[2]);
        int half = (int) Math.max(1, Math.min(6, Math.round(ppb * 0.35)));
        int rgb = this.markerColor.argb() & 0xFFFFFF;
        int sx = (int) Math.round(this.proj[0]);
        int y0 = (int) Math.round(Math.min(top[1], this.proj[1]));
        int y1 = (int) Math.round(Math.max(top[1], this.proj[1]));
        g.fill(sx - half - 2, y0, sx + half + 2, y1, (0x22 << 24) | rgb);
        g.fill(sx - half, y0, sx + half, y1, (0x55 << 24) | rgb);
    }

    private void drawMarker(GuiGraphicsExtractor g, Minecraft mc, Event e, float sx, float sy,
                            String title, String timer, String meters) {
        Font font = mc.font;
        int color = this.markerColor.argb() | 0xFF000000;
        int w = Math.max(ModFont.width(font, title) + 12, Math.max(ModFont.width(font, timer), ModFont.width(font, meters)));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(sx, sy);
        float scale = this.markerScale.get();
        pose.scale(scale, scale);
        // ромб в точке ивента
        for (int i = -4; i <= 4; i++) {
            int h = 4 - Math.abs(i);
            g.fill(-h - 1, i, h + 2, i + 1, 0xCC000000);
        }
        for (int i = -3; i <= 3; i++) {
            int h = 3 - Math.abs(i);
            g.fill(-h, i, h + 1, i + 1, color);
        }
        // плашка над ромбом: иконка и название, таймер, расстояние
        int boxX = -w / 2 - 4;
        int boxY = -40;
        UiTheme.rrect(g, boxX, boxY, w + 8, 33, 3, 0xA0101018);
        g.fill(boxX + 2, boxY + 32, boxX + w + 6, boxY + 33, color);
        pose.pushMatrix();
        pose.translate(boxX + 3, boxY + 1.5f);
        pose.scale(0.625f, 0.625f);
        g.item(new ItemStack(e.kind.icon()), 0, 0);
        pose.popMatrix();
        ModFont.draw(g, font, title, boxX + 15, boxY + 3, color, false);
        int tw = ModFont.width(font, timer);
        ModFont.draw(g, font, timer, -tw / 2, boxY + 13, 0xFFF4F5FA, false);
        int mw = ModFont.width(font, meters);
        ModFont.draw(g, font, meters, -mw / 2, boxY + 22, 0xFFB8BCCB, false);
        pose.popMatrix();
    }

    /** Ивент позади или за краем экрана: стрелка у края, куда повернуть. */
    private void drawEdge(GuiGraphicsExtractor g, Minecraft mc, Event e, double x, double y, double z,
                          String title, String meters, int screenW, int screenH) {
        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        float yaw = mc.gameRenderer.getMainCamera().yRot();
        double target = Math.toDegrees(Math.atan2(-(x - cam.x), z - cam.z));
        double rel = Math.toRadians(((target - yaw) % 360 + 540) % 360 - 180);
        // по кругу вокруг центра экрана: вверх - впереди, вниз - позади
        double rx = screenW / 2.0 - 40;
        double ry = screenH / 2.0 - 30;
        float cx = (float) (screenW / 2.0 + Math.sin(rel) * rx);
        float cy = (float) (screenH / 2.0 - Math.cos(rel) * ry);
        if (Math.cos(rel) < 0) {
            // позади: внизу экрана чат и хотбар, поэтому прижимаем к боковому краю у середины
            double side = Math.sin(rel) < 0 ? -1 : 1;
            cx = (float) (screenW / 2.0 + side * rx);
            cy = (float) (screenH / 2.0 - Math.cos(rel) * ry * 0.35);
        }
        int color = this.markerColor.argb() | 0xFF000000;
        String arrow = arrow(x - cam.x, z - cam.z, yaw);
        String text = arrow + " " + title + "  " + meters;
        Font font = mc.font;
        int w = ModFont.width(font, text);
        float scale = this.markerScale.get() * 0.9f;
        // надпись целиком на экране, даже у самого края
        float half = (w / 2f + 6) * scale;
        cx = Math.max(half + 2, Math.min(screenW - half - 2, cx));
        cy = Math.max(10 * scale, Math.min(screenH - 10 * scale, cy));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(scale, scale);
        UiTheme.rrect(g, -w / 2 - 4, -6, w + 8, 13, 3, 0xA0101018);
        ModFont.draw(g, font, text, -w / 2, -4, color, false);
        pose.popMatrix();
    }

    /** Фаза призывного ивента по известным длительностям или null. */
    private static String phaseText(Event e, long now, boolean ru) {
        int[] phases = e.kind.phases();
        if (phases.length == 0 || e.phaseStart == 0) {
            return null;
        }
        long t = (now - e.phaseStart) / 1000;
        for (int i = 0; i < phases.length; i++) {
            if (t < phases[i]) {
                return (ru ? e.kind.phaseRu()[i] : e.kind.phaseEn()[i]) + " " + clock(phases[i] - t);
            }
            t -= phases[i];
        }
        return null;
    }

    private static String rarityName(int r, boolean ru) {
        return switch (r) {
            case 3 -> ru ? "Легендарный" : "Legendary";
            case 2 -> ru ? "Элитный" : "Elite";
            case 1 -> ru ? "Богатый" : "Rich";
            default -> ru ? "Солидный" : "Solid";
        };
    }

    /** Стрелка, куда идти относительно взгляда игрока. */
    private static String arrow(double dx, double dz, float yaw) {
        double target = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = ((target - yaw) % 360 + 540) % 360 - 180;
        String[] arrows = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};
        return arrows[(int) Math.floorMod(Math.round(rel / 45.0), 8L)];
    }

    /** Секунд до ближайшего Смертельного вагона (16:00 и 20:00 по Москве). */
    private static long secondsToWagon() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of("Europe/Moscow"));
        long best = Long.MAX_VALUE;
        for (int day = 0; day < 2; day++) {
            for (int hour : new int[]{16, 20}) {
                ZonedDateTime at = now.toLocalDate().plusDays(day).atTime(hour, 0).atZone(now.getZone());
                long s = Duration.between(now, at).getSeconds();
                if (s >= 0 && s < best) {
                    best = s;
                }
            }
        }
        return best;
    }

    private static String clock(long seconds) {
        if (seconds >= 3600) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        }
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static String shortName(String name) {
        return name.length() > 22 ? name.substring(0, 21) + "…" : name;
    }

    // ---------------------------------------------------------------- общее

    private static boolean ru() {
        return net.developer.chromavisuals.ModConfig.descriptionsRussian;
    }

    /** Первое слово из списка (через запятую), которое есть в тексте, или null. */
    private static String firstMatch(String lowerText, String list) {
        for (String raw : list.split(",")) {
            String w = raw.strip().toLowerCase(Locale.ROOT);
            if (!w.isEmpty() && lowerText.contains(w)) {
                return w;
            }
        }
        return null;
    }

    private static boolean matchesAny(String name, String list) {
        return firstMatch(name.toLowerCase(Locale.ROOT), list) != null;
    }
}

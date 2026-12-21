package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Помощник для серверов в духе FunTime. Только показывает то, что сервер и так прислал:
 * ничего не нажимает, не переключает слоты и не использует предметы сам.
 *
 * Кулдауны: сервер ставит перезарядку особых предметов (трапка, пласт, дезориентация...)
 * обычным пакетом кулдауна, его длину мод запоминает и показывает обратный отсчёт.
 * Ивенты: объявления в чате с временем и координатами превращаются в таймеры.
 * Аукцион: цена за одну штуку в подсказке и рамка у самого дешёвого лота на странице.
 */
public class FunTimeHelperModule extends AssistModule {

    public static FunTimeHelperModule INSTANCE;

    private final BooleanSetting cooldowns = register(new BooleanSetting(
            "Item Cooldowns", "Countdown for items on cooldown: traps, layers, disorientation and other special items, pearls, apples", true));
    private final BooleanSetting onlySpecial = register(new BooleanSetting(
            "Only Special Items", "Show only items from the list below, not pearls and other ordinary items", false));
    private final TextSetting specialNames = register(new TextSetting(
            "Special Items", "Names of special items, separated by commas (any part of the name works)",
            "Трапка, Пласт, Дезориентация, Явная пыль, Огненный смерч, Снежок, Божья аура, Зелье", "трапка, пласт", 300));

    private final BooleanSetting events = register(new BooleanSetting(
            "Event Timers", "Turn event announcements in chat into countdowns with coordinates", true));
    private final TextSetting eventWords = register(new TextSetting(
            "Event Words", "Words that mark an event announcement, separated by commas",
            "ивент, событие, сундук, вулкан, метеор, маяк, аирдроп, airdrop, event", "ивент, сундук", 300));

    private final BooleanSetting auction = register(new BooleanSetting(
            "Auction Helper", "In the auction: price for one piece in the tooltip and a frame around the cheapest lot of each item", true));
    private final ColorSetting cheapColor = register(new ColorSetting(
            "Cheapest Color", "Frame color of the cheapest lot", 90, 230, 120, 255));
    private final TextSetting auctionWords = register(new TextSetting(
            "Auction Title", "Words in the window title that mean it is the auction, separated by commas",
            "аукцион, auction, /ah", "аукцион", 120));

    private final BooleanSetting highlight = register(new BooleanSetting(
            "Highlight Messages", "Mark important server messages in chat: your lot sold, events, wipes", true));
    private final ColorSetting highlightColor = register(new ColorSetting(
            "Highlight Color", "Color of important messages", 255, 196, 64, 255));
    private final TextSetting highlightWords = register(new TextSetting(
            "Important Words", "Words that make a message important, separated by commas",
            "купил ваш, ваш лот, продан, вайп, ивент начался, вас атакует", "продан, вайп", 300));

    /** Кулдаун предмета: когда начался (тики клиента), сколько длится, как выглядит. */
    private record Cooldown(Identifier group, int duration, long startTick, Item icon, String name) {
    }

    /** Ивент из чата: название, когда начнётся (мс) или null, координаты. */
    private record EventTimer(String name, long endMillis, String coords, long seenMillis) {
    }

    private final Map<Identifier, Cooldown> active = new LinkedHashMap<>();
    private final Map<String, EventTimer> timers = new LinkedHashMap<>();
    private long clientTicks;

    public FunTimeHelperModule() {
        super("FunTime Helper", "Helper for FunTime: item cooldowns, event timers, auction prices, important messages",
                Category.PVP, false);
        INSTANCE = this;
        this.panel.setIndex(0);
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> this.onGameMessage(message, overlay));
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> this.onTooltip(stack, lines));
    }

    @Override
    protected void onDisable() {
        this.active.clear();
        this.timers.clear();
    }

    @Override
    public void onTick() {
        this.clientTicks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            this.active.clear();
            return;
        }
        this.active.values().removeIf(c -> this.clientTicks - c.startTick() >= c.duration());
        long now = System.currentTimeMillis();
        this.timers.values().removeIf(t -> t.endMillis() > 0 ? now > t.endMillis() + 60_000 : now > t.seenMillis() + 120_000);
    }

    // ------------------------------------------------------------------ кулдауны

    /** Сервер поставил перезарядку (из миксина на ItemCooldowns, только для своего игрока). */
    public static void onCooldownStarted(Identifier group, int ticks) {
        FunTimeHelperModule m = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || !m.cooldowns.get() || mc.player == null || ticks <= 0) {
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
        if (m.onlySpecial.get() && !matchesAny(name, m.specialNames.get())) {
            return;
        }
        m.active.put(group, new Cooldown(group, ticks, m.clientTicks, icon, name));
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

    // ------------------------------------------------------------------ чат: ивенты и важные сообщения

    private static final Pattern TIME_MIN_SEC = Pattern.compile("(\\d{1,3})\\s*(?:мин\\.?|минут[аы]?|m\\b|min)\\s*(?:(\\d{1,2})\\s*(?:сек\\.?|секунд[аы]?|s\\b|sec))?");
    private static final Pattern TIME_SEC = Pattern.compile("(\\d{1,4})\\s*(?:сек\\.?|секунд[аы]?|s\\b|sec)");
    private static final Pattern TIME_CLOCK = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b");
    private static final Pattern COORDS = Pattern.compile("(-?\\d{1,7})[ ,;/]+(-?\\d{1,3})[ ,;/]+(-?\\d{1,7})");
    private static final Pattern COORDS_XZ = Pattern.compile("[xXхХ]\\s*[:=]?\\s*(-?\\d{1,7}).{0,20}?[zZ]\\s*[:=]?\\s*(-?\\d{1,7})");

    private Component onGameMessage(Component message, boolean overlay) {
        if (!this.isEnabled() || overlay) {
            return message;
        }
        String text = message.getString();
        String lower = text.toLowerCase(Locale.ROOT);
        if (this.events.get()) {
            String word = firstMatch(lower, this.eventWords.get());
            if (word != null) {
                this.addEvent(text, lower, word);
            }
        }
        if (this.highlight.get() && firstMatch(lower, this.highlightWords.get()) != null) {
            int rgb = this.highlightColor.argb() & 0xFFFFFF;
            return Component.literal("\u25B6 ").withStyle(s -> s.withColor(rgb).withBold(true))
                    .append(message.copy().withStyle(s -> s.withColor(rgb)));
        }
        return message;
    }

    private void addEvent(String text, String lower, String word) {
        long now = System.currentTimeMillis();
        long seconds = -1;
        Matcher m = TIME_MIN_SEC.matcher(lower);
        if (m.find()) {
            seconds = Long.parseLong(m.group(1)) * 60 + (m.group(2) == null ? 0 : Long.parseLong(m.group(2)));
        } else if ((m = TIME_SEC.matcher(lower)).find()) {
            seconds = Long.parseLong(m.group(1));
        } else if ((m = TIME_CLOCK.matcher(lower)).find()) {
            seconds = Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2));
        }
        String coords = null;
        Matcher c = COORDS.matcher(text);
        if (c.find()) {
            coords = c.group(1) + " " + c.group(2) + " " + c.group(3);
        } else if ((c = COORDS_XZ.matcher(text)).find()) {
            coords = c.group(1) + " ~ " + c.group(2);
        }
        if (seconds < 0 && coords == null) {
            return; // просто упоминание слова, не объявление
        }
        String name = Character.toUpperCase(word.charAt(0)) + word.substring(1);
        EventTimer old = this.timers.get(name);
        String keepCoords = coords != null ? coords : (old != null ? old.coords() : null);
        long end = seconds >= 0 ? now + seconds * 1000 : (old != null ? old.endMillis() : 0);
        this.timers.put(name, new EventTimer(name, end, keepCoords, now));
    }

    // ------------------------------------------------------------------ аукцион

    private static final Pattern PRICE = Pattern.compile("(?:цена|стоимость|price|\\$|монет|руб)[^0-9]{0,12}([0-9][0-9 .,_']*[0-9]|[0-9])\\s*([kкmм])?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRICE_AFTER = Pattern.compile("([0-9][0-9 .,_']*[0-9]|[0-9])\\s*([kкmм])?\\s*(?:\\$|монет|руб)", Pattern.CASE_INSENSITIVE);

    /** Цена лота из описания предмета или -1. */
    public static double priceOf(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            return -1;
        }
        for (Component line : lore.lines()) {
            String s = line.getString();
            Matcher m = PRICE.matcher(s);
            if (!m.find()) {
                m = PRICE_AFTER.matcher(s);
                if (!m.find()) {
                    continue;
                }
            }
            String digits = m.group(1).replaceAll("[ _']", "");
            // "1.500.000" и "1,500,000" - разделители тысяч; "1.5к" - дробь
            if (m.group(2) == null) {
                digits = digits.replaceAll("[.,]", "");
            } else {
                digits = digits.replace(',', '.');
            }
            try {
                double v = Double.parseDouble(digits);
                if (m.group(2) != null) {
                    char k = Character.toLowerCase(m.group(2).charAt(0));
                    v *= (k == 'k' || k == 'к') ? 1_000 : 1_000_000;
                }
                return v;
            } catch (NumberFormatException ignored) {
                // не число - смотрим дальше
            }
        }
        return -1;
    }

    private boolean inAuction() {
        Screen screen = Minecraft.getInstance().screen;
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        return firstMatch(screen.getTitle().getString().toLowerCase(Locale.ROOT), this.auctionWords.get()) != null;
    }

    private void onTooltip(ItemStack stack, List<Component> lines) {
        if (!this.isEnabled() || !this.auction.get() || stack.getCount() <= 1 || !this.inAuction()) {
            return;
        }
        double price = priceOf(stack);
        if (price <= 0) {
            return;
        }
        lines.add(Component.literal(tr("Per piece") + ": " + formatPrice(price / stack.getCount()))
                .withStyle(ChatFormatting.GREEN));
    }

    private static String formatPrice(double v) {
        if (v >= 100) {
            return String.format(Locale.ROOT, "%,.0f", v).replace(',', ' ');
        }
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** Слоты с самым дешёвым лотом своего предмета на текущей странице (для рамки). */
    public static List<Slot> cheapestSlots(AbstractContainerScreen<?> screen) {
        FunTimeHelperModule m = INSTANCE;
        List<Slot> out = new ArrayList<>();
        if (m == null || !m.isEnabled() || !m.auction.get() || !m.inAuction()) {
            return out;
        }
        Map<String, Slot> best = new HashMap<>();
        Map<String, Double> bestPrice = new HashMap<>();
        Map<String, Integer> count = new HashMap<>();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == Minecraft.getInstance().player.getInventory()) {
                continue; // свой инвентарь внизу не считаем
            }
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            double price = priceOf(stack);
            if (price <= 0) {
                continue;
            }
            String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())
                    + "|" + stack.getHoverName().getString();
            double each = price / stack.getCount();
            count.merge(key, 1, Integer::sum);
            Double was = bestPrice.get(key);
            if (was == null || each < was) {
                bestPrice.put(key, each);
                best.put(key, slot);
            }
        }
        for (Map.Entry<String, Slot> e : best.entrySet()) {
            if (count.getOrDefault(e.getKey(), 0) > 1) {
                out.add(e.getValue()); // рамка имеет смысл, только если есть с чем сравнить
            }
        }
        return out;
    }

    public static int cheapColor() {
        FunTimeHelperModule m = INSTANCE;
        return m == null ? 0xFF5AE678 : m.cheapColor.argb() | 0xFF000000;
    }

    // ------------------------------------------------------------------ панель

    @Override
    public void collectLines(List<String> out) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Cooldown c : this.active.values()) {
            float left = (c.duration() - (this.clientTicks - c.startTick()) - partial) / 20f;
            if (left <= 0) {
                continue;
            }
            out.add(withItem(c.icon(), shortName(c.name()) + ": " + String.format(Locale.ROOT, "%.1f ", left) + (ru() ? "с" : "s")));
        }
        long now = System.currentTimeMillis();
        Iterator<EventTimer> it = this.timers.values().iterator();
        while (it.hasNext()) {
            EventTimer t = it.next();
            String when;
            if (t.endMillis() > 0) {
                long s = (t.endMillis() - now) / 1000;
                when = s > 0 ? String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60) : (ru() ? "идёт" : "now");
            } else {
                when = (ru() ? "объявлен" : "announced");
            }
            String where = t.coords() == null ? "" : "  " + t.coords();
            out.add(withItem(Items.BELL, t.name() + ": " + when + where));
        }
    }

    private static String shortName(String name) {
        return name.length() > 22 ? name.substring(0, 21) + "…" : name;
    }

    // ------------------------------------------------------------------ общее

    private static boolean ru() {
        return net.developer.chromavisuals.ModConfig.descriptionsRussian;
    }

    private static String tr(String english) {
        return net.developer.chromavisuals.Translations.ui(english);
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

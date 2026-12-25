package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Считает, сколько тотемов «прожали» игроки рядом (анимацию тотема видят все). */
public class TotemCounterModule extends AssistModule {

    public static TotemCounterModule INSTANCE;

    private final BooleanSetting chat = register(new BooleanSetting("Chat Message", "Write a line in chat when someone pops a totem", true));
    private final BooleanSetting self = register(new BooleanSetting("Count Mine", "Also count your own totems", true));

    private final Map<String, Integer> pops = new LinkedHashMap<>();
    private Object world;

    public TotemCounterModule() {
        super("Totem Counter", "Totems popped by nearby players", Category.PVP, false);
        INSTANCE = this;
        this.panel.setIndex(0);
    }

    public static void onPop(Entity entity) {
        TotemCounterModule m = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || !(entity instanceof Player player)) {
            return;
        }
        if (mc.level == null || player.level() != mc.level) return;
        if (player == mc.player && !m.self.get()) {
            return;
        }
        // считаем только тех, кого видно: про игрока за стеной или невидимку мод не подсказывает
        if (player != mc.player && !net.developer.chromavisuals.client.LegitVisibility.canSee(player)) {
            return;
        }
        m.syncWorld(mc);
        String name = player.getName().getString();
        int count = m.pops.merge(name, 1, Integer::sum);
        m.pops.remove(name);
        m.pops.put(name, count); // последний - в конец списка
        if (m.chat.get() && mc.gui != null) {
            mc.gui.getChat().addClientSystemMessage(Component.literal("[Totem] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(name).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" popped " + count + (count == 1 ? " totem" : " totems")).withStyle(ChatFormatting.GRAY)));
        }
    }

    private void syncWorld(Minecraft mc) {
        if (mc.level != this.world) {
            this.world = mc.level;
            this.pops.clear();
        }
    }

    @Override protected void onDisable() {
        this.world = null;
        this.pops.clear();
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        syncWorld(mc);
        // Погибший игрок начинает счёт заново
        if (mc.level != null) {
            for (Player p : mc.level.players()) {
                if (p.isDeadOrDying()) {
                    this.pops.remove(p.getName().getString());
                }
            }
        }
    }

    @Override
    public void collectLines(List<String> out) {
        syncWorld(Minecraft.getInstance());
        if (this.pops.isEmpty()) {
            out.add("Totems: -");
            return;
        }
        List<String> names = new ArrayList<>(this.pops.keySet());
        for (int i = Math.max(0, names.size() - 4); i < names.size(); i++) {
            String n = names.get(i);
            out.add(n + ": " + this.pops.get(n));
        }
    }
}

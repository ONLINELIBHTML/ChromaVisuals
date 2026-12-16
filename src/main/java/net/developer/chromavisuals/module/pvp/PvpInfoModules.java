package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.module.assist.AssistModule;

import java.util.Locale;

/** Строки для панели HUD с вашими боевыми показателями. */
public final class PvpInfoModules {

    private PvpInfoModules() {
    }

    public static final class ComboCounterModule extends AssistModule {
        public ComboCounterModule() {
            super("Combo Counter", "How many hits in a row you landed without getting hit", Category.PVP, false);
            this.panel.setIndex(0);
        }

        @Override
        public String line() {
            int combo = CombatTracker.combo();
            return combo < 2 ? "Combo: -" : "Combo: " + combo + "x";
        }
    }

    public static final class ReachDisplayModule extends AssistModule {
        private final NumberSetting keep = register(new NumberSetting("Show For", "How long the last value stays visible", 1, 10, 1, 3, " s"));

        public ReachDisplayModule() {
            super("Reach Display", "Distance of your last hit, in blocks", Category.PVP, false);
            this.panel.setIndex(0);
        }

        @Override
        public String line() {
            double reach = CombatTracker.lastReach();
            if (reach < 0 || System.currentTimeMillis() - CombatTracker.lastReachAt() > this.keep.get() * 1000) {
                return "Reach: -";
            }
            return String.format(Locale.ROOT, "Reach: %.2f bl.", reach);
        }
    }
}

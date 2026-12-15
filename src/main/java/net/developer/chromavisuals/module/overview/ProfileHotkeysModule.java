package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ProfileChoiceSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.gui.ConfigsScreen;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Профили по клавише: до 4 сохранённых профилей настроек (Settings → Configs),
 * каждый переключается своей клавишей прямо в игре - например "PvP" и "Строительство".
 */
public class ProfileHotkeysModule extends Module {

    private static final int SLOTS = 4;

    private final ProfileChoiceSetting[] profiles = new ProfileChoiceSetting[SLOTS];
    private final KeybindSetting[] keys = new KeybindSetting[SLOTS];
    private int refreshTicks;

    public ProfileHotkeysModule() {
        super("Profile Hotkeys", "Switch between saved config profiles with a key, e.g. PvP and Building",
                Category.WORLD, false);
        for (int i = 0; i < SLOTS; i++) {
            this.profiles[i] = register(new ProfileChoiceSetting("Profile " + (i + 1),
                    "Saved profile (create them in Settings → Configs)"));
            this.keys[i] = register(new KeybindSetting("Key " + (i + 1), KeybindSetting.NONE));
            this.profiles[i].refresh();
        }
    }

    @Override
    public void onTick() {
        if (++this.refreshTicks >= 100) {
            this.refreshTicks = 0;
            for (ProfileChoiceSetting p : this.profiles) {
                p.refresh();
            }
        }

        for (int i = 0; i < SLOTS; i++) {
            if (this.keys[i].isBound() && ActionKey.pressed(this.keys[i])) {
                String name = this.profiles[i].profile();
                if (name == null) {
                    continue;
                }
                String error = ConfigsScreen.loadProfile(ConfigsScreen.profilesDir().resolve(name + ".json"));
                NotificationsModule.push(error == null ? "Profile loaded" : "Profile error",
                        error == null ? name : error, error == null ? 0xFF3DD68C : 0xFFE5484D, new ItemStack(Items.WRITABLE_BOOK));
                // загрузка профиля могла выключить этот модуль - тогда клавиши тоже перестанут работать
                return;
            }
        }
    }
}

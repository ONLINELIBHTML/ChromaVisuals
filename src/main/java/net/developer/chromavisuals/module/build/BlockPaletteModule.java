package net.developer.chromavisuals.module.build;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.gui.BlockPaletteScreen;
import net.minecraft.client.Minecraft;

public class BlockPaletteModule extends Module {
    private final KeybindSetting openKey = register(new KeybindSetting("Open Key", 75));
    private final NumberSetting count = register(
        new NumberSetting("Result Count", "How many similar blocks to show", 8.0F, 64.0F, 4.0F, 32.0F, "")
    );
    private final NumberSetting steps = register(
        new NumberSetting("Gradient Steps", "How many blocks in a gradient, ends included", 3.0F, 12.0F, 1.0F, 7.0F, "")
    );
    private final BooleanSetting onlyFull = register(
        new BooleanSetting("Only Full Blocks", "Hide stairs, slabs, plants, glass and other non-cubes", true)
    );

    public BlockPaletteModule() {
        super("Block Palette", "Blocks of one color and gradients", Category.BUILD, false);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (ActionKey.pressed(this.openKey) && mc.screen == null && mc.player != null) {
            mc.setScreen(new BlockPaletteScreen(this));
        }
    }

    public int resultCount() {
        return Math.round(this.count.get());
    }

    public int gradientSteps() {
        return Math.round(this.steps.get());
    }

    public boolean onlyFullDefault() {
        return this.onlyFull.get();
    }
}

package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.GlowFx;

/** Общий вид эффектов мода: светящиеся фигуры, как у Trails, вместо обычных частиц. */
public class GlowEffectsModule extends Module {

    private final ModeSetting shape = register(new ModeSetting("Shape", "What the glowing bits look like",
            new String[]{"Squares", "Diamonds", "Soft Glow", "Starlight", "Comets"}, 3));
    private final NumberSetting size = register(new NumberSetting("Size", "Size of the glowing bits", 0.5f, 2.5f, 0.1f, 1f, "x"));
    private final NumberSetting brightness = register(new NumberSetting("Brightness", "How bright they glow", 0.2f, 1f, 0.05f, 0.9f, ""));

    public GlowEffectsModule() {
        super("Glow Effects", "All mod effects glow like Trails", Category.EFFECTS, true);
        GlowFx.init();
    }

    @Override
    protected void onEnable() {
        this.sync();
    }

    @Override
    protected void onDisable() {
        GlowFx.enabled = false;
        GlowFx.clear();
    }

    @Override
    public void onTick() {
        this.sync();
    }

    private void sync() {
        GlowFx.enabled = true;
        GlowFx.shape = this.shape.index();
        GlowFx.sizeScale = this.size.get();
        GlowFx.brightness = this.brightness.get();
    }
}

package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class DimensionModule extends AssistModule {

    public DimensionModule() {
        super("Dimension", "Shows the current dimension", false);
    }

    @Override
    public String line() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }

        String path = level.dimension().identifier().getPath();

        String display = switch (path) {
            case "overworld" -> "Overworld";
            case "the_nether" -> "Nether";
            case "the_end" -> "End";
            default -> path;
        };

        return "Dimension: " + display;
    }
}

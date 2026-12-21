package net.developer.chromavisuals.modrinth;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Включает скачанный ресурспак или шейдер сразу, без перезапуска игры.
 * Всё только в потоке игры.
 */
public final class PackApplier {

    private PackApplier() {
    }

    /** Ставит ресурспак верхним (главнее остальных) и перезагружает ресурсы. */
    public static boolean enableResourcePack(String fileName) {
        Minecraft mc = Minecraft.getInstance();
        PackRepository repo = mc.getResourcePackRepository();
        repo.reload();
        String id = "file/" + fileName;
        if (!repo.isAvailable(id)) {
            return false;
        }
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        selected.remove(id);
        selected.add(id);
        repo.setSelected(selected);
        mc.options.updateResourcePacks(repo);
        return true;
    }

    /** Есть ли Iris: шейдеры работают только с ним. */
    public static boolean irisLoaded() {
        return FabricLoader.getInstance().isModLoaded("iris");
    }

    /**
     * Выбирает шейдер в Iris и включает его. Через отражение, потому что Iris - необязательный мод.
     * false - Iris нет или его устройство поменялось: тогда шейдер выбирают в меню Iris.
     */
    public static boolean enableShader(String fileName) {
        if (!irisLoaded()) {
            return false;
        }
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Object config = iris.getMethod("getIrisConfig").invoke(null);
            config.getClass().getMethod("setShaderPackName", String.class).invoke(config, fileName);
            Method enabled = config.getClass().getMethod("setShadersEnabled", boolean.class);
            enabled.invoke(config, true);
            config.getClass().getMethod("save").invoke(config);
            iris.getMethod("reload").invoke(null);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("chromavisuals").warn("Could not switch the shader in Iris", e);
            return false;
        }
    }
}

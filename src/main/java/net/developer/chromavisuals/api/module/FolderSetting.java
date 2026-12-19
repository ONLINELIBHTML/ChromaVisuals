package net.developer.chromavisuals.api.module;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

/** Папка для сохранения файлов функции. Пусто - папка по умолчанию. */
public class FolderSetting extends TextSetting {

    private final Supplier<Path> fallback;

    public FolderSetting(String name, String description, Supplier<Path> fallback) {
        super(name, description, "", "", 1024);
        this.fallback = fallback;
    }

    public Path defaultFolder() {
        return this.fallback.get();
    }

    /** Папка, куда сохранять сейчас; создаётся при необходимости. */
    public Path folder() {
        Path p = this.defaultFolder();
        String v = this.get().strip().replace("\"", "");
        if (!v.isEmpty()) {
            try {
                p = Path.of(v);
            } catch (RuntimeException ignored) {
                // кривой путь: остаётся папка по умолчанию
            }
        }
        try {
            Files.createDirectories(p);
        } catch (Exception ignored) {
            p = this.defaultFolder();
        }
        return p;
    }
}

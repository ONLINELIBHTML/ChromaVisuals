package net.developer.chromavisuals.api.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Одна карточка в меню вместо нескольких похожих функций. Части остаются обычными
 * функциями (свои настройки, клавиши, конфиг), но в меню показываются только
 * на странице группы. Главный переключатель группы выключает все части и
 * запоминает, какие были включены, а при включении возвращает их.
 */
public final class ModuleGroup extends Module {

    private final List<Module> parts = new ArrayList<>();
    private final TextSetting remembered;
    private boolean syncing;

    ModuleGroup(String name, String description, Category category) {
        super(name, description, category, false);
        this.remembered = this.register(new TextSetting("Parts On", "", "", "", 4000));
        this.remembered.setVisible(false);
    }

    void addPart(Module part) {
        this.parts.add(part);
        part.setGroup(this);
    }

    public List<Module> parts() {
        return Collections.unmodifiableList(this.parts);
    }

    /** Сколько частей сейчас включено. */
    public int enabledParts() {
        int n = 0;
        for (Module part : this.parts) {
            if (part.isEnabled()) {
                n++;
            }
        }
        return n;
    }

    /** Переключатель группы следует за частями: включена, если включена хоть одна часть. */
    void sync() {
        boolean any = this.enabledParts() > 0;
        if (any != this.isEnabled()) {
            this.syncing = true;
            try {
                this.setEnabled(any);
            } finally {
                this.syncing = false;
            }
        }
    }

    @Override
    protected void onEnable() {
        if (this.syncing || this.enabledParts() > 0) {
            return;
        }
        boolean any = false;
        for (String name : this.remembered.get().split("\n")) {
            for (Module part : this.parts) {
                if (part.name().equals(name)) {
                    part.setEnabled(true);
                    any = true;
                }
            }
        }
        if (!any && !this.parts.isEmpty()) {
            this.parts.get(0).setEnabled(true);
        }
    }

    @Override
    protected void onDisable() {
        if (this.syncing) {
            return;
        }
        StringBuilder on = new StringBuilder();
        for (Module part : this.parts) {
            if (part.isEnabled()) {
                if (on.length() > 0) {
                    on.append('\n');
                }
                on.append(part.name());
                part.setEnabled(false);
            }
        }
        if (on.length() > 0) {
            this.remembered.set(on.toString());
        }
    }
}

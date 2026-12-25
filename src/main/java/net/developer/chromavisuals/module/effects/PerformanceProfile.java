package net.developer.chromavisuals.module.effects;

// Порядок сохраняется в профилях игроков как индекс.
enum PerformanceProfile {
    //                чанки, сим., сущ., блоки, частицы %, радиус, частиц мода/тик, фон, неон, Sodium
    BALANCED("Balanced", 12, 8, 128, 96, 90, 48, 64, 30, 2, 0),
    PERFORMANCE("Performance", 8, 6, 80, 48, 70, 32, 32, 20, 1, 1),
    MAXIMUM("Maximum FPS", 5, 5, 48, 32, 35, 20, 12, 10, 0, 2),
    ADAPTIVE("Adaptive", 12, 6, 96, 64, 85, 40, 48, 20, 2, 1),
    POTATO("Potato", 3, 5, 32, 16, 15, 12, 4, 5, 0, 3),
    LAPTOP("Laptop 4 GB", 4, 5, 48, 32, 45, 24, 16, 10, 0, 2);

    final String label;
    final int chunks, simulation, entities, blocks, density, radius, particles, background, detail, sodium;

    PerformanceProfile(String label, int chunks, int simulation, int entities, int blocks, int density,
                       int radius, int particles, int background, int detail, int sodium) {
        this.label = label;
        this.chunks = chunks;
        this.simulation = simulation;
        this.entities = entities;
        this.blocks = blocks;
        this.density = density;
        this.radius = radius;
        this.particles = particles;
        this.background = background;
        this.detail = detail;
        this.sodium = sodium;
    }

    static final class Adaptive {
        int detail = 1;
        private int low, high, wait;

        // Сначала меняем бюджет эффектов. Чанки перестраиваем только при устойчивом отклонении.
        int sample(int fps, int target, int distance, int min, int cap) {
            min = Math.min(min, cap);
            if (wait > 0) wait--;
            low = fps < target * 0.88 ? low + 1 : 0;
            high = fps > target * 1.18 ? high + 1 : 0;
            if (low >= 2 && detail > 0) {
                detail--;
                low = 0;
            } else if (high >= 5 && detail < 2) {
                detail++;
                high = 0;
            } else if (wait == 0 && ((low >= 4 && distance > min) || (high >= 8 && distance < cap))) {
                distance += low >= 4 ? -1 : 1;
                wait = 12;
                low = high = 0;
            }
            return Math.max(min, Math.min(cap, distance));
        }
    }
}

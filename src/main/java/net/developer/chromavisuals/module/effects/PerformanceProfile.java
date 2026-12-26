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

    /** Deliberate caps are not evidence of insufficient GPU/CPU capacity. */
    static int effectiveTarget(int requested, int fpsCap, boolean battery) {
        int target = Math.max(1, requested);
        if (fpsCap > 0) target = Math.min(target, fpsCap);
        return battery ? Math.min(target, 30) : target;
    }

    // Снижаем нагрузку быстро, восстанавливаем по одной ступени после устойчивых замеров.
    static final class Pressure {
        private int level, good;

        void sample(int fps, long used, long max) { sample(fps, used, max, 28); }

        void sample(int fps, long used, long max, int intendedTarget) {
            if (fps <= 0 || max <= 0) { good=0; return; }
            double load=(double)used/max;
            // A deliberately low Adaptive target (e.g. 20 FPS) is not itself
            // pressure. Keep the original limits at and above 28 FPS.
            int healthy = Math.max(1, Math.min(28, intendedTarget));
            double critical = healthy * (16.0 / 28.0);
            double strained = healthy * (24.0 / 28.0);
            if (fps<critical || load>0.94) { level=2; good=0; }
            else if (fps<strained || load>0.86) { level=Math.max(level,1); good=0; }
            else if (fps>=healthy && load<0.78) {
                if (++good>=5) { level=Math.max(0,level-1); good=0; }
            } else good=0;
        }

        // An interruption breaks the run of healthy samples, not the current safety level.
        void interrupt() { good=0; }
        int stage() { return level; }

        int cap(int count) { return Math.max(1,count>>level); }
        int detail(int requested) { return Math.min(requested,2-level); }
    }

    static final class Adaptive {
        int detail = 1;
        private int low, high, steady, wait, retry;

        // Time spent paused or outside a world is not evidence of spare capacity.
        void interrupt() { low=high=steady=0; }

        // Сначала меняем бюджет эффектов. Чанки перестраиваем только при устойчивом отклонении.
        int sample(int fps, int target, int distance, int min, int cap) {
            min = Math.min(min, cap);
            if (fps <= 0 || target <= 0) {
                interrupt();
                return Math.max(min, Math.min(cap, distance));
            }
            if (wait > 0) wait--;
            if (retry > 0) retry--;
            low = fps < target * 0.88 ? Math.min(4, low + 1) : 0;
            high = fps > target * 1.18 ? Math.min(8, high + 1) : 0;
            // VSync / intentional FPS caps may make 118% of target unattainable.
            // Recover visual detail cautiously at a stable target; only restore
            // chunks when there is actual measured headroom.
            steady = fps >= target * 0.98 ? Math.min(8, steady + 1) : 0;
            if (low >= 2 && detail > 0) {
                detail--;
                if (retry > 0) retry=24; // avoid repeated near-target quality oscillation
                low = steady = 0;
            } else if (detail < 2 && (high >= 5 || (steady >= 8 && retry == 0))) {
                detail++;
                retry = 12;
                high = steady = 0;
            } else if (wait == 0 && ((low >= 4 && distance > min) || (high >= 8 && distance < cap))) {
                distance += low >= 4 ? -1 : 1;
                wait = 12;
                low = high = steady = 0;
            }
            return Math.max(min, Math.min(cap, distance));
        }
    }
}

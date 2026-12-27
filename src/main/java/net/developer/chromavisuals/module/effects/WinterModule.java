package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Зима: падает снег, на открытой земле вокруг игрока постепенно проступает снежный покров
 * (сначала совершенно прозрачный, потом всё плотнее), а при ходьбе остаются следы в форме
 * подошвы, которые долго держатся и медленно тают.
 *
 * Покров и следы - это не блоки, а плоские полупрозрачные слои, которые рисует
 * {@link WinterRenderer}. Поэтому сервер ничего о них не знает: нет рассинхронизации,
 * правый клик по "снегу" ничего не ломает, а прозрачность можно менять плавно.
 */
public class WinterModule extends Module {

    public static WinterModule INSTANCE;

    private static final int MAX_PATCHES = 5000;
    private static final int MAX_PRINTS = 700;

    private final BooleanSetting snowfall = register(new BooleanSetting("Snowfall", "Snowflakes falling around you", true));
    private final NumberSetting snowDensity = register(new NumberSetting(
            "Snowfall Density", "How many snowflakes appear per tick", 1, 20, 1, 6, ""));
    private final BooleanSetting groundSnow = register(new BooleanSetting(
            "Ground Snow", "A snow cover that fades in on open ground around you", true));
    private final NumberSetting snowRadius = register(new NumberSetting(
            "Snow Radius", "How far from you the snow cover appears", 4, 32, 1, 16, " bl."));
    private final NumberSetting snowSpeed = register(new NumberSetting(
            "Snow Speed", "How many new snow patches start appearing each tick", 1, 40, 1, 12, ""));
    private final NumberSetting buildUp = register(new NumberSetting(
            "Accumulation Time", "Seconds for a patch to go from fully transparent to full snow", 2, 90, 1, 25, " s"));
    private final BooleanSetting footprints = register(new BooleanSetting(
            "Footprints", "Walking leaves footprints shaped like a shoe sole in the snow", true));
    private final BooleanSetting otherFootprints = register(new BooleanSetting(
            "Footprints of Others", "Other players leave footprints too", true));
    private final NumberSetting lifetime = register(new NumberSetting(
            "Footprint Lifetime", "How many seconds a footprint lasts before it has melted away", 20, 900, 10, 240, " s"));
    private final NumberSetting printSize = register(new NumberSetting(
            "Footprint Size", "Size multiplier of the footprints", 0.5f, 2.0f, 0.1f, 1.0f, "x"));

    /** Участок снега: клетка воздуха над землёй, где лежит покров. */
    public static final class Patch {
        public final int x;
        public final int y;
        public final int z;
        /** Высота поверхности земли под покровом (мировая координата Y). */
        public final float top;
        public final int born;
        public final int variant;
        public int light = 0xF000F0;
        int lightTick;

        Patch(int x, int y, int z, float top, int born, int variant) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.top = top;
            this.born = born;
            this.variant = variant;
        }
    }

    /** Один след подошвы. */
    public static final class Print {
        public final double x;
        public final double y;
        public final double z;
        public final float yaw;
        public final boolean left;
        public final int born;
        public final int life;
        final long patchKey;
        public int light = 0xF000F0;

        Print(double x, double y, double z, float yaw, boolean left, int born, int life, long patchKey) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.left = left;
            this.born = born;
            this.life = life;
            this.patchKey = patchKey;
        }
    }

    private final Random random = new Random();
    private final Map<Long, Patch> patches = new HashMap<>();
    private final ArrayList<Patch> patchList = new ArrayList<>();
    private int validateCursor;
    private final Deque<Print> prints = new ArrayDeque<>();
    private final Map<UUID, Vec3> lastPrint = new HashMap<>();
    private final Map<UUID, Boolean> leftFoot = new HashMap<>();
    private final Set<UUID> printOwners = new HashSet<>();
    private ClientLevel trackedLevel;
    private int ticks;

    public WinterModule() {
        super("Winter", "Snowfall, snow cover and footprints",
                Category.EFFECTS, false);
        INSTANCE = this;
        // Normal module ticks are skipped on the title screen. Drop snow/footprint
        // history and the previous ClientLevel there, while keeping Winter enabled.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if ((mc.level == null || mc.player == null) && trackedLevel != null) resetScene();
        });
    }

    @Override
    protected void onDisable() { resetScene(); }

    private void resetScene() {
        this.clear();
        trackedLevel = null;
    }

    private void clear() {
        this.patches.clear();
        this.patchList.clear();
        this.validateCursor = 0;
        this.prints.clear();
        this.lastPrint.clear();
        this.leftFoot.clear();
        this.printOwners.clear();
    }

    public boolean tracks(ClientLevel level) { return level != null && level == trackedLevel; }

    // ---- данные для рендерера ----

    public int currentTick() {
        return this.ticks;
    }

    public Iterable<Patch> patches() {
        return this.patchList;
    }

    public Iterable<Print> prints() {
        return this.prints;
    }

    public float printScale() {
        return this.printSize.get();
    }

    /** Плотность покрова от 0 (прозрачно) до 1 (полный снег) с плавным началом и концом. */
    public float depth(Patch patch) {
        float t = (this.ticks - patch.born) / Math.max(1f, this.buildUp.get() * 20f);
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    // ---- хранилище участков ----

    private static long keyOf(Patch patch) {
        return new BlockPos(patch.x, patch.y, patch.z).asLong();
    }

    private void addPatch(Patch patch) {
        if (this.patchList.size() >= MAX_PATCHES) {
            this.removePatchAt(this.random.nextInt(this.patchList.size()));
        }

        this.patches.put(keyOf(patch), patch);
        this.patchList.add(patch);
    }

    private void removePatchAt(int index) {
        Patch removed = this.patchList.get(index);
        this.patches.remove(keyOf(removed));

        int last = this.patchList.size() - 1;
        this.patchList.set(index, this.patchList.get(last));
        this.patchList.remove(last);
    }

    // ---- логика ----

    private static boolean canHoldSnow(ClientLevel level, BlockPos above) {
        if (!level.hasChunkAt(above) || !level.getBlockState(above).isAir() || !level.canSeeSky(above)) {
            return false;
        }

        BlockPos ground = above.below();
        BlockState state = level.getBlockState(ground);
        return state.getFluidState().isEmpty() && state.isFaceSturdy(level, ground, Direction.UP);
    }

    private static float surfaceTop(ClientLevel level, BlockPos above) {
        BlockPos ground = above.below();
        double max = level.getBlockState(ground).getCollisionShape(level, ground).max(Direction.Axis.Y);
        return (float) (ground.getY() + (Double.isInfinite(max) ? 1.0 : max));
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player self = mc.player;

        if (level == null || self == null) {
            if (trackedLevel != null) resetScene();
            return;
        }

        if (level != this.trackedLevel) {
            this.clear();
            this.trackedLevel = level;
        }

        this.ticks++;

        float scale = 1.0f; // своя плотность функции, Optimization её не урезает

        if (this.snowfall.get()) {
            this.spawnSnowfall(level, self, scale);
        }

        if (this.groundSnow.get()) {
            this.growCover(level, self, scale);
            this.validateSome(level);
        } else if (!this.patchList.isEmpty()) {
            // покров выключили в настройках - убираем его сразу
            this.patches.clear();
            this.patchList.clear();
            this.prints.clear();
            this.validateCursor = 0;
        }
        if (this.footprints.get() && this.groundSnow.get()) {
            this.leaveFootprints(level, self);
        } else {
            prints.clear(); lastPrint.clear(); leftFoot.clear(); printOwners.clear();
        }

        this.expirePrints(level);
    }

    private void spawnSnowfall(ClientLevel level, Player self, float scale) {
        int count = Math.max(1, Math.round(this.snowDensity.get() * scale));

        for (int i = 0; i < count; i++) {
            // не ближе 2.5 блоков к игроку: иначе снежинки пролетают прямо у камеры огромными пятнами
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double dist = 2.5 + Math.sqrt(this.random.nextDouble()) * 10.5;
            double x = self.getX() + Math.cos(angle) * dist;
            double z = self.getZ() + Math.sin(angle) * dist;
            double y = self.getY() + 2.0 + this.random.nextDouble() * 8.0;

            ModParticles.spawn(ParticleTypes.SNOWFLAKE, x, y, z,
                    (this.random.nextDouble() - 0.5) * 0.02, -0.08 - this.random.nextDouble() * 0.04,
                    (this.random.nextDouble() - 0.5) * 0.02);
        }
    }

    private void growCover(ClientLevel level, Player self, float scale) {
        int radius = Math.round(this.snowRadius.get());
        int budget = Math.max(1, Math.round(this.snowSpeed.get() * scale));
        int px = self.blockPosition().getX();
        int pz = self.blockPosition().getZ();

        for (int i = 0; i < budget; i++) {
            int dx = this.random.nextInt(radius * 2 + 1) - radius;
            int dz = this.random.nextInt(radius * 2 + 1) - radius;

            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }

            int x = px + dx;
            int z = pz + dz;

            if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                continue;
            }

            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            BlockPos above = new BlockPos(x, y, z);
            long key = above.asLong();

            if (this.patches.containsKey(key) || !canHoldSnow(level, above)) {
                continue;
            }

            Patch patch = new Patch(x, y, z, surfaceTop(level, above), this.ticks, this.random.nextInt(4));
            patch.light = lightAt(level, above);
            patch.lightTick = this.ticks;
            this.addPatch(patch);
        }
    }

    /*
     * По кругу проверяет участки: если землю убрали или над ней построили блок - участок удаляется,
     * иначе время от времени обновляется его освещение. Проверка идёт порциями, чтобы не нагружать тик.
     */
    /**
     * Свет над землёй. Если чанк ещё не освещён, игра отдаёт 0 даже под открытым небом,
     * и снег навсегда становился чёрным. Под небом свет неба не может быть нулевым - берём полный.
     */
    private static int lightAt(ClientLevel level, BlockPos above) {
        int light = LevelRenderer.getLightCoords(level, above);
        if (((light >> 20) & 0xF) == 0) {
            light |= 0xF00000;
        }
        return light;
    }

    private void validateSome(ClientLevel level) {
        int checks = 64;
        Player self = Minecraft.getInstance().player;
        int keep = Math.round(this.snowRadius.get()) + 6;
        long keepSq = (long) keep * keep;

        while (checks-- > 0 && !this.patchList.isEmpty()) {
            if (this.validateCursor >= this.patchList.size()) {
                this.validateCursor = 0;
            }

            Patch patch = this.patchList.get(this.validateCursor);
            BlockPos above = new BlockPos(patch.x, patch.y, patch.z);

            long ddx = self == null ? 0 : patch.x - self.getBlockX();
            long ddz = self == null ? 0 : patch.z - self.getBlockZ();
            // далёкий снег убираем: раньше он копился и оставался до перезапуска
            if (ddx * ddx + ddz * ddz > keepSq || !canHoldSnow(level, above)
                    || Math.abs(surfaceTop(level, above) - patch.top) > 0.01f) {
                this.removePatchAt(this.validateCursor); // на этом месте теперь другой участок - курсор не двигаем
                continue;
            }

            if (this.ticks - patch.lightTick > 40) {
                patch.light = lightAt(level, above);
                patch.lightTick = this.ticks;
            }

            this.validateCursor++;
        }
    }

    private void leaveFootprints(ClientLevel level, Player self) {
        printOwners.clear();
        float range = snowRadius.get() + 6;
        for (Player player : level.players()) {
            if (player != self && (!this.otherFootprints.get() || player.distanceToSqr(self) > range * range
                    || !net.developer.chromavisuals.client.LegitVisibility.canSee(player))) {
                continue;
            }

            // следы невидимки выдавали бы, где он стоит
            if (!player.onGround() || player.isSpectator() || player.isInWater() || player.isInvisibleTo(self)) {
                continue;
            }

            UUID id = player.getUUID();
            printOwners.add(id);
            Vec3 now = player.position();
            Vec3 last = this.lastPrint.get(id);

            if (last == null || now.distanceToSqr(last) > 36) {
                this.lastPrint.put(id, now);
                this.leftFoot.remove(id);
                continue;
            }

            double dx = now.x - last.x;
            double dz = now.z - last.z;

            if (dx * dx + dz * dz < 0.5) {
                continue; // шаг ещё не сделан
            }

            this.lastPrint.put(id, now);
            boolean left = !this.leftFoot.getOrDefault(id, false);
            this.leftFoot.put(id, left);

            double yaw = Math.toRadians(player.getYRot());
            double side = left ? -0.14 : 0.14;
            double fx = now.x - Math.cos(yaw) * side;
            double fz = now.z - Math.sin(yaw) * side;
            BlockPos feetCell = BlockPos.containing(fx, now.y + 0.01, fz);
            Patch patch = this.patches.get(feetCell.asLong());

            // След остаётся только там, где снег уже достаточно плотный
            if (patch == null || this.depth(patch) < 0.35f) {
                continue;
            }

            Print print = new Print(fx, patch.top, fz, player.getYRot(), left, this.ticks,
                    Math.round(this.lifetime.get() * 20f), keyOf(patch));
            print.light = patch.light;
            this.prints.addLast(print);

            if (this.prints.size() > MAX_PRINTS) {
                this.prints.removeFirst();
            }

            for (int i = 0; i < 2; i++) {
                ModParticles.spawn(ParticleTypes.SNOWFLAKE, fx, patch.top + 0.05, fz,
                        (this.random.nextDouble() - 0.5) * 0.04, 0.02, (this.random.nextDouble() - 0.5) * 0.04);
            }
        }
        lastPrint.keySet().retainAll(printOwners);
        leftFoot.keySet().retainAll(printOwners);
    }

    private void expirePrints(ClientLevel level) {
        // Lifetimes can change between prints; an expired later print must not wait behind an older one.
        prints.removeIf(print -> ticks - print.born >= print.life || !patches.containsKey(print.patchKey));
    }
}

package net.developer.chromavisuals.module.pvp;

import com.mojang.authlib.GameProfile;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.developer.chromavisuals.module.pvp.dummy.DummyServerPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Манекен для тренировки и проверки визуалов.
 * В одиночной игре (и в своём мире, открытом для LAN) это настоящий игрок на встроенном
 * сервере ({@link DummyServerPlayer}): всё по нему работает как в ванилле.
 * На чужих серверах игрока не создать, там манекен живёт только у вас в клиенте и
 * считает удары, отбрасывание, толчки и взрывы по ванильным формулам сам.
 */
public class FakePlayerModule extends Module {

    private static final int FAKE_ID = -424242;
    private static final String[] ARMOR = {"None", "Leather", "Chainmail", "Iron", "Golden", "Diamond", "Netherite"};
    private static final Item[][] ARMOR_ITEMS = {
            {},
            {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
            {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
            {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            {Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS},
            {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS},
            {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS},
    };
    private static final Item[] SWORDS = {Items.WOODEN_SWORD, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD,
            Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD};
    private static final Item[] AXES = {Items.WOODEN_AXE, Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE,
            Items.GOLDEN_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE};
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static FakePlayerModule instance;

    private final TextSetting name = register(new TextSetting(
            "Name", "Name above the dummy", "Dummy", "name", 16));
    private final BooleanSetting copySkin = register(new BooleanSetting(
            "Copy My Skin", "The dummy uses your skin instead of the default one", true));
    private final ModeSetting armor = register(new ModeSetting(
            "Armor", "Armor set the dummy wears", ARMOR, 5));
    private final BooleanSetting enchanted = register(new BooleanSetting(
            "Protection IV", "Armor has Protection IV, damage is reduced like on a real PvP set", true));
    private final ModeSetting mainHand = register(new ModeSetting(
            "Main Hand", "What the dummy holds. The sword and axe match the armor tier",
            new String[]{"Empty", "Sword", "Axe", "Totem", "Golden Apple", "Shield"}, 1));
    private final BooleanSetting offhandTotem = register(new BooleanSetting(
            "Totem In Offhand", "Hold a totem in the offhand while totems are left", true));
    private final NumberSetting totems = register(new NumberSetting(
            "Totems", "How many totems the dummy has. Each one saves it from death once", 0, 64, 1, 5, ""));
    private final BooleanSetting infiniteTotems = register(new BooleanSetting(
            "Infinite Totems", "Totems never run out", false));
    private final NumberSetting maxHealth = register(new NumberSetting(
            "Max Health", "Health of the dummy (20 = 10 hearts)", 2, 100, 1, 20, " HP"));
    private final ModeSetting regen = register(new ModeSetting(
            "Regeneration", "How fast the dummy heals", new String[]{"Off", "Slow", "Normal", "Fast"}, 2));
    private final BooleanSetting knockback = register(new BooleanSetting(
            "Knockback", "Hits push the dummy back", true));
    private final BooleanSetting returnHome = register(new BooleanSetting(
            "Return To Spot", "After a couple of seconds without hits the dummy walks back to where it stood", true));
    private final BooleanSetting lookAtMe = register(new BooleanSetting(
            "Look At Me", "The dummy turns its head toward you", true));
    private final BooleanSetting respawn = register(new BooleanSetting(
            "Respawn", "Come back with full health a moment after dying", true));
    private final BooleanSetting sounds = register(new BooleanSetting(
            "Sounds", "Hit, crit and totem sounds", true));
    private final KeybindSetting bringKey = register(new KeybindSetting("Bring Key", KeybindSetting.NONE));

    private RemotePlayer fake;
    private Vec3 home = Vec3.ZERO;
    private Vec3 velocity = Vec3.ZERO;
    private int totemsLeft;
    private int sinceHurt = 100;
    private float lastDamage;
    private int deadTicks;
    private int regenTicks;
    private String gearKey = "";
    private static boolean hooked;

    public FakePlayerModule() {
        super("Fake Player", "Training dummy. In single player it is a real player: vanilla knockback, spear, mace, "
                + "wind charges, crystals, you can push it. On servers only you see it", Category.PVP, false);
        instance = this;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clearPendingDummy();
            this.fake = null;
            this.deadForGood = false;
        });
    }

    // ---- настоящий игрок в одиночной игре (поля трогает и поток сервера)
    private volatile DummyServerPlayer serverDummy;
    private volatile UUID serverUuid;
    private volatile boolean spawnPending;
    private volatile long spawnEpoch;
    private volatile boolean deadForGood;
    private volatile int serverTotems;
    private volatile boolean hadTotem;
    private volatile UUID hostUuid;
    private String serverGear = "";
    private int serverRegenTicks;
    private boolean serverMode;

    /** Манекен ли это (клиентский или настоящий из одиночной игры). Для скина. */
    public static boolean isFake(Object entity) {
        if (instance == null) {
            return false;
        }
        if (instance.fake != null && entity == instance.fake) {
            return true;
        }
        UUID id = instance.serverUuid;
        return id != null && entity instanceof Player p && !(entity instanceof DummyServerPlayer) && id.equals(p.getUUID());
    }

    public static boolean copiesSkin() {
        return instance != null && instance.copySkin.get();
    }

    @Override
    protected void onEnable() {
        if (!hooked) {
            hooked = true;
            // Наш обработчик идёт после остальных, так что комбо, хит-маркеры и т.п. удар тоже увидят
            AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
                if (level.isClientSide() && instance.fake != null && entity == instance.fake && instance.isEnabled()) {
                    instance.onHit((LocalPlayer) player);
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.PASS;
            });
        }
        this.totemsLeft = (int) this.totems.get();
    }

    @Override
    protected void onDisable() {
        remove();
        removeServerDummy();
        this.deadForGood = false;
    }

    private synchronized DummyServerPlayer clearPendingDummy() {
        this.spawnEpoch++;
        this.spawnPending = false;
        DummyServerPlayer d = this.serverDummy;
        this.serverDummy = null;
        this.serverUuid = null;
        return d;
    }

    @Override public void onClientStopping() {
        clearPendingDummy();
        this.fake = null;
    }

    private void removeServerDummy() {
        DummyServerPlayer d = clearPendingDummy();
        if (d != null) {
            net.minecraft.server.MinecraftServer server = d.level().getServer();
            if (server != null) {
                server.execute(d::removeFromWorld);
            }
        }
    }

    private void remove() {
        Minecraft mc = Minecraft.getInstance();
        if (this.fake != null && mc.level != null && this.fake.level() == mc.level) {
            mc.level.removeEntity(this.fake.getId(), Entity.RemovalReason.DISCARDED);
        }
        this.fake = null;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (mc.level == null || me == null) {
            clearPendingDummy();
            this.fake = null;
            this.deadForGood = false;
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        this.serverMode = server != null;
        if (server != null) {
            if (this.fake != null) {
                remove();
            }
            tickServerMode(mc, me, server);
            return;
        }
        if (this.serverDummy != null) {
            this.serverDummy = null;
        }
        if (this.fake == null || this.fake.level() != mc.level || this.fake.isRemoved()) {
            // ждём, пока после входа придут позиция игрока и чанки вокруг
            if (me.tickCount < 40 || !mc.level.hasChunkAt(me.blockPosition())) {
                return;
            }
            spawn(mc, me);
            return;
        }
        if (ActionKey.pressed(this.bringKey) && mc.screen == null) {
            this.home = spawnPos(me);
            this.fake.snapTo(this.home.x, this.home.y, this.home.z, me.getYRot() + 180f, 0f);
            this.velocity = Vec3.ZERO;
        }
        RemotePlayer f = this.fake;
        if (!dummyName().equals(f.getGameProfile().name()) || !gearKey().equals(this.gearKey)) {
            // имя хранится в профиле, его не поменять на лету - пересоздаём
            if (!dummyName().equals(f.getGameProfile().name())) {
                Vec3 pos = f.position();
                remove();
                spawn(mc, me);
                this.fake.snapTo(pos.x, pos.y, pos.z, me.getYRot() + 180f, 0f);
                return;
            }
            equip(mc);
        }
        AttributeInstance hp = f.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null && hp.getBaseValue() != this.maxHealth.get()) {
            hp.setBaseValue(this.maxHealth.get());
            f.setHealth(Math.min(f.getHealth(), f.getMaxHealth()));
        }

        this.sinceHurt++;
        if (f.isDeadOrDying()) {
            if (++this.deadTicks > 30 && this.respawn.get()) {
                f.setHealth(f.getMaxHealth());
                f.deathTime = 0;
                f.snapTo(this.home.x, this.home.y, this.home.z, f.getYRot(), 0f);
                this.velocity = Vec3.ZERO;
                this.totemsLeft = (int) this.totems.get();
                equip(mc);
                this.deadTicks = 0;
            }
            return;
        }
        this.deadTicks = 0;

        int every = switch (this.regen.index()) {
            case 1 -> 80;
            case 2 -> 40;
            case 3 -> 10;
            default -> 0;
        };
        if (every > 0 && f.getHealth() < f.getMaxHealth() && this.sinceHurt > 20 && ++this.regenTicks >= every) {
            this.regenTicks = 0;
            f.setHealth(Math.min(f.getMaxHealth(), f.getHealth() + 1f));
        }

        if (this.lookAtMe.get()) {
            double dx = me.getX() - f.getX();
            double dz = me.getZ() - f.getZ();
            double dy = me.getEyeY() - f.getEyeY();
            float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
            float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
            f.setYRot(yaw);
            f.setYHeadRot(yaw);
            f.setYBodyRot(yaw);
            f.setXRot(pitch);
        }

        // толчок телом: как Entity.push в ванилле, когда вы заходите в манекен
        if (me.getBoundingBox().intersects(f.getBoundingBox()) && !me.isSpectator()) {
            double dx = f.getX() - me.getX();
            double dz = f.getZ() - me.getZ();
            double far = Math.max(Math.abs(dx), Math.abs(dz));
            if (far >= 0.01) {
                far = Math.sqrt(far);
                double k = Math.min(1.0, 1.0 / far) * 0.05;
                this.velocity = this.velocity.add(dx / far * k, 0, dz / far * k);
                this.sinceHurt = Math.min(this.sinceHurt, 20);
            }
        }

        // физика как у живой сущности: отлёт, гравитация, трение, столкновения с блоками
        // порядок как в LivingEntity.travel: сдвиг, затем гравитация и трение
        Vec3 v = this.velocity;
        f.move(MoverType.SELF, v);
        double drag = f.onGround() ? 0.6 * 0.91 : 0.91;
        double vy = (f.verticalCollision ? 0 : v.y) - 0.08;
        if (f.onGround() && vy < 0) {
            vy = 0;
        }
        this.velocity = new Vec3(v.x * drag, vy * 0.98, v.z * drag);
        if (f.onGround() && this.velocity.horizontalDistanceSqr() < 1.0E-4) {
            this.velocity = Vec3.ZERO;
        }
        if (this.returnHome.get() && this.sinceHurt > 40 && f.onGround()) {
            Vec3 d = new Vec3(this.home.x - f.getX(), 0, this.home.z - f.getZ());
            double len = d.length();
            if (len > 0.15) {
                f.move(MoverType.SELF, d.scale(Math.min(0.18, len) / len));
            }
        }
        if (f.getY() < mc.level.getMinY() - 10) {
            this.home = spawnPos(me);
            f.snapTo(this.home.x, this.home.y, this.home.z, f.getYRot(), 0f);
            this.velocity = Vec3.ZERO;
        }
    }

    private static Vec3 spawnPos(LocalPlayer me) {
        Vec3 look = Vec3.directionFromRotation(0, me.getYRot());
        return me.position().add(look.x * 3, 0, look.z * 3);
    }

    private String dummyName() {
        return DummyName.normalized(this.name.get());
    }

    private void spawn(Minecraft mc, LocalPlayer me) {
        ClientLevel level = mc.level;
        String n = dummyName();
        UUID id = UUID.nameUUIDFromBytes(("chromavisuals-dummy:" + n).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        RemotePlayer f = new RemotePlayer(level, new GameProfile(id, n));
        f.setId(FAKE_ID);
        this.home = spawnPos(me);
        f.snapTo(this.home.x, this.home.y, this.home.z, me.getYRot() + 180f, 0f);
        f.setYHeadRot(me.getYRot() + 180f);
        f.setYBodyRot(me.getYRot() + 180f);
        AttributeInstance hp = f.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(this.maxHealth.get());
        }
        f.setHealth(f.getMaxHealth());
        this.fake = f;
        this.velocity = Vec3.ZERO;
        this.sinceHurt = 100;
        this.totemsLeft = (int) this.totems.get();
        equip(mc);
        level.addEntity(f);
    }

    private String gearKey() {
        return this.armor.index() + ":" + this.enchanted.get() + ":" + this.mainHand.index() + ":" + this.offhandTotem.get()
                + ":" + (this.infiniteTotems.get() || this.totemsLeft > 0);
    }

    private void equip(Minecraft mc) {
        RemotePlayer f = this.fake;
        if (f == null || mc.level == null) {
            return;
        }
        applyGear(f, mc.level.registryAccess(), this.infiniteTotems.get() || this.totemsLeft > 0);
        this.gearKey = gearKey();
    }

    /** Броня, оружие и тотемы по настройкам (для клиентского и настоящего манекена). */
    private void applyGear(Player f, RegistryAccess registries, boolean hasTotems) {
        int tier = this.armor.index();
        Holder<Enchantment> prot = null;
        try {
            prot = registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        } catch (RuntimeException ignored) {
            // без зачарований
        }
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = tier == 0 ? ItemStack.EMPTY : new ItemStack(ARMOR_ITEMS[tier][i]);
            if (!stack.isEmpty() && this.enchanted.get() && prot != null) {
                stack.enchant(prot, 4);
            }
            f.setItemSlot(SLOTS[i], stack);
        }
        ItemStack main = switch (this.mainHand.index()) {
            case 1 -> new ItemStack(SWORDS[tier]);
            case 2 -> new ItemStack(AXES[tier]);
            case 3 -> hasTotems ? new ItemStack(Items.TOTEM_OF_UNDYING) : ItemStack.EMPTY;
            case 4 -> new ItemStack(Items.GOLDEN_APPLE, 16);
            case 5 -> new ItemStack(Items.SHIELD);
            default -> ItemStack.EMPTY;
        };
        f.setItemSlot(EquipmentSlot.MAINHAND, main);
        f.setItemSlot(EquipmentSlot.OFFHAND, this.offhandTotem.get() && hasTotems
                ? new ItemStack(Items.TOTEM_OF_UNDYING) : ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ одиночная игра: настоящий игрок

    private String serverGearKey() {
        return this.armor.index() + ":" + this.enchanted.get() + ":" + this.mainHand.index() + ":" + this.offhandTotem.get();
    }

    private void tickServerMode(Minecraft mc, LocalPlayer me, IntegratedServer server) {
        this.hostUuid = me.getUUID();
        DummyServerPlayer d = this.serverDummy;
        String wantName = dummyName();
        if (d != null && (d.isRemoved() || !d.getGameProfile().name().equals(wantName)
                || d.level().dimension() != me.level().dimension())) {
            // сменили имя или измерение - пересоздаём рядом с вами
            removeServerDummy();
            return;
        }
        if (d == null) {
            if (this.spawnPending || this.deadForGood || me.tickCount < 40 || !mc.level.hasChunkAt(me.blockPosition())) {
                return;
            }
            this.spawnPending = true;
            long requestEpoch = this.spawnEpoch;
            Vec3 pos = spawnPos(me);
            float yaw = me.getYRot() + 180f;
            net.minecraft.resources.ResourceKey<Level> dim = me.level().dimension();
            UUID id = UUID.nameUUIDFromBytes(("chromavisuals-dummy:" + wantName).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String n = wantName;
            server.execute(() -> {
                try {
                    if (requestEpoch != this.spawnEpoch) return;
                    ServerLevel level = server.getLevel(dim);
                    if (level == null || server.getPlayerList().getPlayer(id) != null) {
                        return;
                    }
                    this.home = pos;
                    this.serverTotems = (int) this.totems.get();
                    this.hadTotem = false;
                    this.serverGear = "";
                    DummyServerPlayer created = DummyServerPlayer.spawn(server, level, new GameProfile(id, n), new ServerBrain(),
                            pos.x, pos.y, pos.z, yaw);
                    boolean stale;
                    synchronized (this) {
                        stale = requestEpoch != this.spawnEpoch;
                        if (!stale) {
                            this.serverDummy = created;
                            this.serverUuid = id;
                        }
                    }
                    // A disable/disconnect while the integrated server was spawning
                    // must not leave a new dummy in the world.
                    if (stale) created.removeFromWorld();
                } catch (RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger("chromavisuals").warn("Fake Player could not join the world", e);
                } finally {
                    synchronized (this) {
                        if (requestEpoch == this.spawnEpoch) this.spawnPending = false;
                    }
                }
            });
            return;
        }
        if (ActionKey.pressed(this.bringKey) && mc.screen == null) {
            Vec3 pos = spawnPos(me);
            float yaw = me.getYRot() + 180f;
            server.execute(() -> {
                this.home = pos;
                d.teleportTo(d.level(), pos.x, pos.y, pos.z, java.util.Set.of(), yaw, 0f, true);
                d.setDeltaMovement(Vec3.ZERO);
            });
        }
    }

    /** Поведение настоящего манекена; всё здесь выполняется в потоке сервера. */
    private final class ServerBrain implements DummyServerPlayer.Brain {

        @Override
        public void tick(DummyServerPlayer d) {
            // сыт, но не лечится сам от сытости: лечение задаёт настройка Regeneration
            d.getFoodData().setFoodLevel(17);
            d.getFoodData().setSaturation(0f);
            AttributeInstance hp = d.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null && hp.getBaseValue() != maxHealth.get()) {
                hp.setBaseValue(maxHealth.get());
                d.setHealth(Math.min(d.getHealth(), d.getMaxHealth()));
            }
            RegistryAccess reg = d.level().registryAccess();
            if (!serverGearKey().equals(serverGear)) {
                serverGear = serverGearKey();
                applyGear(d, reg, infiniteTotems.get() || serverTotems > 0);
            }
            // тотемы: сработавший тотем исчезает из руки, кладём следующий, пока они есть
            boolean has = d.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || d.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
            if (hadTotem && !has && !infiniteTotems.get()) {
                serverTotems = Math.max(0, serverTotems - 1);
            }
            boolean wantsTotem = offhandTotem.get() || mainHand.index() == 3;
            if (!has && wantsTotem && (infiniteTotems.get() || serverTotems > 0)) {
                if (mainHand.index() == 3) {
                    d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                }
                if (offhandTotem.get()) {
                    d.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                }
                has = true;
            }
            hadTotem = has;

            int every = switch (regen.index()) {
                case 1 -> 80;
                case 2 -> 40;
                case 3 -> 10;
                default -> 0;
            };
            if (every > 0 && d.getHealth() < d.getMaxHealth() && d.sinceHurt > 20 && ++serverRegenTicks >= every) {
                serverRegenTicks = 0;
                d.heal(1f);
            }

            UUID host = hostUuid;
            net.minecraft.server.MinecraftServer server = d.level().getServer();
            ServerPlayer me = host == null || server == null ? null : server.getPlayerList().getPlayer(host);
            if (lookAtMe.get() && me != null && me.level() == d.level()) {
                double dx = me.getX() - d.getX();
                double dz = me.getZ() - d.getZ();
                double dy = me.getEyeY() - d.getEyeY();
                float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
                float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
                d.setYRot(yaw);
                d.setYHeadRot(yaw);
                d.setYBodyRot(yaw);
                d.setXRot(pitch);
            }
            // пока вы толкаете манекен телом, он не идёт обратно
            boolean pushed = me != null && me.level() == d.level() && !me.isSpectator()
                    && me.getBoundingBox().inflate(0.15, 0, 0.15).intersects(d.getBoundingBox());
            if (pushed) {
                d.sinceHurt = Math.min(d.sinceHurt, 20);
                // формула Entity.push; ваш клиент не даёт хитбоксам заметно залезть друг в друга,
                // поэтому толчок считаем уже при касании
                double dx = d.getX() - me.getX();
                double dz = d.getZ() - me.getZ();
                double far = Math.max(Math.abs(dx), Math.abs(dz));
                if (far >= 0.01) {
                    far = Math.sqrt(far);
                    double k = Math.min(1.0, 1.0 / far) * 0.05;
                    d.push(dx / far * k, 0, dz / far * k);
                }
            }
            if (returnHome.get() && d.sinceHurt > 40 && d.onGround()) {
                Vec3 to = new Vec3(home.x - d.getX(), 0, home.z - d.getZ());
                double len = to.length();
                if (len > 0.3) {
                    Vec3 v = d.getDeltaMovement();
                    Vec3 step = to.scale(Math.min(0.15, len * 0.3) / len);
                    d.setDeltaMovement(step.x, v.y, step.z);
                }
            }
            if (d.getY() < d.level().getMinY() - 10) {
                d.teleportTo(d.level(), home.x, home.y, home.z, java.util.Set.of(), d.getYRot(), 0f, true);
                d.setDeltaMovement(Vec3.ZERO);
            }
        }

        @Override
        public boolean onDeath(DummyServerPlayer d, DamageSource source) {
            ServerLevel level = d.level();
            level.sendParticles(ParticleTypes.POOF, d.getX(), d.getY() + 1, d.getZ(), 20, 0.3, 0.6, 0.3, 0.02);
            level.playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.PLAYER_DEATH, SoundSource.PLAYERS, 1f, 1f);
            if (!respawn.get()) {
                deadForGood = true;
                serverDummy = null;
                return false;
            }
            // встаёт сразу на своё место с полным здоровьем и новым запасом тотемов
            d.setHealth(d.getMaxHealth());
            d.removeAllEffects();
            d.clearFire();
            d.setDeltaMovement(Vec3.ZERO);
            d.teleportTo(level, home.x, home.y, home.z, java.util.Set.of(), d.getYRot(), 0f, true);
            serverTotems = (int) totems.get();
            serverGear = "";
            hadTotem = false;
            return true;
        }

        @Override
        public boolean knockback() {
            return knockback.get();
        }
    }

    private static Holder<Enchantment> enchantment(Minecraft mc, ResourceKey<Enchantment> key) {
        try {
            return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Ванильный расчёт удара игрока, только без сервера. */
    private void onHit(LocalPlayer me) {
        Minecraft mc = Minecraft.getInstance();
        RemotePlayer f = this.fake;
        if (f == null || f.isDeadOrDying()) {
            return;
        }
        float strength = me.getAttackStrengthScale(0.5f);
        me.resetAttackStrengthTicker();

        // модификаторы оружия у клиента могут быть не применены, поэтому считаем от предмета в руке
        ItemStack weapon = me.getMainHandItem();
        float fromItem = (float) weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, me.getAttributeBaseValue(Attributes.ATTACK_DAMAGE), EquipmentSlot.MAINHAND);
        float base = Math.max((float) me.getAttributeValue(Attributes.ATTACK_DAMAGE), fromItem);
        float bonus = 0;
        Holder<Enchantment> sharp = enchantment(mc, Enchantments.SHARPNESS);
        if (sharp != null) {
            int lvl = EnchantmentHelper.getItemEnchantmentLevel(sharp, weapon);
            if (lvl > 0) {
                bonus = 0.5f * lvl + 0.5f;
            }
        }
        base *= 0.2f + strength * strength * 0.8f;
        bonus *= strength;
        boolean strong = strength > 0.9f;
        boolean sprintHit = strong && me.isSprinting();
        boolean crit = strong && me.fallDistance > 0 && !me.onGround() && !me.onClimbable() && !me.isInWater()
                && !me.hasEffect(MobEffects.BLINDNESS) && !me.isPassenger() && !me.isSprinting();
        if (crit) {
            base *= 1.5f;
        }
        float damage = base + bonus;

        // неуязвимость после удара: в первые 10 тиков проходит только разница с прошлым ударом
        float dealt = damage;
        if (this.sinceHurt < 10) {
            if (damage <= this.lastDamage) {
                playSound(f, SoundEvents.PLAYER_ATTACK_NODAMAGE);
                return;
            }
            dealt = damage - this.lastDamage;
        } else {
            f.animateHurt(0);
            this.sinceHurt = 0;
            f.hurtTime = 10;
            f.hurtDuration = 10;
        }
        this.lastDamage = damage;

        DamageSource src = mc.level.damageSources().playerAttack(me);
        dealt = CombatRules.getDamageAfterAbsorb(f, dealt, src, armorValue(f, Attributes.ARMOR), armorValue(f, Attributes.ARMOR_TOUGHNESS));
        int epf = this.enchanted.get() && this.armor.index() > 0 ? 16 : 0;
        dealt = CombatRules.getDamageAfterMagicAbsorb(dealt, epf);

        if (crit) {
            mc.particleEngine.createTrackingEmitter(f, ParticleTypes.CRIT);
            playSound(f, SoundEvents.PLAYER_ATTACK_CRIT);
        } else if (sprintHit) {
            playSound(f, SoundEvents.PLAYER_ATTACK_KNOCKBACK);
        } else {
            playSound(f, strong ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK);
        }
        if (bonus > 0) {
            mc.particleEngine.createTrackingEmitter(f, ParticleTypes.ENCHANTED_HIT);
        }
        playSound(f, SoundEvents.PLAYER_HURT);

        if (this.knockback.get()) {
            // как в ванилле: обычный отлёт от атакующего, затем добавка за спринт по взгляду
            applyKnockback(f, 0.4, me.getX() - f.getX(), me.getZ() - f.getZ());
            float kbBonus = (float) me.getAttributeValue(Attributes.ATTACK_KNOCKBACK) + (sprintHit ? 1f : 0f);
            Holder<Enchantment> kbEnch = enchantment(mc, Enchantments.KNOCKBACK);
            if (kbEnch != null) {
                kbBonus += EnchantmentHelper.getItemEnchantmentLevel(kbEnch, weapon);
            }
            if (kbBonus > 0) {
                float yaw = me.getYRot() * Mth.DEG_TO_RAD;
                applyKnockback(f, kbBonus * 0.5, Mth.sin(yaw), -Mth.cos(yaw));
                if (sprintHit) {
                    me.setSprinting(false);
                }
            }
        }

        applyDamage(mc, f, dealt);
    }

    /** Отнимает здоровье; при смерти срабатывает тотем, если он есть. */
    private void applyDamage(Minecraft mc, RemotePlayer f, float dealt) {
        float hp = f.getHealth() - dealt;
        if (hp <= 0) {
            if (this.infiniteTotems.get() || this.totemsLeft > 0) {
                if (!this.infiniteTotems.get()) {
                    this.totemsLeft--;
                }
                f.setHealth(1f);
                mc.particleEngine.createTrackingEmitter(f, ParticleTypes.TOTEM_OF_UNDYING, 30);
                playSound(f, SoundEvents.TOTEM_USE);
                TotemCounterModule.onPop(f);
                equip(mc);
                return;
            }
            f.setHealth(0f);
            playSound(f, SoundEvents.PLAYER_DEATH);
            return;
        }
        f.setHealth(hp);
    }

    /** LivingEntity.knockback: та же формула, только для скорости клиентского манекена. */
    private void applyKnockback(RemotePlayer f, double strength, double x, double z) {
        strength *= 1.0 - f.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (strength <= 0 || x * x + z * z < 1.0E-5) {
            return;
        }
        Vec3 dir = new Vec3(x, 0, z).normalize().scale(strength);
        Vec3 v = this.velocity;
        this.velocity = new Vec3(v.x / 2 - dir.x, f.onGround() ? Math.min(0.4, v.y / 2 + strength) : v.y, v.z / 2 - dir.z);
    }

    /**
     * Взрыв рядом (пакет от сервера): заряд ветра только отбрасывает, кристалл и прочее ещё и ранят.
     * Формулы как у ServerExplosion. Вызывается из миксина обработки взрыва.
     */
    public static void onExplosion(Vec3 center, float radius, net.minecraft.core.particles.ParticleOptions particle) {
        FakePlayerModule m = instance;
        if (m == null || !m.isEnabled() || m.fake == null || m.fake.isDeadOrDying() || radius <= 0) {
            return;
        }
        RemotePlayer f = m.fake;
        double diameter = radius * 2.0;
        double dist = Math.sqrt(f.distanceToSqr(center)) / diameter;
        if (dist > 1.0) {
            return;
        }
        Vec3 eye = new Vec3(f.getX(), f.getEyeY(), f.getZ());
        Vec3 dir = eye.subtract(center);
        if (dir.lengthSqr() < 1.0E-8) {
            return;
        }
        dir = dir.normalize();
        float seen = net.minecraft.world.level.ServerExplosion.getSeenPercent(center, f);
        double impact = (1.0 - dist) * seen;
        boolean wind = particle.getType() == ParticleTypes.GUST_EMITTER_SMALL || particle.getType() == ParticleTypes.GUST_EMITTER_LARGE;
        if (m.knockback.get()) {
            m.velocity = m.velocity.add(dir.scale(impact * (wind ? 1.22 : 1.0)));
        }
        m.sinceHurt = Math.min(m.sinceHurt, 20);
        if (wind) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float damage = (float) ((impact * impact + impact) / 2.0 * 7.0 * diameter + 1.0);
        DamageSource src = mc.level.damageSources().explosion(null, null);
        damage = CombatRules.getDamageAfterAbsorb(f, damage, src, armorValue(f, Attributes.ARMOR), armorValue(f, Attributes.ARMOR_TOUGHNESS));
        damage = CombatRules.getDamageAfterMagicAbsorb(damage, m.enchanted.get() && m.armor.index() > 0 ? 16 : 0);
        if (damage > 0.01f) {
            f.animateHurt(0);
            f.hurtTime = 10;
            f.hurtDuration = 10;
            m.sinceHurt = 0;
            m.playSound(f, SoundEvents.PLAYER_HURT);
            m.applyDamage(mc, f, damage);
        }
    }

    /** Удар копьём (выпад): если манекен на линии взгляда в пределах досягаемости, это попадание. */
    public static void onPiercingAttack(LocalPlayer me) {
        FakePlayerModule m = instance;
        if (m == null || !m.isEnabled() || m.fake == null || me == null) {
            return;
        }
        RemotePlayer f = m.fake;
        Vec3 eye = me.getEyePosition();
        Vec3 look = me.getViewVector(1f);
        Vec3 end = eye.add(look.scale(5.0));
        if (f.getBoundingBox().inflate(0.4).clip(eye, end).isPresent()) {
            m.onHit(me);
        }
    }

    private static float armorValue(RemotePlayer f, Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr) {
        double sum = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = f.getItemBySlot(slot);
            sum += s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(attr, 0, slot);
        }
        return (float) sum;
    }

    private void playSound(Entity at, SoundEvent sound) {
        Minecraft mc = Minecraft.getInstance();
        if (this.sounds.get() && mc.level != null) {
            mc.level.playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, 1f, 1f, false);
        }
    }
}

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

import java.util.UUID;

/**
 * Манекен для тренировки и проверки визуалов. Существует только у вас в клиенте:
 * сервер о нём не знает, удары по нему на сервер не уходят, другие игроки его не видят.
 * Урон, броня, криты, отбрасывание и тотемы считаются здесь по ванильным формулам.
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
        super("Fake Player", "Client-only dummy to hit and test visuals on, nobody else sees it", Category.PVP, false);
        instance = this;
    }

    public static boolean isFake(Object entity) {
        return instance != null && instance.fake != null && entity == instance.fake;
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
                if (level.isClientSide() && isFake(entity) && instance.isEnabled()) {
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
            return;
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
        if (!this.name.get().equals(f.getGameProfile().name()) || !gearKey().equals(this.gearKey)) {
            // имя хранится в профиле, его не поменять на лету - пересоздаём
            if (!this.name.get().equals(f.getGameProfile().name())) {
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

        // простая физика: отлёт от удара и гравитация, со столкновениями с блоками
        Vec3 v = this.velocity.add(0, -0.08, 0);
        f.move(MoverType.SELF, v);
        double drag = f.onGround() ? 0.55 : 0.91;
        double vy = f.onGround() && v.y < 0 ? 0 : v.y * 0.98;
        this.velocity = new Vec3(v.x * drag, vy, v.z * drag);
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

    private void spawn(Minecraft mc, LocalPlayer me) {
        ClientLevel level = mc.level;
        String n = this.name.get().isBlank() ? "Dummy" : this.name.get().trim();
        UUID id = UUID.nameUUIDFromBytes(("chromavisuals-dummy:" + n).getBytes());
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
        if (f == null) {
            return;
        }
        int tier = this.armor.index();
        Holder<Enchantment> prot = enchantment(mc, Enchantments.PROTECTION);
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = tier == 0 ? ItemStack.EMPTY : new ItemStack(ARMOR_ITEMS[tier][i]);
            if (!stack.isEmpty() && this.enchanted.get() && prot != null) {
                stack.enchant(prot, 4);
            }
            f.setItemSlot(SLOTS[i], stack);
        }
        boolean hasTotems = this.infiniteTotems.get() || this.totemsLeft > 0;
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
        this.gearKey = gearKey();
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
            double dx = me.getX() - f.getX();
            double dz = me.getZ() - f.getZ();
            double len = Math.max(1.0E-4, Math.sqrt(dx * dx + dz * dz));
            double kb = 0.4 + (sprintHit ? 0.5 : 0);
            this.velocity = new Vec3(this.velocity.x / 2 - dx / len * kb, f.onGround() ? Math.min(0.4, this.velocity.y / 2 + 0.4) : this.velocity.y,
                    this.velocity.z / 2 - dz / len * kb);
            if (sprintHit) {
                me.setSprinting(false);
            }
        }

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

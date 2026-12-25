package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * Своя рука: положение и размер предмета в руке от первого лица, скорость взмаха
 * и "старая" поза блока мечом (как в 1.7-1.8) при зажатой правой кнопке.
 */
public class CustomHandModule extends Module {

    public static CustomHandModule INSTANCE;

    private final NumberSetting offsetX = register(new NumberSetting("Offset X", "Move the hand left/right", -1f, 1f, 0.02f, 0f, ""));
    private final NumberSetting offsetY = register(new NumberSetting("Offset Y", "Move the hand down/up", -1f, 1f, 0.02f, 0f, ""));
    private final NumberSetting offsetZ = register(new NumberSetting("Offset Z", "Move the hand closer/farther", -1f, 1f, 0.02f, 0f, ""));
    private final NumberSetting scale = register(new NumberSetting("Scale", "Size of the hand and the held item", 0.3f, 1.5f, 0.05f, 1f, "x"));
    private final NumberSetting rotX = register(new NumberSetting("Tilt Up/Down",
            "Tilt the hand up or down around the wrist", -90f, 90f, 1f, 0f, "\u00b0"));
    private final NumberSetting rotY = register(new NumberSetting("Turn Left/Right",
            "Turn the hand left or right around the wrist", -90f, 90f, 1f, 0f, "\u00b0"));
    private final NumberSetting rotZ = register(new NumberSetting("Roll",
            "Roll the hand around its own axis", -180f, 180f, 1f, 0f, "\u00b0"));
    private final NumberSetting swingSpeed = register(new NumberSetting("Swing Speed",
            "Speed of the swing animation (only the look, attacks are not faster)", 0.25f, 3f, 0.05f, 1f, "x"));
    private final net.developer.chromavisuals.api.module.ModeSetting swingStyle = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Swing Style", "How the hand moves when you hit. 1.7: short snappy swing like old PvP. Exhibition: chop down with a wrist roll. "
            + "Swank: wide swing across the body. Sigma: thrust with a tilt. Push: punch forward. Block Hit: swing from the 1.8 block pose. "
            + "Smooth, Chop, Stab, Spin, Slide: simple styles. None: hand stays still",
            new String[]{"Vanilla", "Smooth", "Chop", "Stab", "Spin", "Slide", "None", "1.7", "Exhibition", "Swank", "Sigma", "Push", "Block Hit"}, 0));
    private final BooleanSetting noDip = register(new BooleanSetting("No Cooldown Dip",
            "The item does not drop down after each hit (like 1.8). Switching items still animates", false));
    private final NumberSetting swingPower = register(new NumberSetting("Swing Strength", "How big the custom swing is", 0.2f, 2f, 0.05f, 1f, "x"));
    private final BooleanSetting offhand = register(new BooleanSetting("Apply To Offhand", "Use the same settings for the left hand", true));
    private final BooleanSetting swordBlock = register(new BooleanSetting("Sword Block Pose",
            "Right click with a sword shows the old 1.8 block pose", false));

    public CustomHandModule() {
        super("Custom Hand", "Hand position, size and swing",
                Category.VISUALS, false);
        INSTANCE = this;
    }

    public boolean appliesToHand(InteractionHand hand) {
        return hand != InteractionHand.OFF_HAND || this.offhand.get();
    }

    /** Вызывается миксином перед рисованием руки; стек уже сохранён (pushPose). */
    public boolean replacesSwing() {
        return this.swingStyle.index() != 0;
    }

    public void transform(PoseStack pose, InteractionHand hand, ItemStack stack,
                          net.minecraft.client.player.AbstractClientPlayer player, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!appliesToHand(hand)) return;

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;

        pose.translate(this.offsetX.get() * side, this.offsetY.get(), -this.offsetZ.get());
        float s = this.scale.get();
        if (s != 1f) {
            pose.translate(0.56f * side, -0.52f, -0.72f);
            pose.scale(s, s, s);
            pose.translate(-0.56f * side, 0.52f, 0.72f);
        }
        float rx = this.rotX.get();
        float ry = this.rotY.get();
        float rz = this.rotZ.get();
        if (rx != 0f || ry != 0f || rz != 0f) {
            // поворот вокруг кисти; для левой руки зеркально
            pose.translate(0.56f * side, -0.52f, -0.72f);
            pose.mulPose(Axis.YP.rotationDegrees(-ry * side));
            pose.mulPose(Axis.XP.rotationDegrees(rx));
            pose.mulPose(Axis.ZP.rotationDegrees(-rz * side));
            pose.translate(-0.56f * side, 0.52f, 0.72f);
        }

        boolean blockHeld = this.swordBlock.get() && hand == InteractionHand.MAIN_HAND && stack.is(ItemTags.SWORDS)
                && mc.options.keyUse.isDown() && mc.screen == null;
        float t = Math.max(0f, Math.min(1f, player.getAttackAnim(partial)));
        if (this.replacesSwing() && player.swingingArm == hand && t > 0f) {
            float arc = (float) Math.sin(t * Math.PI);
            float p = this.swingPower.get();
            // все взмахи крутятся вокруг кисти, а не вокруг глаз
            pose.translate(0.56f * side, -0.52f, -0.72f);
            switch (this.swingStyle.index()) {
                case 1 -> { // плавная дуга
                    pose.translate(-0.15f * side * arc * p, 0.08f * arc * p, -0.1f * arc * p);
                    pose.mulPose(Axis.YP.rotationDegrees(25f * side * arc * p));
                    pose.mulPose(Axis.XP.rotationDegrees(-30f * arc * p));
                }
                case 2 -> { // рубящий сверху вниз
                    pose.translate(0f, 0.15f * arc * p, -0.1f * arc * p);
                    pose.mulPose(Axis.XP.rotationDegrees(-70f * arc * p));
                }
                case 3 -> pose.translate(-0.05f * side * arc * p, 0.02f * arc, -0.45f * arc * p); // укол вперёд
                case 4 -> pose.mulPose(Axis.YP.rotationDegrees(360f * t * side)); // оборот
                case 5 -> { // в сторону
                    pose.translate(-0.4f * side * arc * p, 0f, 0f);
                    pose.mulPose(Axis.ZP.rotationDegrees(20f * side * arc * p));
                }
                case 7 -> vanillaLike(pose, side, t, 20f * p, 20f * p, 80f * p, 0.6f); // 1.7
                case 8 -> { // Exhibition
                    pose.translate(0.02f * side * arc, 0.12f * arc * p, -0.12f * arc * p);
                    pose.mulPose(Axis.ZP.rotationDegrees(-18f * side * arc * p));
                    pose.mulPose(Axis.XP.rotationDegrees(-72f * arc * p));
                }
                case 9 -> vanillaLike(pose, side, t, 60f * p, 40f * p, 45f * p, 1.2f); // Swank
                case 10 -> { // Sigma
                    pose.translate(-0.08f * side * arc * p, 0.04f * arc, -0.28f * arc * p);
                    pose.mulPose(Axis.YP.rotationDegrees(-30f * side * arc * p));
                    pose.mulPose(Axis.XP.rotationDegrees(-48f * arc * p));
                }
                case 11 -> { // Push
                    pose.translate(-0.1f * side * arc * p, 0.05f * arc, -0.35f * arc * p);
                    pose.mulPose(Axis.XP.rotationDegrees(-22f * arc * p));
                }
                case 12 -> { // Block Hit
                    // Do not leave a static block pose when the last swing has ended.
                    if (!blockHeld) {
                        float blend = Math.min(1f, Math.min(t*8f, (1f-t)*8f));
                        blockPose(pose, side, blend*blend*(3f-2f*blend));
                    }
                    pose.mulPose(Axis.XP.rotationDegrees(-55f * arc * p));
                    pose.translate(0f, 0.05f * arc, -0.08f * arc * p);
                }
                default -> {
                    // None: рука стоит на месте
                }
            }
            pose.translate(-0.56f * side, 0.52f, 0.72f);
        }

        if (blockHeld) blockPose(pose, side, 1f);
    }

    private static void blockPose(PoseStack pose, float side, float amount) {
        pose.translate(-0.12f * side * amount, 0.08f * amount, 0.05f * amount);
        pose.mulPose(Axis.YP.rotationDegrees(-10f * side * amount));
        pose.mulPose(Axis.ZP.rotationDegrees(-25f * side * amount));
        pose.mulPose(Axis.XP.rotationDegrees(-25f * amount));
    }

    /** Взмах по формуле игры, но со своими амплитудами (для 1.7 и Swank). */
    private static void vanillaLike(PoseStack pose, float side, float t, float yAmp, float zAmp, float xAmp, float move) {
        float f = (float) Math.sin(t * t * Math.PI);
        float f1 = (float) Math.sin(Math.sqrt(t) * Math.PI);
        pose.translate(side * -0.4f * f1 * move, 0.2f * (float) Math.sin(Math.sqrt(t) * Math.PI * 2) * move,
                -0.2f * (float) Math.sin(t * Math.PI) * move);
        pose.mulPose(Axis.YP.rotationDegrees(side * (45f - f * yAmp)));
        pose.mulPose(Axis.ZP.rotationDegrees(side * f1 * -zAmp));
        pose.mulPose(Axis.XP.rotationDegrees(f1 * -xAmp));
        pose.mulPose(Axis.YP.rotationDegrees(side * -45f));
    }

    /** Убирать ли "провал" предмета после удара. */
    public boolean noCooldownDip() {
        return this.noDip.get();
    }

    /** Множитель длительности взмаха (1 / скорость). */
    public float swingDurationFactor() {
        return 1f / Math.max(0.05f, this.swingSpeed.get());
    }
}

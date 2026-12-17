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
 * и "старая" поза блока мечом (как в 1.7–1.8) при зажатой правой кнопке.
 */
public class CustomHandModule extends Module {

    public static CustomHandModule INSTANCE;

    private final NumberSetting offsetX = register(new NumberSetting("Offset X", "Move the hand left/right", -1f, 1f, 0.02f, 0f, ""));
    private final NumberSetting offsetY = register(new NumberSetting("Offset Y", "Move the hand down/up", -1f, 1f, 0.02f, 0f, ""));
    private final NumberSetting offsetZ = register(new NumberSetting("Offset Z", "Move the hand closer/farther", -1f, 1f, 0.02f, 0f, ""));
    private final NumberSetting scale = register(new NumberSetting("Scale", "Size of the hand and the held item", 0.3f, 1.5f, 0.05f, 1f, "x"));
    private final NumberSetting swingSpeed = register(new NumberSetting("Swing Speed",
            "Speed of the swing animation (only the look, attacks are not faster)", 0.25f, 3f, 0.05f, 1f, "x"));
    private final net.developer.chromavisuals.api.module.ModeSetting swingStyle = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Swing Style", "How the hand moves when you hit: Vanilla, Smooth (soft arc), Chop (from above), Stab (forward thrust), "
            + "Spin (full turn), Slide (sideways), None (hand stays still)",
            new String[]{"Vanilla", "Smooth", "Chop", "Stab", "Spin", "Slide", "None"}, 0));
    private final NumberSetting swingPower = register(new NumberSetting("Swing Strength", "How big the custom swing is", 0.2f, 2f, 0.05f, 1f, "x"));
    private final BooleanSetting offhand = register(new BooleanSetting("Apply To Offhand", "Use the same settings for the left hand", true));
    private final BooleanSetting swordBlock = register(new BooleanSetting("Sword Block Pose",
            "Right click with a sword shows the old 1.8 block pose", false));

    public CustomHandModule() {
        super("Custom Hand", "Hand position, size and swing",
                Category.VISUALS, false);
        INSTANCE = this;
    }

    /** Вызывается миксином перед рисованием руки; стек уже сохранён (pushPose). */
    public boolean replacesSwing() {
        return this.swingStyle.index() != 0;
    }

    public void transform(PoseStack pose, InteractionHand hand, ItemStack stack,
                          net.minecraft.client.player.AbstractClientPlayer player, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (hand == InteractionHand.OFF_HAND && !this.offhand.get()) {
            return;
        }

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? mc.player.getMainArm() : mc.player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;

        pose.translate(this.offsetX.get() * side, this.offsetY.get(), -this.offsetZ.get());
        float s = this.scale.get();
        if (s != 1f) {
            pose.translate(0.56f * side, -0.52f, -0.72f);
            pose.scale(s, s, s);
            pose.translate(-0.56f * side, 0.52f, 0.72f);
        }

        if (this.replacesSwing() && player.swingingArm == hand) {
            float t = player.getAttackAnim(partial);
            float arc = (float) Math.sin(t * Math.PI);
            float p = this.swingPower.get();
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
                default -> {
                    // None: рука стоит на месте
                }
            }
        }

        if (this.swordBlock.get() && hand == InteractionHand.MAIN_HAND && stack.is(ItemTags.SWORDS)
                && mc.options.keyUse.isDown() && mc.screen == null) {
            pose.translate(-0.12f * side, 0.08f, 0.05f);
            pose.mulPose(Axis.YP.rotationDegrees(-10f * side));
            pose.mulPose(Axis.ZP.rotationDegrees(-25f * side));
            pose.mulPose(Axis.XP.rotationDegrees(-25f));
        }
    }

    /** Множитель длительности взмаха (1 / скорость). */
    public float swingDurationFactor() {
        return 1f / Math.max(0.05f, this.swingSpeed.get());
    }
}

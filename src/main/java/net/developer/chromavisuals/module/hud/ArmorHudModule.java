package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class ArmorHudModule extends BarHudModule {

    private final net.developer.chromavisuals.api.module.BooleanSetting durability = register(
            new net.developer.chromavisuals.api.module.BooleanSetting("Durability","Show the weakest equipped piece",false));
    private static final net.minecraft.world.entity.EquipmentSlot[] SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};

    public ArmorHudModule() {
        super("Armor HUD", "Armor bar", false, 10, 60, 150, 150, 160);
    }

    @Override
    protected float fraction(Minecraft client) {
        if (durability.get()) {
            float weakest=Float.NaN;
            for (var slot : SLOTS) {
                var item=client.player.getItemBySlot(slot);
                if (item.isDamageableItem() && item.getMaxDamage()>0) {
                    float left=1f-item.getDamageValue()/(float)item.getMaxDamage();
                    weakest=Float.isNaN(weakest)?left:Math.min(left,weakest);
                }
            }
            return Float.isNaN(weakest)?0:weakest;
        }
        return client.player.getArmorValue() / 20.0f;
    }

    @Override
    protected String label(Minecraft client) {
        if (durability.get()) return Math.round(fraction(client)*100)+"%";
        return client.player.getArmorValue() + "/20";
    }

    @Override
    protected String iconName() {
        return "armor";
    }

    @Override
    protected int defaultIconColor() {
        return 0xAAB9D7;
    }
}

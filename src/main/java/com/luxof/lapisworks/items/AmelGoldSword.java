package com.luxof.lapisworks.items;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;

public final class AmelGoldSword extends AmelSword {
    public AmelGoldSword(Properties properties) {
        super(properties.sword(ToolMaterial.GOLD, 3, -2.4f), Items.GOLD_INGOT);
    }

    @Override
    public void hurtEnemy(ItemStack sword, LivingEntity target, LivingEntity attacker) {
        if (attacker.level().isClientSide()) return;
        var hand = attacker.getOffhandItem() == sword ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        sword.hurtAndBreak(9, attacker, hand);
        target.addEffect(new MobEffectInstance(MobEffects.POISON, 200), attacker);
    }
}

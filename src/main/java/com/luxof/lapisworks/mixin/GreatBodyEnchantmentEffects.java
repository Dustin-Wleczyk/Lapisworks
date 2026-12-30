package com.luxof.lapisworks.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.luxof.lapisworks.GreatBodyEnchant;
import com.luxof.lapisworks.GreatBodyEnchantments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class GreatBodyEnchantmentEffects {
    @ModifyReturnValue(method = "isInvulnerableTo", at = @At("RETURN"))
    private boolean lapisworks$fireImmunity(boolean nativeImmune, ServerLevel level, DamageSource source) {
        return nativeImmune || source.is(DamageTypeTags.IS_FIRE) && lapisworks$effect(GreatBodyEnchant.FIRE_RESISTANCE) > 0;
    }

    @ModifyVariable(method = "calculateFallDamage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double lapisworks$fallDistance(double original) {
        int spell = lapisworks$effect(GreatBodyEnchant.FALL);
        return spell == 0 ? original : Math.max(0, original - 20 * spell);
    }

    @ModifyConstant(method = "increaseAirSupply", constant = @Constant(intValue = 4))
    private int lapisworks$refillAir(int nativeRefill) {
        return nativeRefill + 2 * lapisworks$effect(GreatBodyEnchant.LONG_BREATH);
    }

    private int lapisworks$effect(GreatBodyEnchant enchant) {
        return GreatBodyEnchantments.level((LivingEntity) (Object) this, enchant);
    }
}

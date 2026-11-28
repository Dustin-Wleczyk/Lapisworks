package com.luxof.lapisworks.mixin;

import com.luxof.lapisworks.items.CollarEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class CollarInvisibility {
    @Unique private boolean lapisworks$hidesInvisibility;

    @Shadow private void updateSynchronizedMobEffectParticles() {
        throw new AssertionError();
    }

    @Inject(method = "tickEffects", at = @At("HEAD"))
    private void lapisworks$refreshInvisibilityParticles(CallbackInfo callback) {
        if (!((LivingEntity) (Object) this instanceof ServerPlayer player)) return;
        boolean suppressed = player.hasEffect(MobEffects.INVISIBILITY) && CollarEffects.hasStealth(player);
        if (suppressed == lapisworks$hidesInvisibility) return;
        lapisworks$hidesInvisibility = suppressed;
        updateSynchronizedMobEffectParticles();
    }
}

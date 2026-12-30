package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.casting.ParticleSpray;
import at.petrak.hexcasting.api.pigment.FrozenPigment;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.luxof.lapisworks.items.CollarEffects;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "at.petrak.hexcasting.common.casting.actions.spells.OpFlight$Companion", remap = false)
abstract class CollarFlightEffects {
    @WrapWithCondition(method = "tickDownFlight", at = @At(value = "INVOKE", target =
            "Lat/petrak/hexcasting/api/casting/ParticleSpray;sprayParticles(Lnet/minecraft/server/level/ServerLevel;Lat/petrak/hexcasting/api/pigment/FrozenPigment;)V"))
    private boolean lapisworks$showFlightParticles(ParticleSpray spray, ServerLevel level, FrozenPigment pigment,
            @Local(argsOnly = true) ServerPlayer player) {
        return !CollarEffects.hasStealth(player);
    }

    @WrapWithCondition(method = "tickDownFlight", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;playSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FF)V"))
    private boolean lapisworks$playFlightSound(ServerLevel level, Entity source, double x, double y, double z,
            Holder<SoundEvent> sound, SoundSource category, float volume, float pitch,
            @Local(argsOnly = true) ServerPlayer player) {
        return !CollarEffects.hasStealth(player);
    }
}

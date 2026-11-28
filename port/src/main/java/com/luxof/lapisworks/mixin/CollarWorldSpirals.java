package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.client.ClientRenderHelper;
import at.petrak.hexcasting.client.render.PatternMesh;
import com.luxof.lapisworks.items.CollarEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientRenderHelper.class, remap = false)
abstract class CollarWorldSpirals {
    @Inject(method = "renderCastingStack", at = @At("HEAD"), cancellable = true)
    private static void lapisworks$hideSpirals(PoseStack pose, Player player, float tick, PatternMesh mesh, CallbackInfo callback) {
        if (CollarEffects.hasStealth(player)) callback.cancel();
    }
}

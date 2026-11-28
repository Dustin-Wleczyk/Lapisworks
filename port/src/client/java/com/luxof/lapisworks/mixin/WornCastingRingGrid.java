package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.client.gui.GuiSpellcasting;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.luxof.lapisworks.network.OpenCastingRing;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GuiSpellcasting.class, remap = false)
abstract class WornCastingRingGrid {
    @Shadow @Final private InteractionHand handOpenedWith;

    @ModifyExpressionValue(method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z"))
    private boolean lapisworks$keepEmptyHandGrid(boolean empty) {
        return empty && !lapisworks$hasWornRing();
    }

    @ModifyExpressionValue(method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean lapisworks$keepRingGrid(boolean staff) {
        return staff || lapisworks$hasWornRing();
    }

    @Unique
    private boolean lapisworks$hasWornRing() {
        return handOpenedWith == InteractionHand.MAIN_HAND && OpenCastingRing.canUseRing(Minecraft.getInstance().player);
    }
}

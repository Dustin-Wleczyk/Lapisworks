package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.casting.eval.env.StaffCastEnv;
import at.petrak.hexcasting.common.items.ItemStaff;
import at.petrak.hexcasting.common.msgs.MsgNewSpellPatternC2S;
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.luxof.lapisworks.network.OpenCastingRing;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = StaffCastEnv.class, remap = false)
abstract class WornCastingRingAccess {
    @Definition(id = "ItemStaff", type = ItemStaff.class)
    @Expression("? instanceof ItemStaff")
    @ModifyExpressionValue(method = "handleNewPatternOnServer", at = @At("MIXINEXTRAS:EXPRESSION"))
    private static boolean lapisworks$allowWornRing(boolean holdsStaff, @Local(argsOnly = true) ServerPlayer player,
                                                  @Local(argsOnly = true) MsgNewSpellPatternC2S message) {
        return holdsStaff || OpenCastingRing.permitsDrawing(player, message.handUsed());
    }
}

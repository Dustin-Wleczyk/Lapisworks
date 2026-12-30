package com.luxof.lapisworks.mixin.lapisal;

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment.HeldItemInfo;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.luxof.lapisworks.interop.hexal.LapisalWispItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import ram.talia.hexal.api.casting.eval.env.WispCastEnv;
import ram.talia.hexal.common.entities.BaseCastingWisp;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = WispCastEnv.class, remap = false)
public abstract class WispCarriedItem {
    @Shadow public abstract BaseCastingWisp getWisp();

    @ModifyReturnValue(method = "getPrimaryStacks", at = @At("RETURN"))
    private List<HeldItemInfo> lapisworks$addCarriedItem(List<HeldItemInfo> primary) {
        ItemStack item = LapisalWispItems.held(getWisp());
        if (item.isEmpty()) return primary;
        var stacks = new ArrayList<>(primary);
        stacks.add(new HeldItemInfo(item, InteractionHand.MAIN_HAND));
        return stacks;
    }
}

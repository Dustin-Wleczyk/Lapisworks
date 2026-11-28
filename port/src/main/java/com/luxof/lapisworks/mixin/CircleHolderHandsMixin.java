package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment.HeldItemInfo;
import at.petrak.hexcasting.api.casting.eval.env.CircleCastEnv;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.luxof.lapisworks.interop.hexical.CircleHolderHands;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

@Mixin(value = CircleCastEnv.class, remap = false, priority = 999)
abstract class CircleHolderHandsMixin {
    @ModifyReturnValue(method = "getPrimaryStacks", at = @At("RETURN"))
    private List<HeldItemInfo> lapisworks$includeCircleHolders(List<HeldItemInfo> primary) {
        var env = (CircleCastEnv) (Object) this;
        var off = CircleHolderHands.bound(env, InteractionHand.OFF_HAND);
        var main = CircleHolderHands.bound(env, InteractionHand.MAIN_HAND);
        if (off == null && main == null) return primary;
        var stacks = new ArrayList<>(primary);
        if (off != null) stacks.add(new HeldItemInfo(off.getItem(0), InteractionHand.OFF_HAND));
        if (main != null) stacks.add(new HeldItemInfo(main.getItem(0), InteractionHand.MAIN_HAND));
        return stacks;
    }

    @Inject(method = "replaceItem", at = @At("HEAD"), cancellable = true)
    private void lapisworks$replaceCircleHolderItem(Predicate<ItemStack> matches, ItemStack replacement,
            InteractionHand hand, CallbackInfoReturnable<Boolean> result) {
        var env = (CircleCastEnv) (Object) this;
        for (var slot : List.of(InteractionHand.OFF_HAND, InteractionHand.MAIN_HAND)) {
            if (hand != null && slot != hand) continue;
            var holder = CircleHolderHands.bound(env, slot);
            if (holder != null && matches.test(holder.getItem(0))) {
                holder.setItem(0, replacement);
                result.setReturnValue(true);
                return;
            }
        }
    }
}

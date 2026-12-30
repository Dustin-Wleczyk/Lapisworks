package com.luxof.lapisworks.mixin;

import com.luxof.lapisworks.items.AmelSword;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class AmelSwordRepair {
    @Inject(method = "isValidRepairItem", at = @At("HEAD"), cancellable = true)
    private void lapisworks$chooseSwordReagent(ItemStack reagent, CallbackInfoReturnable<Boolean> result) {
        var sword = (ItemStack) (Object) this;
        if (sword.getItem() instanceof AmelSword amelSword) {
            result.setReturnValue(amelSword.acceptsRepair(sword, reagent));
        }
    }
}

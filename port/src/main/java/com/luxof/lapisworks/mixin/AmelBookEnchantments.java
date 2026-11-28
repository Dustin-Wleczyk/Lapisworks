package com.luxof.lapisworks.mixin;

import com.luxof.lapisworks.Lapisworks;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnchantmentHelper.class)
abstract class AmelBookEnchantments {
    @Inject(method = "getComponentType", at = @At("HEAD"), cancellable = true)
    private static void lapisworks$readStoredEnchantments(ItemStack stack,
            CallbackInfoReturnable<DataComponentType<ItemEnchantments>> callback) {
        if (stack.typeHolder().is(Lapisworks.SUPER_ENCHANTED_BOOK.getKey())) {
            callback.setReturnValue(DataComponents.STORED_ENCHANTMENTS);
        }
    }
}

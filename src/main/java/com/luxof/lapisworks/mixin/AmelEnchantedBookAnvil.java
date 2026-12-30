package com.luxof.lapisworks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.luxof.lapisworks.AmelEnchantedBooks;
import com.luxof.lapisworks.Lapisworks;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AnvilMenu.class)
abstract class AmelEnchantedBookAnvil {
    @WrapOperation(method = "createResultInternal",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/Enchantment;getMaxLevel()I"),
            require = 2)
    private int lapisworks$allowAnvilOverenchantment(Enchantment enchantment, Operation<Integer> original,
                                                   @Local(index = 7) ItemStack book,
                                                   @Local(index = 15) Holder<Enchantment> holder) {
        int vanillaLimit = original.call(enchantment);
        return book.is(Lapisworks.SUPER_ENCHANTED_BOOK.get())
                ? Math.max(vanillaLimit, AmelEnchantedBooks.limit(holder))
                : vanillaLimit;
    }
}

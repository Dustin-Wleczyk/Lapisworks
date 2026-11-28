package com.luxof.lapisworks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.luxof.lapisworks.items.ChalkItem;
import com.luxof.lapisworks.Lapisworks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CommonHooks.class, remap = false)
abstract class ChalkPlacement {
    @WrapOperation(method = "onPlaceItemIntoWorld", at = @At(value = "INVOKE", target =
        "Lnet/minecraft/world/item/Item;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private static InteractionResult lapisworks$rememberChalkPlacement(Item item, UseOnContext context,
            Operation<InteractionResult> original, @Share("lapisworks$chalkPlaced") LocalIntRef placed) {
        var result = original.call(item, context);
        if (item instanceof ChalkItem && result.consumesAction()) {
            var block = context.getLevel().getBlockState(context.getClickedPos());
            placed.set(block.is(Lapisworks.GRAND_CHALK_CENTER.get()) ? 10 : 1);
        }
        return result;
    }

    // Placement listeners can veto after the item reports success.
    @Inject(method = "onPlaceItemIntoWorld", at = @At("RETURN"))
    private static void lapisworks$wearChalk(UseOnContext context, CallbackInfoReturnable<InteractionResult> result,
            @Share("lapisworks$chalkPlaced") LocalIntRef placed) {
        if (placed.get() == 0 || !result.getReturnValue().consumesAction()) return;
        if (context.getPlayer() instanceof ServerPlayer player && !player.hasInfiniteMaterials()) {
            context.getItemInHand().hurtAndBreak(placed.get(), player, context.getHand());
        }
    }
}

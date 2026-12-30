package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.utils.MediaHelper;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.blocks.MediaCondenser;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "at.petrak.hexcasting.common.casting.actions.spells.OpMakeBattery$Spell", remap = false)
public abstract class CraftMediaCondenser {
    @Shadow public abstract ItemEntity getItemEntity();
    @Shadow public abstract ItemStack getHandStack();
    @Shadow public abstract InteractionHand getHand();

    @WrapMethod(method = "cast")
    private void lapisworks$craftCondenser(CastingEnvironment env, Operation<Void> original) {
        var base = getHandStack();
        if (!base.is(Lapisworks.CONDENSER_BASE_ITEM.get())) {
            original.call(env);
            return;
        }

        var source = getItemEntity();
        if (!source.isAlive()) return;
        var remainder = source.getItem().copy();
        var media = MediaHelper.extractMedia(remainder, -1, true, false);
        if (media <= 0 || !env.replaceItem(stack -> stack == base, MediaCondenser.chargedItem(media), getHand())) return;

        source.setItem(remainder);
        if (remainder.isEmpty()) source.kill(env.getWorld());
    }
}

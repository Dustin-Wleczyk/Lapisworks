package com.luxof.lapisworks.mixin;

import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.items.WornNecklaces;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class TotemNecklaceProtection {
    @Inject(method = "checkTotemDeathProtection", at = @At("HEAD"), cancellable = true)
    private void lapisworks$heldNecklace(DamageSource source, CallbackInfoReturnable<Boolean> result) {
        var entity = (LivingEntity) (Object) this;
        if (!(entity.level() instanceof ServerLevel level) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        for (var hand : InteractionHand.values()) {
            var stack = entity.getItemInHand(hand);
            if (stack.isEmpty()) continue;
            if (stack.has(DataComponents.DEATH_PROTECTION)) return;
            if (stack.is(Lapisworks.TOTEM_NECKLACE.get()) && CommonHooks.onLivingUseTotem(entity, source, stack, hand)) {
                var used = stack.copy();
                stack.hurtAndBreak(1, entity, hand);
                lapisworks$reviveWithNecklace(level, entity, used);
                result.setReturnValue(true);
                return;
            }
        }
    }

    @Inject(method = "checkTotemDeathProtection", at = @At("RETURN"), cancellable = true)
    private void lapisworks$wornNecklace(DamageSource source, CallbackInfoReturnable<Boolean> result) {
        var entity = (LivingEntity) (Object) this;
        if (result.getReturnValue() || !(entity.level() instanceof ServerLevel level)
                || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var slot = WornNecklaces.find(entity, stack -> stack.is(Lapisworks.TOTEM_NECKLACE.get()));
        if (slot == null) return;
        var used = slot.stack();
        var next = used.copy();
        int damage = used.getDamageValue() + 1;
        next.setDamageValue(damage);
        slot.replaceIfCurrent(damage >= used.getMaxDamage() ? ItemStack.EMPTY : next);
        lapisworks$reviveWithNecklace(level, entity, used);
        result.setReturnValue(true);
    }

    @Unique
    private static void lapisworks$reviveWithNecklace(ServerLevel level, LivingEntity entity, ItemStack used) {
        if (entity instanceof ServerPlayer player) {
            player.awardStat(Stats.ITEM_USED.get(used.getItem()));
            CriteriaTriggers.USED_TOTEM.trigger(player, used);
            used.causeUseVibration(entity, GameEvent.ITEM_INTERACT_FINISH);
        }
        entity.setHealth(1);
        entity.removeAllEffects();
        level.broadcastEntityEvent(entity, (byte) 35);
    }
}

package com.luxof.lapisworks.items;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

import java.util.List;
import java.util.Optional;

public final class AmelIronSword extends AmelSword {
    private static final BlocksAttacks GUARD = new BlocksAttacks(0, 0,
            List.of(new BlocksAttacks.DamageReduction(90, Optional.empty(), 0, 1)),
            new BlocksAttacks.ItemDamageFunction(0, 1, 0), Optional.empty(), Optional.empty(), Optional.empty());

    public AmelIronSword(Properties properties) {
        super(properties.sword(ToolMaterial.IRON, 4, -2.4f).durability(500)
                .component(DataComponents.BLOCKS_ATTACKS, GUARD), Items.IRON_INGOT);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.getCooldowns().isOnCooldown(player.getItemInHand(hand))) return InteractionResult.FAIL;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof Player player && level instanceof ServerLevel) {
            player.getCooldowns().addCooldown(stack, 10);
        }
        return stack;
    }

    public static void onGuardDamage(LivingShieldBlockEvent event) {
        var guard = event.getEntity();
        var sword = guard.getUseItem();
        if (!event.getBlocked() || !(sword.getItem() instanceof AmelIronSword)
                || !(guard.level() instanceof ServerLevel level)) return;

        var source = event.getDamageSource();
        if (source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            event.setBlocked(false);
            return;
        }
        if (event.getBlockedDamage() <= 0) {
            event.setShieldDamage(0);
            return;
        }
        if (!(source.getDirectEntity() instanceof LivingEntity attacker)
                || !(source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                     || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.MACE_SMASH))) return;

        var weapon = attacker.getMainHandItem();
        boolean axe = weapon.is(ItemTags.AXES);
        if (guard.getTicksUsingItem() <= 5) {
            event.setShieldDamage(0);
            attacker.push(attacker.position().subtract(guard.position()).normalize().scale(1.5));
            boolean broke = false;
            if (!weapon.isEmpty()) {
                weapon.hurtAndBreak(axe ? 100 : 20, attacker, EquipmentSlot.MAINHAND);
                broke = weapon.isEmpty();
                sword.setDamageValue(Math.max(0, sword.getDamageValue() - (broke ? 100 : 20)));
                if (!broke && attacker instanceof Player player) player.getCooldowns().addCooldown(weapon, 40);
            }
            attacker.hurtServer(level, level.damageSources().indirectMagic(guard, guard), broke ? 6 : 3);
        } else if (axe) {
            event.setShieldDamage(20);
            guard.push(guard.position().subtract(attacker.position()).normalize().scale(2));
            if (guard instanceof Player player) player.getCooldowns().addCooldown(sword, 20);
            guard.stopUsingItem();
        }
    }
}

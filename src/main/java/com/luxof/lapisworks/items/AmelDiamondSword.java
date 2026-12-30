package com.luxof.lapisworks.items;

import at.petrak.hexcasting.api.casting.ParticleSpray;
import at.petrak.hexcasting.api.pigment.FrozenPigment;
import at.petrak.hexcasting.common.casting.actions.raycast.OpEntityRaycast;
import at.petrak.hexcasting.common.lib.HexItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public final class AmelDiamondSword extends AmelSword {
    private static final int REACH = 10;
    private static final int COOLDOWN_TICKS = 60;
    private static final int DURABILITY_FEE = 10;

    public AmelDiamondSword(Properties properties) {
        super(properties.sword(ToolMaterial.DIAMOND, 4, -2.4f), Items.DIAMOND);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var sword = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(sword)) return InteractionResult.FAIL;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        player.getCooldowns().addCooldown(sword, COOLDOWN_TICKS);
        sword.hurtAndBreak(DURABILITY_FEE, player, hand);
        var start = player.getEyePosition();
        var end = start.add(player.getLookAngle().scale(REACH));
        var hit = OpEntityRaycast.INSTANCE.getEntityHitResult(player, server, start, end, new AABB(start, end),
                entity -> entity.isAlive() && !entity.isSpectator(), REACH * REACH);
        if (hit != null) {
            var target = hit.getEntity();
            target.hurtServer(server, server.damageSources().magic(), 8);
            var blue = new FrozenPigment(new ItemStack(HexItems.DYE_PIGMENTS.get(DyeColor.BLUE).get()), Util.NIL_UUID);
            ParticleSpray.burst(target.position(), 3, 25).sprayParticles(server, blue);
        }
        return InteractionResult.CONSUME;
    }
}

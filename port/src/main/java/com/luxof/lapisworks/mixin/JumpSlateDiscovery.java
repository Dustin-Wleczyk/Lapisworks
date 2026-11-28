package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.casting.circles.CircleExecutionState;
import at.petrak.hexcasting.api.casting.circles.ICircleComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.luxof.lapisworks.blocks.JumpSlate;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashSet;
import java.util.Set;
import java.util.Stack;

@Mixin(CircleExecutionState.class)
public abstract class JumpSlateDiscovery {
    @WrapOperation(method = "createNew", at = @At(value = "INVOKE",
        target = "Lat/petrak/hexcasting/api/casting/circles/ICircleComponent;canEnterFromDirection"
            + "(Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;)Z"))
    private static boolean lapisworks$findJumpDestinations(
        ICircleComponent component, Direction incoming, BlockPos start, BlockState state, ServerLevel level,
        Operation<Boolean> original, @Local Stack<Pair<Direction, BlockPos>> pending,
        @Share("jumpSlateApproaches") LocalRef<Set<Pair<BlockPos, Direction>>> approaches
    ) {
        var accepted = original.call(component, incoming, start, state, level);
        if (!accepted || !(component instanceof JumpSlate slate)) return accepted;
        if (approaches.get() == null) approaches.set(new HashSet<>());
        if (!approaches.get().add(Pair.of(start, incoming))) return true;

        for (var direction : new Direction[]{incoming, incoming.getOpposite()}) {
            var heading = slate.landingDirection(direction);
            for (int distance = 1; distance <= JumpSlate.RANGE; distance++) {
                if (distance == 1 && direction == incoming && heading == incoming) continue;
                var target = start.relative(direction, distance);
                if (level.isOutsideBuildHeight(target)) break;
                var chunk = level.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4);
                if (chunk == null) continue;
                var destination = chunk.getBlockState(target);
                if (destination.getBlock() instanceof ICircleComponent exit
                    && exit.canEnterFromDirection(heading, target, destination, level)) {
                    pending.push(Pair.of(heading, target));
                }
            }
        }
        return true;
    }
}

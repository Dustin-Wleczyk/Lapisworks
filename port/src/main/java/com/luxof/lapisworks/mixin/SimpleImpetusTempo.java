package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.casting.circles.BlockEntityAbstractImpetus;
import at.petrak.hexcasting.api.casting.circles.CircleExecutionState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.luxof.lapisworks.blocks.SimpleImpetusEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockEntityAbstractImpetus.class, remap = false)
public abstract class SimpleImpetusTempo {
    @WrapOperation(method = {"startExecution", "tickExecution"}, at = @At(value = "INVOKE",
            target = "Lat/petrak/hexcasting/api/casting/circles/CircleExecutionState;getTickSpeed()I"), require = 2)
    private int lapisworks$useSimpleImpetusTempo(CircleExecutionState wave, Operation<Integer> original) {
        return (Object) this instanceof SimpleImpetusEntity ? 4 : original.call(wave);
    }
}

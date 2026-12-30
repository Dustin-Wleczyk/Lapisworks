package com.luxof.lapisworks.mixin;

import com.luxof.lapisworks.HistoricalBodilyEnhancements;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class LegacyBodilyEnhancements {
    @Unique
    private CompoundTag lapisworks$unconvertedBodilyEnhancements;

    @Inject(method = "load", at = @At("TAIL"))
    private void lapisworks$importBodilyEnhancements(ValueInput input, CallbackInfo info) {
        if ((Object) this instanceof LivingEntity living) {
            lapisworks$unconvertedBodilyEnhancements = HistoricalBodilyEnhancements.importFrom(living, input);
        }
    }

    @Inject(method = "saveWithoutId", at = @At("TAIL"))
    private void lapisworks$saveUnconvertedBodilyEnhancements(ValueOutput output, CallbackInfo info) {
        output.storeNullable(HistoricalBodilyEnhancements.UNCONVERTED, CompoundTag.CODEC,
            lapisworks$unconvertedBodilyEnhancements);
    }
}

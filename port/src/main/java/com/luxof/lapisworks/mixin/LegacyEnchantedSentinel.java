package com.luxof.lapisworks.mixin;

import com.luxof.lapisworks.EnchantedSentinels;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class LegacyEnchantedSentinel {
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void lapisworks$importSentinel(ValueInput input, CallbackInfo info) {
        EnchantedSentinels.importOriginal((ServerPlayer) (Object) this, input);
    }
}

package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.HexRegistries;
import at.petrak.hexcasting.api.casting.ActionRegistryEntry;
import at.petrak.hexcasting.api.casting.CastingRegistries;
import at.petrak.hexcasting.api.casting.PatternShapeMatch;
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.casting.math.HexDir;
import at.petrak.hexcasting.api.casting.math.HexPattern;
import at.petrak.hexcasting.common.casting.PatternRegistryManifest;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.luxof.lapisworks.NecklaceActions;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = PatternRegistryManifest.class, remap = false)
abstract class NecklaceDrawings {
    @Unique private static final HexPattern READ_DRAWING = HexPattern.fromAngleString("waaqqqqqe", HexDir.NORTH_WEST);
    @Unique private static final HexPattern WRITE_DRAWING = HexPattern.fromAngleString("wadeeeeeq", HexDir.NORTH_WEST);
    @Unique private static final ResourceKey<ActionRegistryEntry> LAPISWORKS_READ =
            ResourceKey.create(HexRegistries.ACTION, Identifier.parse("lapisworks:read_necklace"));
    @Unique private static final ResourceKey<ActionRegistryEntry> LAPISWORKS_WRITE =
            ResourceKey.create(HexRegistries.ACTION, Identifier.parse("lapisworks:write_necklace"));
    @Unique private static final ResourceKey<ActionRegistryEntry> HEXGLOOP_WRITE =
            ResourceKey.create(HexRegistries.ACTION, Identifier.parse("hexgloop:write_pendant"));
    @Unique private static final ResourceKey<ActionRegistryEntry> COMPLEXHEX_ACOSH =
            ResourceKey.create(HexRegistries.ACTION, Identifier.parse("complexhex:acosh"));

    @WrapMethod(method = "matchPattern")
    private static PatternShapeMatch lapisworks$selectNecklaceDrawing(HexPattern pattern, CastingEnvironment env,
            Operation<PatternShapeMatch> original) {
        var signature = pattern.getSignature();
        boolean read = signature.equals(READ_DRAWING.getSignature());
        boolean write = signature.equals(WRITE_DRAWING.getSignature());
        if (!read && !write) return original.call(pattern, env);
        if (NecklaceActions.hasOwnNecklace(env)) {
            return new PatternShapeMatch.Normal(read ? LAPISWORKS_READ : LAPISWORKS_WRITE);
        }
        var actions = CastingRegistries.active().actions().get();
        if (write && actions.get(HEXGLOOP_WRITE).isEmpty() && actions.get(COMPLEXHEX_ACOSH).isPresent()) {
            var key = NecklaceActions.hasIotaNecklace(env) ? LAPISWORKS_WRITE : COMPLEXHEX_ACOSH;
            return new PatternShapeMatch.Normal(key);
        }
        return original.call(pattern, env);
    }
}

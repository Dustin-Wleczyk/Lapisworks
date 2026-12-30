package com.luxof.lapisworks.mixin;

import at.petrak.hexcasting.api.HexRegistries;
import at.petrak.hexcasting.api.casting.ActionRegistryEntry;
import at.petrak.hexcasting.api.casting.CastingRegistries;
import at.petrak.hexcasting.api.casting.PatternShapeMatch;
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.casting.iota.PatternIota;
import at.petrak.hexcasting.api.casting.math.HexPattern;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.luxof.lapisworks.DiaryDrawings;
import com.luxof.lapisworks.blocks.SimpleImpetusEntity;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PatternIota.class, remap = false)
public abstract class SimpleImpetusDrawings {
    @Unique
    private static final ResourceKey<ActionRegistryEntry> EMPTY = ResourceKey.create(HexRegistries.ACTION,
            Identifier.parse("lapisworks:archon_of_meaninglessness"));

    @WrapOperation(method = "lookupAndOperate", at = @At(value = "INVOKE",
            target = "Lat/petrak/hexcasting/api/casting/CastingRegistries;match"
                    + "(Lat/petrak/hexcasting/api/casting/math/HexPattern;"
                    + "Lat/petrak/hexcasting/api/casting/eval/CastingEnvironment;)"
                    + "Lat/petrak/hexcasting/api/casting/PatternShapeMatch;"))
    private PatternShapeMatch lapisworks$notifySimpleImpetus(
            CastingRegistries registries, HexPattern pattern, CastingEnvironment env, Operation<PatternShapeMatch> original) {
        var matched = DiaryDrawings.restrict(original.call(registries, pattern, env), env);
        boolean valid = !(matched instanceof PatternShapeMatch.Nothing)
                && (!(matched instanceof PatternShapeMatch.PerWorld world) || world.certain);
        return SimpleImpetusEntity.hearPattern(env, pattern, valid) ? new PatternShapeMatch.Normal(EMPTY) : matched;
    }
}

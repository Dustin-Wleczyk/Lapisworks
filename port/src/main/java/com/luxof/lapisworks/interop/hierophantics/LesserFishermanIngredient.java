package com.luxof.lapisworks.interop.hierophantics;

import at.petrak.hexcasting.common.recipe.ingredient.brainsweep.BrainsweepeeIngredientType;
import at.petrak.hexcasting.common.recipe.ingredient.brainsweep.VillagerIngredient;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.Level;

import java.util.List;

public final class LesserFishermanIngredient extends VillagerIngredient {
    public static final LesserFishermanIngredient INSTANCE = new LesserFishermanIngredient();

    private LesserFishermanIngredient() {
        super(null, null, 3);
    }

    @Override
    public boolean test(Entity entity, ServerLevel level) {
        return entity instanceof Villager villager && villager.getVillagerData().profession().is(VillagerProfession.FISHERMAN)
                && villager.getVillagerData().level() >= 3 && villager.getVillagerData().level() < 5;
    }

    @Override public Component getName() {
        return Component.translatable("mishaps.lapisworks.descs.chariot_lesser_fisherman");
    }

    @Override public String getSomeKindOfReasonableIDForEmi() { return "lapisworks_lesser_fisherman"; }

    @Override public List<Entity> exampleEntities(Level level) {
        return new VillagerIngredient(level.registryAccess().getOrThrow(VillagerProfession.FISHERMAN), null, 3)
                .exampleEntities(level).stream().peek(entity -> {
                    var villager = (Villager) entity;
                    villager.setVillagerData(villager.getVillagerData().withLevel(3));
                }).toList();
    }

    @Override public BrainsweepeeIngredientType<?> getType() { return Chariot.LESSER_FISHERMAN.get(); }

    public static final class Type implements BrainsweepeeIngredientType<LesserFishermanIngredient> {
        @Override public MapCodec<LesserFishermanIngredient> codec() { return MapCodec.unit(INSTANCE); }
        @Override public StreamCodec<RegistryFriendlyByteBuf, LesserFishermanIngredient> streamCodec() {
            return StreamCodec.unit(INSTANCE);
        }
    }
}

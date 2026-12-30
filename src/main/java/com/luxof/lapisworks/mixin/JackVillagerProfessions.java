package com.luxof.lapisworks.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.luxof.lapisworks.Lapisworks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Villager.class)
public abstract class JackVillagerProfessions {
    @Unique
    private boolean lapisworks$readingSave;

    @WrapMethod(method = "readAdditionalSaveData")
    private void lapisworks$readLegacyVillagerData(ValueInput input, Operation<Void> original) {
        lapisworks$readingSave = true;
        try {
            original.call(input);
        } finally {
            lapisworks$readingSave = false;
        }
        var data = ((Villager) (Object) this).getPersistentData();
        if (!data.contains("defaultXpForProfessionMap")) {
            input.read("defaultXpForProfessionMap", CompoundTag.CODEC)
                    .ifPresent(careers -> data.put("defaultXpForProfessionMap", careers));
        }
        var used = input.getDoubleOr("LAPISWORKS_MIND_USED", 0);
        if (used > 0 && !data.contains("LAPISWORKS_MIND_USED")) {
            data.putDouble("LAPISWORKS_MIND_USED", Math.min(used, 100.0));
        }
        var recovery = input.getIntOr("LAPISWORKS_MIND_HEAL_COOLDOWN", 0);
        if (recovery > 0 && !data.contains("LAPISWORKS_MIND_HEAL_COOLDOWN")) {
            data.putInt("LAPISWORKS_MIND_HEAL_COOLDOWN", recovery);
        }
    }

    @ModifyVariable(method = "setVillagerData", at = @At("HEAD"), argsOnly = true)
    private VillagerData lapisworks$restoreExperienceForProfession(VillagerData updated) {
        var villager = (Villager) (Object) this;
        if (lapisworks$readingSave || !(villager.level() instanceof ServerLevel) || updated.type().value() != Lapisworks.JACK.get()
                || villager.getVillagerData().profession().equals(updated.profession())) {
            return updated;
        }
        var profession = updated.profession();
        if (profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
            villager.setVillagerXp(0);
            return updated.withLevel(1);
        }
        var key = profession.unwrapKey().orElse(null);
        if (key == null) return updated;

        var persistent = villager.getPersistentData();
        var careers = persistent.getCompound("defaultXpForProfessionMap").orElseGet(CompoundTag::new);
        var id = key.identifier().toString();
        int xp = careers.getIntOr(id, -1);
        if (xp < 0) {
            xp = 45 + villager.getRandom().nextInt(30);
            careers.putInt(id, xp);
            persistent.put("defaultXpForProfessionMap", careers);
        }
        villager.setVillagerXp(xp);
        int level = 1;
        while (VillagerData.canLevelUp(level) && xp >= VillagerData.getMaxXpPerLevel(level)) level++;
        return updated.withLevel(level);
    }
}

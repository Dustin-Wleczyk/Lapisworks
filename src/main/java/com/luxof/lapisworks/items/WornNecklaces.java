package com.luxof.lapisworks.items;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class WornNecklaces {
    private WornNecklaces() {}

    @Nullable
    public static Slot find(LivingEntity entity, Predicate<ItemStack> matches) {
        if (!ModList.get().isLoaded("curios")) return null;
        return Provider.find(entity, matches);
    }

    public record Slot(ItemStack stack, Supplier<ItemStack> current, Consumer<ItemStack> replace) {
        public void replaceIfCurrent(ItemStack replacement) {
            if (current.get() == stack) replace.accept(replacement);
        }
    }

    private static final class Provider {
        @Nullable
        private static Slot find(LivingEntity entity, Predicate<ItemStack> matches) {
            var inventory = top.theillusivec4.curios.api.CuriosApi.getCuriosInventoryOrNull(entity);
            if (inventory == null) return null;
            var slot = inventory.getCurios().get("necklace");
            if (slot == null) return null;
            var stacks = slot.getStacks();
            for (int index = 0; index < stacks.getSlots(); index++) {
                var stack = stacks.getStackInSlot(index);
                if (stack.isEmpty() || !matches.test(stack)) continue;
                int found = index;
                return new Slot(stack, () -> stacks.getStackInSlot(found),
                        next -> inventory.setEquippedCurio("necklace", found, next));
            }
            return null;
        }
    }
}

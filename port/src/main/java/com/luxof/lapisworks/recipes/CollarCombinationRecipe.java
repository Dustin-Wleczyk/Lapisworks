package com.luxof.lapisworks.recipes;

import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.items.Collar;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.LinkedHashSet;
import java.util.List;

public final class CollarCombinationRecipe extends CustomRecipe {
    public static final RecipeSerializer<CollarCombinationRecipe> SERIALIZER = new RecipeSerializer<>(
            CraftingBookCategory.CODEC.optionalFieldOf("category", CraftingBookCategory.MISC)
                    .xmap(CollarCombinationRecipe::new, CollarCombinationRecipe::category),
            CraftingBookCategory.STREAM_CODEC.map(CollarCombinationRecipe::new, CollarCombinationRecipe::category).cast());

    private final CraftingBookCategory category;

    private CollarCombinationRecipe(CraftingBookCategory category) {
        this.category = category;
    }

    @Override public CraftingBookCategory category() { return category; }
    @Override public RecipeSerializer<CollarCombinationRecipe> getSerializer() { return SERIALIZER; }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        ItemStack collar = ItemStack.EMPTY;
        for (var stack : input.items()) {
            if (!stack.is(Lapisworks.COLLAR.get())) continue;
            if (!collar.isEmpty()) return ItemStack.EMPTY;
            collar = stack;
        }
        if (collar.isEmpty() || input.ingredientCount() < 2) return ItemStack.EMPTY;
        var additions = new LinkedHashSet<>(Collar.additions(collar));
        for (var stack : input.items()) {
            if (stack.isEmpty() || stack.is(Lapisworks.COLLAR.get())) continue;
            var addition = Collar.additionFor(stack);
            if (addition == null || !additions.add(addition)) return ItemStack.EMPTY;
        }
        var result = collar.copyWithCount(1);
        result.set(Lapisworks.COLLAR_ADDITIONS.get(), List.copyOf(additions));
        return result;
    }
}

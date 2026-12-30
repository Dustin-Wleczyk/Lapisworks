package com.luxof.lapisworks.blocks;

import at.petrak.hexcasting.common.lib.HexItems;
import com.luxof.lapisworks.Lapisworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.BrewingInput;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.PotionIngredient;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.event.EventHooks;

public final class EnchantedBreweryEntity extends BaseContainerBlockEntity {
    public static final int BREW_TICKS = 200;
    public static final int FUEL_USES = 15;
    static final int INGREDIENT = 3;
    static final int FUEL = 4;
    static final int DUST = 5;
    static final int SIZE = 6;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int remaining;
    private int fuel;
    private ItemStack brewingIngredient = ItemStack.EMPTY;
    private final RecipeManager.CachedCheck<BrewingInput, BrewingRecipe> recipes = RecipeManager.createCheck(RecipeType.BREWING);

    public EnchantedBreweryEntity(BlockPos pos, BlockState state) {
        super(Lapisworks.ENCHANTED_BREWERY_ENTITY.get(), pos, state);
    }

    public void tick(ServerLevel level) {
        var ingredient = items.get(INGREDIENT);
        boolean brewable = !ingredient.isEmpty() && canBrew(level, ingredient);
        if (remaining > 0) {
            if (!brewable || !ItemStack.isSameItemSameComponents(brewingIngredient, ingredient)) {
                remaining = 0;
                brewingIngredient = ItemStack.EMPTY;
            } else if (--remaining == 0) {
                brew(level);
                brewingIngredient = ItemStack.EMPTY;
            }
            setChanged();
        } else if (brewable) {
            var powder = items.get(FUEL);
            if (fuel == 0 && powder.is(Items.BLAZE_POWDER)) {
                powder.shrink(1);
                fuel = FUEL_USES;
                setChanged();
            }
            var dust = items.get(DUST);
            if (fuel > 0 && dust.is(HexItems.AMETHYST_DUST.get())) {
                fuel--;
                dust.shrink(1);
                remaining = BREW_TICKS;
                brewingIngredient = ingredient.copyWithCount(1);
                setChanged();
            }
        }
    }

    private boolean canBrew(ServerLevel level, ItemStack ingredient) {
        for (int i = 0; i < INGREDIENT; i++) {
            var vessel = items.get(i);
            if (!vessel.isEmpty() && recipes.getRecipeFor(new BrewingInput(vessel, ingredient), level).isPresent()) return true;
        }
        return false;
    }

    private void brew(ServerLevel level) {
        if (EventHooks.onPotionAttemptBrew(items)) return;
        var ingredient = items.get(INGREDIENT);
        if (ingredient.isEmpty() || !canBrew(level, ingredient)) return;
        for (int i = 0; i < INGREDIENT; i++) {
            var vessel = items.get(i);
            if (vessel.isEmpty()) continue;
            var input = new BrewingInput(vessel, ingredient);
            var recipe = recipes.getRecipeFor(input, level);
            if (recipe.isPresent()) items.set(i, recipe.get().value().assemble(input));
        }
        EventHooks.onPotionBrewed(items);
        var remainder = ingredient.getCraftingRemainder();
        ingredient.shrink(1);
        if (remainder != null) {
            if (ingredient.isEmpty()) items.set(INGREDIENT, remainder.create());
            else Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), remainder.create());
        }
        level.levelEvent(1035, worldPosition, 0);
    }

    static boolean fits(int slot, ItemStack stack, RecipeAccess rules) {
        return switch (slot) {
            case INGREDIENT -> rules.propertySet(RecipePropertySet.BREWING_REAGENTS).test(stack);
            case FUEL -> stack.is(Items.BLAZE_POWDER);
            case DUST -> stack.is(HexItems.AMETHYST_DUST.get());
            default -> PotionIngredient.isPotionInput(stack, rules);
        };
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return level != null && fits(slot, stack, level.recipeAccess());
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("gui.lapisworks.enchbrewer.name");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        ContainerData data = new SimpleContainerData(2) {
            @Override
            public int get(int index) {
                return index == 0 ? remaining : fuel;
            }
        };
        return new EnchantedBreweryMenu(id, inventory, this, data);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("LapisworksBrewTicks", remaining);
        output.putInt("LapisworksFuelUses", fuel);
        if (!brewingIngredient.isEmpty()) output.store("LapisworksBrewIngredient", ItemStack.CODEC, brewingIngredient);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        fuel = Mth.clamp(input.getIntOr("LapisworksFuelUses", 0), 0, FUEL_USES);
        brewingIngredient = input.read("LapisworksBrewIngredient", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        remaining = brewingIngredient.isEmpty() ? 0 : Mth.clamp(input.getIntOr("LapisworksBrewTicks", 0), 0, BREW_TICKS);
    }
}

package com.luxof.lapisworks.blocks;

import com.luxof.lapisworks.Lapisworks;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;

public final class EnchantedBreweryMenu extends AbstractContainerMenu {
    private final Container brewery;
    private final ContainerData data;

    public EnchantedBreweryMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(EnchantedBreweryEntity.SIZE), new SimpleContainerData(2));
    }

    public EnchantedBreweryMenu(int id, Inventory inventory, Container brewery, ContainerData data) {
        super(Lapisworks.ENCHANTED_BREWERY_MENU.get(), id);
        this.brewery = brewery;
        this.data = data;
        addBrewerySlot(inventory, 0, 56, 57);
        addBrewerySlot(inventory, 1, 79, 64);
        addBrewerySlot(inventory, 2, 102, 57);
        addBrewerySlot(inventory, EnchantedBreweryEntity.INGREDIENT, 79, 17);
        addBrewerySlot(inventory, EnchantedBreweryEntity.FUEL, 79, 45);
        addBrewerySlot(inventory, EnchantedBreweryEntity.DUST, 56, 31);
        addDataSlots(data);
        addStandardInventorySlots(inventory, 8, 84);
    }

    private void addBrewerySlot(Inventory inventory, int index, int x, int y) {
        boolean potion = index < EnchantedBreweryEntity.INGREDIENT;
        addSlot(new Slot(brewery, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return EnchantedBreweryEntity.fits(index, stack, inventory.player.level().recipeAccess());
            }

            @Override
            public int getMaxStackSize() {
                return potion ? 1 : super.getMaxStackSize();
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                var contents = stack.get(DataComponents.POTION_CONTENTS);
                if (potion && contents != null && player instanceof ServerPlayer serverPlayer) {
                    EventHooks.onPlayerBrewedPotion(player, stack);
                    CriteriaTriggers.BREWED_POTION.trigger(serverPlayer, contents);
                }
                super.onTake(player, stack);
            }
        });
    }

    @Override
    public boolean stillValid(Player player) {
        return brewery.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var moving = slot.getItem();
        var original = moving.copy();
        boolean transferred = index < EnchantedBreweryEntity.SIZE
            ? moveItemStackTo(moving, EnchantedBreweryEntity.SIZE, slots.size(), true)
            : moveItemStackTo(moving, 0, EnchantedBreweryEntity.SIZE, false);
        if (!transferred) return ItemStack.EMPTY;
        if (moving.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, original);
        return original;
    }

    public int remaining() {
        return data.get(0);
    }

    public int fuel() {
        return data.get(1);
    }
}

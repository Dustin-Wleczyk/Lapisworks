package com.luxof.lapisworks.items;

import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.item.IotaHolderItem;
import at.petrak.hexcasting.common.lib.HexDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.function.Consumer;

public final class FocusNecklace extends Item implements IotaHolderItem {
    public FocusNecklace(Properties props) {
        super(props.stacksTo(1));
    }

    @Override
    public boolean writeable(ItemStack stack) {
        return true;
    }

    @Override
    public boolean canWrite(ItemStack stack, @Nullable Iota datum) {
        return true;
    }

    @Override
    public void writeDatum(ItemStack stack, @Nullable Iota datum) {
        if (datum == null) stack.remove(HexDataComponents.IOTA_HOLDER_IOTA.get());
        else stack.set(HexDataComponents.IOTA_HOLDER_IOTA.get(), datum);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        var lines = new ArrayList<Component>();
        IotaHolderItem.appendHoverText(this, stack, lines, flag);
        lines.forEach(tooltip);
    }
}

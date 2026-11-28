package com.luxof.lapisworks.items;

import com.luxof.lapisworks.Lapisworks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public abstract class AmelSword extends Item {
    private final Item repairMaterial;

    protected AmelSword(Properties properties, Item repairMaterial) {
        super(properties);
        this.repairMaterial = repairMaterial;
    }

    public boolean acceptsRepair(ItemStack sword, ItemStack reagent) {
        if (sword.getDamageValue() * 10 < sword.getMaxDamage() * 9) {
            return reagent.is(Lapisworks.getAmelItemTag());
        }
        return reagent.is(repairMaterial);
    }
}

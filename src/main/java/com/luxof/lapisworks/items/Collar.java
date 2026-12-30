package com.luxof.lapisworks.items;

import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.casting.iota.NullIota;
import at.petrak.hexcasting.api.item.IotaHolderItem;
import at.petrak.hexcasting.common.lib.HexDataComponents;
import at.petrak.hexcasting.common.lib.HexItems;
import com.luxof.lapisworks.Lapisworks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class Collar extends Item implements IotaHolderItem {
    public static final Identifier BELL = Identifier.parse("lapisworks:collar/bell");
    public static final Identifier FOCUS = Identifier.parse("lapisworks:collar/focus");
    public static final Identifier STEALTH = Identifier.parse("lapisworks:collar/stealth");

    public Collar(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static List<Identifier> additions(ItemStack stack) {
        return stack.getOrDefault(Lapisworks.COLLAR_ADDITIONS.get(), List.of());
    }

    public static boolean hasFocus(ItemStack stack) {
        return stack.is(Lapisworks.COLLAR.get()) && additions(stack).contains(FOCUS);
    }

    @Nullable
    public static Identifier additionFor(ItemStack reagent) {
        if (reagent.is(Items.GOLD_INGOT)) return BELL;
        if (reagent.is(HexItems.FOCUS.get())) return FOCUS;
        if (reagent.is(HexItems.CHARGED_AMETHYST.get())) return STEALTH;
        return null;
    }

    @Nullable
    @Override
    public Iota readIota(ItemStack stack) {
        return hasFocus(stack) ? IotaHolderItem.super.readIota(stack) : null;
    }

    @Override
    public Iota emptyIota(ItemStack stack) {
        return hasFocus(stack) ? new NullIota() : null;
    }

    @Override
    public boolean writeable(ItemStack stack) {
        return hasFocus(stack);
    }

    @Override
    public boolean canWrite(ItemStack stack, @Nullable Iota datum) {
        return hasFocus(stack);
    }

    @Override
    public void writeDatum(ItemStack stack, @Nullable Iota datum) {
        if (!hasFocus(stack)) return;
        if (datum == null) stack.remove(HexDataComponents.IOTA_HOLDER_IOTA.get());
        else stack.set(HexDataComponents.IOTA_HOLDER_IOTA.get(), datum);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        for (var addition : additions(stack)) {
            if (addition.equals(BELL)) tooltip.accept(Component.translatable("tooltips.lapisworks.collar.added_items.bell"));
            else if (addition.equals(STEALTH)) tooltip.accept(Component.translatable("tooltips.lapisworks.collar.added_items.stealth"));
        }
        if (hasFocus(stack)) {
            var lines = new ArrayList<Component>();
            IotaHolderItem.appendHoverText(this, stack, lines, flag);
            lines.forEach(tooltip);
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!context.getLevel().getBlockState(context.getClickedPos()).is(Blocks.WATER_CAULDRON)) {
            return InteractionResult.PASS;
        }
        if (!context.getLevel().isClientSide()) context.getItemInHand().remove(DataComponents.DYED_COLOR);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        var addition = additionFor(player.getItemInHand(otherHand(hand)));
        if (addition == null || !additions(stack).contains(addition)) return InteractionResult.PASS;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
        if (!(world instanceof ServerLevel server)) return stack;
        var material = user.getItemInHand(otherHand(user.getUsedItemHand()));
        var addition = additionFor(material);
        var present = new ArrayList<>(additions(stack));
        if (!present.remove(addition)) return stack;
        if (material.getCount() < material.getMaxStackSize()) material.grow(1);
        else user.spawnAtLocation(server, new ItemStack(material.getItem()));
        if (present.isEmpty()) stack.remove(Lapisworks.COLLAR_ADDITIONS.get());
        else stack.set(Lapisworks.COLLAR_ADDITIONS.get(), List.copyOf(present));
        if (FOCUS.equals(addition)) stack.remove(HexDataComponents.IOTA_HOLDER_IOTA.get());
        return stack;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 20;
    }

    private static InteractionHand otherHand(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }
}

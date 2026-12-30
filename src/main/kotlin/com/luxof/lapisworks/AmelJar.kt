package com.luxof.lapisworks

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.level.Level
import java.util.function.Consumer

class AmelJar @JvmOverloads constructor(properties: Properties, private val capacity: Int = CAPACITY) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResult {
        val jar = player.getItemInHand(hand)
        val otherHand = if (hand == InteractionHand.MAIN_HAND) InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND
        val other = player.getItemInHand(otherHand)
        val stored = amount(jar)

        if (player.isShiftKeyDown) {
            if (!other.isEmpty && !other.`is`(Lapisworks.amelTag)) return InteractionResult.FAIL
            val capacity = if (other.isEmpty) Lapisworks.AMEL.get().defaultMaxStackSize else other.maxStackSize - other.count
            val taken = minOf(stored, capacity)
            if (taken == 0) return InteractionResult.PASS
            if (!level.isClientSide) {
                if (other.isEmpty) player.setItemInHand(otherHand, ItemStack(Lapisworks.AMEL.get(), taken))
                else other.grow(taken)
                setAmount(jar, stored - taken)
            }
        } else {
            if (!other.`is`(Lapisworks.amelTag)) return InteractionResult.FAIL
            val taken = minOf(other.count, capacity - stored)
            if (taken == 0) return InteractionResult.PASS
            if (!level.isClientSide) {
                other.shrink(taken)
                setAmount(jar, stored + taken)
            }
        }
        return InteractionResult.SUCCESS
    }

    override fun appendHoverText(stack: ItemStack, context: TooltipContext, display: TooltipDisplay,
        output: Consumer<Component>, flag: TooltipFlag) {
        output.accept(Component.translatable("tooltips.lapisworks.amel_jar.pre").withStyle(ChatFormatting.DARK_PURPLE)
            .append(Component.literal(amount(stack).toString()).withStyle(ChatFormatting.BLUE)))
    }

    companion object {
        const val CAPACITY = 256
        const val ENERGY_CONTAINER_CAPACITY = 1_024

        internal fun amount(stack: ItemStack): Int {
            val jar = stack.item as? AmelJar ?: return 0
            return stack.getOrDefault(Lapisworks.AMEL_AMOUNT.get(), 0).coerceIn(0, jar.capacity)
        }

        internal fun setAmount(stack: ItemStack, amount: Int) {
            val jar = stack.item as? AmelJar ?: return
            stack.set(Lapisworks.AMEL_AMOUNT.get(), amount.coerceIn(0, jar.capacity))
        }
    }
}

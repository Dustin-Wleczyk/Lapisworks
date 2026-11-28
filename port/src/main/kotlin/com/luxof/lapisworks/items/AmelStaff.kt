package com.luxof.lapisworks.items

import at.petrak.hexcasting.common.items.ItemStaff
import at.petrak.hexcasting.common.lib.HexAttributes
import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.component.DataComponents
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EquipmentSlotGroup
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.ItemAttributeModifiers
import net.minecraft.world.level.Level

class AmelStaff(properties: Item.Properties, private val incomplete: Boolean) : ItemStaff(
    properties.stacksTo(1)
        .attributes(ItemAttributeModifiers.builder().add(HexAttributes.GRID_ZOOM,
            AttributeModifier(Lapisworks.id("amel_staff_zoom"), if (incomplete) 0.35 else 0.20,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE), EquipmentSlotGroup.HAND).build())
        .let { if (incomplete) it.durability(200) else it },
) {
    override fun use(world: Level, player: Player, hand: InteractionHand): InteractionResult {
        val result = super.use(world, player, hand)
        if (incomplete && world is ServerLevel && result.consumesAction()) {
            val stack = player.getItemInHand(hand)
            if (stack.item === this) {
                val before = infused(stack)
                stack.hurtAndBreak(1, player, hand)
                if (!stack.isEmpty) stack.set(Lapisworks.INFUSED_AMEL.get(), minOf(before, remainingAmel(stack)))
            }
        }
        return result
    }

    companion object {
        private const val DURABILITY_PER_AMEL = 20

        fun infused(stack: ItemStack): Int {
            val component = stack.get(Lapisworks.INFUSED_AMEL.get())
            val legacy = stack.get(DataComponents.CUSTOM_DATA)?.copyTag()
                ?.getIntOr("lapisworks:infused_amel", 0) ?: 0
            return minOf(component ?: legacy, remainingAmel(stack)).coerceAtLeast(0)
        }

        fun remember(stack: ItemStack, amount: Int) {
            stack.set(Lapisworks.INFUSED_AMEL.get(), amount)
            if (stack.item is AmelStaff && stack.isDamageableItem) {
                stack.damageValue = stack.maxDamage - minOf(amount, stack.maxDamage / DURABILITY_PER_AMEL) * DURABILITY_PER_AMEL
            }
        }

        private fun remainingAmel(stack: ItemStack) = if (stack.isDamageableItem)
            (stack.maxDamage - stack.damageValue) / DURABILITY_PER_AMEL else Int.MAX_VALUE
    }
}

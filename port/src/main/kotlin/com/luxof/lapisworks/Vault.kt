package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.ItemStack
import java.util.Collections
import java.util.IdentityHashMap

/** The native hands and hotbar scopes used by the current standalone recipes. */
internal class Vault(private val env: CastingEnvironment) {
    private val player get() = env.castingEntity as? ServerPlayer

    fun drain(amount: Int, simulate: Boolean, jar: Boolean, test: (ItemStack) -> Boolean): Int {
        val owner = player
        if (owner?.isCreative == true) return amount
        val seen = Collections.newSetFromMap(IdentityHashMap<ItemStack, Boolean>())
        val stacks = sequence {
            for (held in env.primaryStacks) yield(held.stack())
            if (owner != null) {
                yield(owner.getItemInHand(InteractionHand.MAIN_HAND))
                yield(owner.getItemInHand(InteractionHand.OFF_HAND))
                for (slot in 0 until 9) yield(owner.inventory.getItem(slot))
            }
        }
        var remaining = amount
        for (stack in stacks) {
            if (stack.isEmpty || !seen.add(stack)) continue
            val fromJar = jar && stack.item is AmelJar
            if (!fromJar && !test(stack)) continue
            val taken = minOf(remaining, if (fromJar) AmelJar.amount(stack) else stack.count)
            if (!simulate && taken != 0) {
                if (fromJar) AmelJar.setAmount(stack, AmelJar.amount(stack) - taken) else stack.shrink(taken)
            }
            remaining -= taken
            if (remaining == 0) break
        }
        return amount - remaining
    }
}

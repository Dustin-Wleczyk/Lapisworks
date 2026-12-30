package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.misc.MediaConstants
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantment
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.enchantment.ItemEnchantments

object AmelEnchantedBooks {
    internal val defaultLimits = listOf("minecraft:channeling=1", "minecraft:mending=1", "minecraft:infinity=1",
        "minecraft:binding_curse=1", "minecraft:vanishing_curse=1", "minecraft:flame=1", "minecraft:multishot=1",
        "minecraft:piercing=10", "minecraft:silk_touch=1")

    internal fun parseLimit(value: String): Pair<Identifier, Int>? {
        val fields = value.split('=', limit = 2)
        val id = Identifier.tryParse(fields.first()) ?: return null
        val limit = fields.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
        return id to limit
    }

    @JvmStatic fun limit(enchantment: Holder<Enchantment>): Int {
        val id = enchantment.unwrapKey().orElse(null)?.identifier()
        return Lapisworks.overenchantLimits.get().asSequence().mapNotNull(::parseLimit)
            .lastOrNull { it.first == id }?.second
            ?: (Lapisworks.overenchantMultiplier.get() * enchantment.value().maxLevel).coerceAtMost(255)
    }

    internal fun isBook(stack: ItemStack) =
        stack.`is`(Items.ENCHANTED_BOOK) || stack.`is`(Lapisworks.SUPER_ENCHANTED_BOOK.get())

    private fun enchants(stack: ItemStack): ItemEnchantments =
        stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY)

    internal fun mold(stack: ItemStack): ItemStack {
        val special = Lapisworks.SUPER_ENCHANTED_BOOK.get()
        if (stack.`is`(Items.ENCHANTED_BOOK)) return stack.transmuteCopy(special)
        if (enchants(stack).entrySet().any { it.intValue > it.key.value().maxLevel }) {
            throw MishapBadOffhandItem(stack, Component.translatable("mishap.lapisworks.book_mold_overlevel"))
        }
        return stack.transmuteCopy(Items.ENCHANTED_BOOK)
    }

    internal fun enhance(env: CastingEnvironment, requested: Int): SpellAction.Result {
        val held = env.getHeldItemToOperateOn(::isBook) ?: throw MishapBadOffhandItem.of(null, "lapisworks.imbueable")
        val input = held.stack()
        val enchantments = enchants(input)
        val entry = enchantments.entrySet().singleOrNull()
            ?: throw MishapBadOffhandItem(input, Component.translatable("mishaps.lapisworks.descs.oneench_enchbook"))
        val enchantment = entry.key
        val level = entry.intValue
        val limit = limit(enchantment)
        if (level >= limit) {
            throw MishapBadOffhandItem(input, Component.translatable("mishaps.lapisworks.descs.not_too_overenchanted_book",
                Enchantment.getFullname(enchantment, limit)))
        }
        val required = 20 * level
        val vault = Vault(env)
        val isAmel: (ItemStack) -> Boolean = { it.`is`(Lapisworks.amelTag) }
        if (requested < required || vault.drain(required, true, true, isAmel) < required) {
            throw MissingReagent(ItemStack(Lapisworks.AMEL.get()).hoverName, required)
        }
        val promoted = level + 1
        val output = input.transmuteCopy(if (promoted > enchantment.value().maxLevel)
            Lapisworks.SUPER_ENCHANTED_BOOK.get() else input.item)
        EnchantmentHelper.updateEnchantments(output) { it.set(enchantment, promoted) }
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (vault.drain(required, true, true, isAmel) < required) return
                if (env.replaceItem({ it === input && enchants(it) == enchantments }, output, held.hand()))
                    vault.drain(required, false, true, isAmel)
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT * 5,
            listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 20)))
    }
}

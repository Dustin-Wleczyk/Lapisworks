package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getPositiveInt
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.casting.mishaps.MishapDisallowedSpell
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.TreeList
import com.luxof.lapisworks.items.AmelStaff
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.Containers
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.crafting.SingleRecipeInput

internal object ImbueLapis : SpellAction {
    override val argc = 0
    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val held = env.getHeldItemToOperateOn { it.`is`(Items.LAPIS_LAZULI) }
            ?: throw MishapBadOffhandItem.of(null, "lapis_lazuli")
        val input = held.stack()
        val count = input.count
        val requireShards = Lapisworks.imbueUsesShards.get()
        val vault = Vault(env)
        if (requireShards && vault.drain(count, true, false) { it.`is`(Items.AMETHYST_SHARD) } < count) {
            throw MissingReagent(ItemStack(Items.AMETHYST_SHARD).hoverName, count)
        }
        return SpellAction.Result(spell { cast ->
            if (requireShards && vault.drain(count, true, false) { it.`is`(Items.AMETHYST_SHARD) } < count)
                return@spell
            if (cast.replaceItem({ it === input && it.count == count }, ItemStack(Lapisworks.AMEL.get(), count), held.hand())
                && requireShards) {
                vault.drain(count, false, false) { it.`is`(Items.AMETHYST_SHARD) }
            }
        }, MediaConstants.SHARD_UNIT * count, listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 10 + count)))
    }
}

internal object ReclaimAmethyst : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        if (!Lapisworks.imbueUsesShards.get()) {
            throw MishapDisallowedSpell("disallowed", Lapisworks.id("reclaim_ameth"))
        }
        val held = env.getHeldItemToOperateOn { it.`is`(Lapisworks.amelTag) }
            ?: throw MishapBadOffhandItem.of(ItemStack.EMPTY, "lapisworks.amel")
        val original = held.stack()
        val count = original.count
        val shards = ItemStack(Items.AMETHYST_SHARD)
        val inHand = minOf(shards.maxStackSize, 2 * count)
        shards.count = inHand
        return SpellAction.Result(spell { cast ->
            if (!cast.replaceItem({ it === original && it.count == count }, shards, held.hand())) return@spell
            var overflow = 2 * count - inHand
            val spawned = mutableListOf<ItemEntity>()
            val pos = cast.mishapSprayPos()
            while (overflow > 0) {
                val dropCount = minOf(overflow, shards.maxStackSize)
                val stack = ItemStack(Items.AMETHYST_SHARD, dropCount)
                val drop = ItemEntity(cast.world, pos.x, pos.y, pos.z, stack)
                if (!cast.world.addFreshEntity(drop)) {
                    spawned.forEach(ItemEntity::discard)
                    cast.replaceItem({ it === shards }, original, held.hand())
                    return@spell
                }
                spawned.add(drop)
                overflow -= dropCount
            }
        }, MediaConstants.SHARD_UNIT, listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 10 + count)))
    }
}

internal object ImbueAmel : SpellAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val requested = args.getPositiveInt(0, argc)
        if (requested == 0) return SpellAction.Result(spell {}, 0, emptyList())

        val recipes = env.world.recipeAccess().recipeMap()
        val match = env.primaryStacks.firstNotNullOfOrNull { hand ->
            recipes.getRecipesFor(Lapisworks.recipeType.get(), SingleRecipeInput(hand.stack()), env.world)
                .findFirst().orElse(null)?.let { hand to it.value() }
        } ?: return TotemNecklaceRepair.enhance(env, requested) ?: AmelEnchantedBooks.enhance(env, requested)
        val (held, recipe) = match
        val input = held.stack()
        val alreadyInfused = if (recipe.isPartial(input)) AmelStaff.infused(input).coerceAtMost(recipe.cost - 1) else 0
        val remainingCost = recipe.cost - alreadyInfused
        val count = minOf(input.count, requested / remainingCost)
        val partialBudget = if (recipe.partial.isPresent && count < input.count) requested % remainingCost else 0
        val reagent = count * remainingCost + partialBudget
        val vault = Vault(env)
        val isAmel: (ItemStack) -> Boolean = { it.`is`(Lapisworks.amelTag) }
        if (reagent == 0 || vault.drain(reagent, true, true, isAmel) < reagent)
            throw MissingReagent(ItemStack(Lapisworks.AMEL.get()).hoverName, maxOf(reagent, recipe.cost))

        val inputCount = input.count
        val outputs = List(count) { recipe.finish(input) }.toMutableList()
        if (partialBudget > 0) {
            val partial = input.transmuteCopy(recipe.partial.get().value(), 1)
            AmelStaff.remember(partial, alreadyInfused + partialBudget)
            outputs.add(partial)
        }
        return SpellAction.Result(spell { cast ->
            if (vault.drain(reagent, true, true, isAmel) < reagent) return@spell
            val remainder = input.copyWithCount(inputCount - outputs.size)
            val producedInHand = remainder.isEmpty
            val replacement = if (producedInHand) outputs.first() else remainder
            if (!cast.replaceItem({ it === input && it.count == inputCount }, replacement, held.hand()))
                return@spell
            vault.drain(reagent, false, true, isAmel)
            val spawn = cast.mishapSprayPos()
            for (output in outputs.drop(if (producedInHand) 1 else 0)) {
                Containers.dropItemStack(cast.world, spawn.x, spawn.y, spawn.z, output)
            }
        }, MediaConstants.DUST_UNIT * 2 * reagent, listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 10 + count)))
    }
}

internal object TotemNecklaceRepair {
    fun enhance(env: CastingEnvironment, requested: Int): SpellAction.Result? {
        val held = env.primaryStacks.firstOrNull { it.stack().`is`(Lapisworks.TOTEM_NECKLACE.get()) } ?: return null
        val necklace = held.stack()
        val damage = necklace.damageValue
        if (damage == 0) throw MishapBadOffhandItem.of(necklace, "lapisworks.repairable_totem")
        val reagent = 64
        val vault = Vault(env)
        val isAmel: (ItemStack) -> Boolean = { it.`is`(Lapisworks.amelTag) }
        if (requested < reagent || vault.drain(reagent, true, false, isAmel) < reagent)
            throw MissingReagent(ItemStack(Lapisworks.AMEL.get()).hoverName, reagent)
        val repaired = necklace.copy().also { it.damageValue = damage - 1 }
        return SpellAction.Result(spell { cast ->
            if (vault.drain(reagent, true, false, isAmel) < reagent) return@spell
            if (cast.replaceItem({ it === necklace && it.damageValue == damage }, repaired, held.hand())) {
                vault.drain(reagent, false, false, isAmel)
            }
        }, MediaConstants.CRYSTAL_UNIT * 20, listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 10)))
    }
}

internal object DisenchantImbued : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val recipes = env.world.recipeAccess().recipeMap().byType(Lapisworks.recipeType.get())
        val held = env.getHeldItemToOperateOn { stack -> recipes.any { stack.`is`(it.value().product) || it.value().isPartial(stack) } }
            ?: throw MishapBadOffhandItem.of(null, "lapisworks.imbued")
        val input = held.stack()
        val count = input.count
        val matching = recipes.map { it.value() }.filter { input.`is`(it.product) || it.isPartial(input) }
        val ingredient = matching.singleOrNull()?.normal
        val direct = ingredient?.takeUnless { it.isCustom }?.values?.unwrap()?.right()?.orElse(emptyList())
        val material = direct?.singleOrNull()
        val output = when {
            material != null && matching.single().isPartial(input) -> input.transmuteCopy(material.value(), count).also {
                it.remove(DataComponents.DAMAGE)
                it.remove(Lapisworks.INFUSED_AMEL.get())
            }
            material != null -> ItemStack(material, count)
            matching.any { it.isPartial(input) } -> ItemStack(Lapisworks.AMEL.get(), AmelStaff.infused(input))
            else -> ItemStack(Lapisworks.AMEL.get(), matching.minOf { it.cost })
        }
        return SpellAction.Result(spell { cast ->
            cast.replaceItem({ it === input && it.count == count }, output, held.hand())
        }, MediaConstants.DUST_UNIT, listOf(ParticleSpray.burst(env.mishapSprayPos(), 5.0, 50)))
    }
}

internal class MissingReagent(private val reagent: Component, private val amount: Int) : Mishap() {
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.PURPLE)
    override fun errorMessage(env: CastingEnvironment, errorCtx: Context) =
        Component.translatable("mishap.lapisworks.missing_reagent", amount, reagent)
    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack
}

private fun spell(effect: (CastingEnvironment) -> Unit): RenderedSpell = object : RenderedSpell {
    override fun cast(env: CastingEnvironment) = effect(env)
}

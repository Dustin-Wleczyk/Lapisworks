package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.Holder
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.StreamCodec
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.Ingredient
import net.minecraft.world.item.crafting.PlacementInfo
import net.minecraft.world.item.crafting.Recipe
import net.minecraft.world.item.crafting.RecipeBookCategories
import net.minecraft.world.item.crafting.SingleRecipeInput
import net.minecraft.world.level.Level

internal object MoldAmel : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val recipes = env.world.recipeAccess().recipeMap()
        val match = env.primaryStacks.firstNotNullOfOrNull { hand ->
            recipes.getRecipesFor(Lapisworks.moldingType.get(), SingleRecipeInput(hand.stack()), env.world)
                .findFirst().orElse(null)?.let { hand to it.value() }
        }
        val held = match?.first ?: env.getHeldItemToOperateOn(AmelEnchantedBooks::isBook)
            ?: throw MishapBadOffhandItem(ItemStack.EMPTY, Component.translatable("mishaps.lapisworks.descs.moldable"))
        val input = held.stack()
        val count = input.count
        val output = match?.second?.assemble(SingleRecipeInput(input)) ?: AmelEnchantedBooks.mold(input)
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                env.replaceItem({ it === input && it.count == count }, output, held.hand())
            }
        }
        return SpellAction.Result(effect, 0, listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 10 + count)))
    }
}

internal data class AmelMolding(val input: Ingredient, val output: Holder<Item>) : Recipe<SingleRecipeInput> {
    override fun matches(input: SingleRecipeInput, level: Level) = this.input.test(input.item())
    override fun assemble(input: SingleRecipeInput) = input.item().transmuteCopy(output.value())
    override fun isSpecial() = true
    override fun showNotification() = false
    override fun group() = ""
    override fun placementInfo() = PlacementInfo.NOT_PLACEABLE
    override fun recipeBookCategory() = RecipeBookCategories.CRAFTING_MISC
    override fun getSerializer() = Lapisworks.moldingSerializer.get()
    override fun getType() = Lapisworks.moldingType.get()

    companion object {
        val CODEC = RecordCodecBuilder.mapCodec<AmelMolding> { instance ->
            instance.group(
                Ingredient.CODEC.fieldOf("input").forGetter(AmelMolding::input),
                Item.CODEC.fieldOf("output").forGetter(AmelMolding::output),
            ).apply(instance, ::AmelMolding)
        }
        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, AmelMolding> = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, AmelMolding::input, Item.STREAM_CODEC, AmelMolding::output, ::AmelMolding,
        )
    }
}

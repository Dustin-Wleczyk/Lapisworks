package com.luxof.lapisworks

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import java.util.Optional
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.Ingredient
import net.minecraft.world.item.crafting.PlacementInfo
import net.minecraft.world.item.crafting.Recipe
import net.minecraft.world.item.crafting.RecipeBookCategories
import net.minecraft.world.item.crafting.SingleRecipeInput
import net.minecraft.world.level.Level

internal data class ImbuementRecipe(
    val normal: Ingredient, val product: Holder<Item>, val cost: Int, val partial: Optional<Holder<Item>>,
) :
    Recipe<SingleRecipeInput> {
    override fun matches(input: SingleRecipeInput, level: Level) =
        normal.test(input.item()) || isPartial(input.item())
    fun isPartial(stack: ItemStack) = partial.orElse(null)?.let { stack.`is`(it) } == true
    fun finish(stack: ItemStack): ItemStack = if (partial.isPresent) {
        stack.transmuteCopy(product.value(), 1).also {
            it.remove(DataComponents.DAMAGE)
            it.remove(Lapisworks.INFUSED_AMEL.get())
        }
    } else ItemStack(product)
    override fun assemble(input: SingleRecipeInput) = ItemStack(product)
    override fun isSpecial() = true
    override fun showNotification() = false
    override fun group() = ""
    override fun placementInfo() = PlacementInfo.NOT_PLACEABLE
    override fun recipeBookCategory() = RecipeBookCategories.CRAFTING_MISC
    override fun getSerializer() = Lapisworks.serializer.get()
    override fun getType() = Lapisworks.recipeType.get()

    companion object {
        val CODEC = RecordCodecBuilder.mapCodec<ImbuementRecipe> { instance ->
            instance.group(
                Ingredient.CODEC.fieldOf("normal").forGetter(ImbuementRecipe::normal),
                Item.CODEC.fieldOf("fullamel").forGetter(ImbuementRecipe::product),
                Codec.intRange(1, Int.MAX_VALUE).fieldOf("cost").forGetter(ImbuementRecipe::cost),
                Item.CODEC.optionalFieldOf("partamel").forGetter(ImbuementRecipe::partial)
            ).apply(instance, ::ImbuementRecipe)
        }
        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, ImbuementRecipe> = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, ImbuementRecipe::normal,
            Item.STREAM_CODEC, ImbuementRecipe::product,
            ByteBufCodecs.VAR_INT, ImbuementRecipe::cost,
            ByteBufCodecs.optional(Item.STREAM_CODEC), ImbuementRecipe::partial, ::ImbuementRecipe
        )
    }
}

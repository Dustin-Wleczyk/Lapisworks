package com.luxof.lapisworks

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.Holder
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.Identifier
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.PlacementInfo
import net.minecraft.world.item.crafting.Recipe
import net.minecraft.world.item.crafting.RecipeBookCategories
import net.minecraft.world.item.crafting.SingleRecipeInput
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block

internal data class SimpleMindInfusion(
    val inputs: List<Holder<Block>>,
    val output: Holder<Block>,
    val needsEnlightenment: Boolean,
    val reagents: List<MindReagent>,
) : Recipe<SingleRecipeInput> {
    override fun matches(input: SingleRecipeInput, level: Level) =
        (input.item().item as? BlockItem)?.block?.let { block -> inputs.any { it.value() == block } } == true
    override fun assemble(input: SingleRecipeInput) = ItemStack(output.value())
    override fun isSpecial() = true
    override fun showNotification() = false
    override fun group() = ""
    override fun placementInfo() = PlacementInfo.NOT_PLACEABLE
    override fun recipeBookCategory() = RecipeBookCategories.CRAFTING_MISC
    override fun getSerializer() = Lapisworks.mindInfusionSerializer.get()
    override fun getType() = Lapisworks.mindInfusionType.get()

    companion object {
        private val BLOCK_CODEC = BuiltInRegistries.BLOCK.holderByNameCodec()
        val CODEC = RecordCodecBuilder.mapCodec<SimpleMindInfusion> { instance ->
            instance.group(
                Codec.withAlternative(BLOCK_CODEC.listOf(), BLOCK_CODEC, ::listOf)
                    .fieldOf("input_block").forGetter(SimpleMindInfusion::inputs),
                BLOCK_CODEC.fieldOf("output_block").forGetter(SimpleMindInfusion::output),
                Codec.BOOL.optionalFieldOf("needs_enlightenment", false).forGetter(SimpleMindInfusion::needsEnlightenment),
                MindReagent.CODEC.sizeLimitedListOf(1).optionalFieldOf("additional_costs", emptyList())
                    .forGetter(SimpleMindInfusion::reagents),
            ).apply(instance, ::SimpleMindInfusion)
        }
        private val BLOCK_STREAM = ByteBufCodecs.holderRegistry(Registries.BLOCK)
        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, SimpleMindInfusion> = StreamCodec.composite(
            BLOCK_STREAM.apply(ByteBufCodecs.list()), SimpleMindInfusion::inputs, BLOCK_STREAM, SimpleMindInfusion::output,
            ByteBufCodecs.BOOL, SimpleMindInfusion::needsEnlightenment,
            MindReagent.STREAM_CODEC.apply(ByteBufCodecs.list(1)), SimpleMindInfusion::reagents, ::SimpleMindInfusion,
        )
    }
}

internal data class MindReagent(val tag: Identifier, val count: Int) {
    companion object {
        val CODEC: Codec<MindReagent> = RecordCodecBuilder.create { instance ->
            instance.group(
                Identifier.CODEC.fieldOf("tag").forGetter(MindReagent::tag),
                Codec.intRange(1, Int.MAX_VALUE).fieldOf("count").forGetter(MindReagent::count),
            ).apply(instance, ::MindReagent)
        }
        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, MindReagent> = StreamCodec.composite(
            Identifier.STREAM_CODEC, MindReagent::tag, ByteBufCodecs.VAR_INT, MindReagent::count, ::MindReagent,
        )
    }
}

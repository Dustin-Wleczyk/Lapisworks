package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.misc.MediaConstants
import com.luxof.lapisworks.Lapisworks
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import java.util.function.Consumer

open class CondenserBase(properties: Properties) : Block(properties) {
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext) = SHAPE

    companion object {
        private val SHAPE = Shapes.or(
            box(1.0, 0.0, 0.0, 15.0, 14.0, 16.0),
            box(0.0, 0.0, 1.0, 16.0, 14.0, 15.0),
            box(6.0, 14.0, 6.0, 10.0, 16.0, 10.0),
        )
    }
}

class MediaCondenser(properties: Properties) : CondenserBase(properties), EntityBlock {
    init {
        registerDefaultState(stateDefinition.any().setValue(FILLED, 0))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FILLED)
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState) = MediaCondenserEntity(pos, state)

    override fun setPlacedBy(level: Level, pos: BlockPos, state: BlockState, placer: LivingEntity?, stack: ItemStack) {
        if (level is ServerLevel) (level.getBlockEntity(pos) as? MediaCondenserEntity)?.store(CondenserCharge.from(stack))
    }

    companion object {
        val FILLED: IntegerProperty = IntegerProperty.create("filled", 0, 14)

        @JvmStatic fun chargedItem(media: Long): ItemStack = CondenserCharge.clamped(media, media).asItem()
    }
}

class MediaCondenserItem(block: Block, properties: Properties) : BlockItem(block, properties) {
    override fun appendHoverText(stack: ItemStack, context: TooltipContext, display: TooltipDisplay,
        output: Consumer<Component>, flag: TooltipFlag) {
        val charge = CondenserCharge.from(stack)
        val dust = MediaConstants.DUST_UNIT.toDouble()
        output.accept(Component.translatable("tooltips.lapisworks.condenser.media",
            charge.media / dust, charge.capacity / dust, 100 * charge.media.toDouble() / charge.capacity))
    }
}

data class CondenserCharge(val media: Long, val capacity: Long) {
    fun asItem() = ItemStack(Lapisworks.MEDIA_CONDENSER_ITEM.get()).also { it.set(Lapisworks.CONDENSER_CHARGE.get(), this) }

    companion object {
        val EMPTY = CondenserCharge(0, 64 * MediaConstants.DUST_UNIT)
        val CODEC: Codec<CondenserCharge> = RecordCodecBuilder.create { instance ->
            instance.group(Codec.LONG.fieldOf("media").forGetter(CondenserCharge::media),
                Codec.LONG.fieldOf("capacity").forGetter(CondenserCharge::capacity)).apply(instance, ::clamped)
        }
        val STREAM: StreamCodec<RegistryFriendlyByteBuf, CondenserCharge> = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, CondenserCharge::media, ByteBufCodecs.VAR_LONG, CondenserCharge::capacity, ::clamped,
        )

        fun clamped(media: Long, capacity: Long): CondenserCharge {
            val cap = capacity.coerceAtLeast(1)
            return CondenserCharge(media.coerceIn(0, cap), cap)
        }

        fun from(stack: ItemStack): CondenserCharge {
            stack.get(Lapisworks.CONDENSER_CHARGE.get())?.let { return it }
            val legacy = stack.get(DataComponents.CUSTOM_DATA)?.copyTag() ?: return EMPTY
            return clamped(legacy.getLongOr("media", 0), legacy.getLongOr("max", EMPTY.capacity))
        }
    }
}

class MediaCondenserEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapisworks.mediaCondenserEntity.get(), pos, state) {
    var charge = CondenserCharge.EMPTY
        private set

    private val links = linkedSetOf<BlockPos>()

    fun isLinkedTo(other: MediaCondenserEntity) = other.blockPos in links && blockPos in other.links

    fun canLinkTo(pos: BlockPos) = pos in links || linkPositions().size < MAX_LINKS

    fun linkPositions(): List<BlockPos> {
        val level = level as? ServerLevel ?: return links.toList()
        return links.filter { !level.hasChunkAt(it) || loaded(level, it)?.let(::isLinkedTo) == true }
    }

    fun setLink(pos: BlockPos, linked: Boolean) {
        if (linked) {
            links.retainAll(linkPositions().toSet())
            links.add(pos.immutable())
        } else {
            links.remove(pos)
        }
        setChanged()
    }

    fun store(value: CondenserCharge) {
        charge = value
        setChanged()
        val level = level as? ServerLevel ?: return
        val current = blockState
        val filled = (14.0 * value.media / value.capacity).toInt()
        val updated = current.setValue(MediaCondenser.FILLED, filled)
        if (updated == current) level.sendBlockUpdated(blockPos, current, updated, Block.UPDATE_CLIENTS)
        else level.setBlock(blockPos, updated, Block.UPDATE_CLIENTS)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.putLong("media", charge.media)
        output.putLong("max", charge.capacity)
        output.putIntArray("links", links.flatMap { listOf(it.x, it.y, it.z) }.toIntArray())
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        charge = CondenserCharge.clamped(input.getLongOr("media", 0), input.getLongOr("max", CondenserCharge.EMPTY.capacity))
        links.clear()
        val coordinates = input.getIntArray("links").orElseGet { intArrayOf() }
        for (index in 0 until minOf(coordinates.size / 3, MAX_LINKS)) {
            val offset = index * 3
            val pos = BlockPos(coordinates[offset], coordinates[offset + 1], coordinates[offset + 2])
            if (pos != blockPos) links.add(pos)
        }
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: net.minecraft.core.HolderLookup.Provider) = saveWithoutMetadata(registries)

    override fun preRemoveSideEffects(pos: BlockPos, state: BlockState) {
        (level as? ServerLevel)?.let { level ->
            for (linked in links) loaded(level, linked)?.takeIf(::isLinkedTo)?.setLink(pos, false)
            Block.popResource(level, pos, charge.asItem())
        }
        super.preRemoveSideEffects(pos, state)
    }

    companion object {
        private const val MAX_LINKS = 5

        fun loaded(level: ServerLevel, pos: BlockPos): MediaCondenserEntity? =
            if (level.hasChunkAt(pos)) level.getBlockEntity(pos) as? MediaCondenserEntity else null
    }
}

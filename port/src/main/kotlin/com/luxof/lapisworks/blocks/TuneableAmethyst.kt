package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.misc.MediaConstants
import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.shapes.CollisionContext

class TuneableAmethyst(properties: Properties) : Block(properties), EntityBlock {
    init {
        registerDefaultState(stateDefinition.any().setValue(STAGE, 0).setValue(ATTACHED, Direction.DOWN))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(STAGE, ATTACHED)
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState =
        defaultBlockState().setValue(ATTACHED, context.clickedFace.opposite)

    override fun newBlockEntity(pos: BlockPos, state: BlockState) = TuneableAmethystEntity(pos, state)

    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext) =
        when (state.getValue(ATTACHED)) {
            Direction.DOWN -> FLOOR
            Direction.UP -> CEILING
            Direction.NORTH -> NORTH
            Direction.SOUTH -> SOUTH
            Direction.WEST -> WEST
            Direction.EAST -> EAST
        }

    companion object {
        @JvmField val STAGE: IntegerProperty = IntegerProperty.create("stage", 0, 2)
        @JvmField val ATTACHED: EnumProperty<Direction> = EnumProperty.create("attached", Direction::class.java)
        private val FLOOR = box(3.0, 0.0, 3.0, 13.0, 12.0, 13.0)
        private val CEILING = box(3.0, 4.0, 3.0, 13.0, 16.0, 13.0)
        private val NORTH = box(3.0, 3.0, 0.0, 13.0, 13.0, 12.0)
        private val SOUTH = box(3.0, 3.0, 4.0, 13.0, 13.0, 16.0)
        private val WEST = box(0.0, 3.0, 3.0, 12.0, 13.0, 13.0)
        private val EAST = box(4.0, 3.0, 3.0, 16.0, 13.0, 13.0)
    }
}

class TuneableAmethystEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapisworks.TUNEABLE_ENTITY.get(), pos, state) {
    var media: Long = 0
        private set
    var tuning: Iota? = null
        private set

    private var unreadableFrequency: CompoundTag? = null

    fun tune(frequency: Iota) {
        unreadableFrequency = null
        tuning = frequency.takeUnless { it is NullIota }
        publish()
    }

    fun insert(amount: Long, simulate: Boolean): Long {
        val accepted = amount.coerceIn(0, CAPACITY - media)
        if (!simulate && accepted > 0) {
            media += accepted
            publish()
        }
        return accepted
    }

    fun withdraw(amount: Long, simulate: Boolean): Long {
        val removed = amount.coerceIn(0, media)
        if (!simulate && removed > 0) {
            media -= removed
            publish()
        }
        return removed
    }

    private fun publish() {
        setChanged()
        val world = level as? ServerLevel ?: return
        val current = blockState
        val stage = (media / (CAPACITY / 3)).toInt().coerceAtMost(2)
        val next = current.setValue(TuneableAmethyst.STAGE, stage)
        if (current == next) world.sendBlockUpdated(blockPos, current, next, Block.UPDATE_CLIENTS)
        else world.setBlock(blockPos, next, Block.UPDATE_CLIENTS)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.putLong("media", media)
        val value = tuning
        if (value != null) output.store("frequency", IotaType.TYPED_CODEC, value)
        else unreadableFrequency?.let { output.store("frequency", CompoundTag.CODEC, it) }
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        media = input.getLongOr("media", 0).coerceIn(0, CAPACITY)
        val raw = input.read("frequency", CompoundTag.CODEC).orElse(null)
        val decoded = raw?.let { readTuneableFrequency(it, input.lookup()) }
        tuning = decoded?.takeUnless { it is NullIota }
        unreadableFrequency = if (decoded == null) raw else null
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)

    companion object {
        const val CAPACITY = 256 * MediaConstants.DUST_UNIT

        fun loaded(world: ServerLevel, pos: BlockPos): TuneableAmethystEntity? =
            if (world.hasChunkAt(pos)) world.getBlockEntity(pos) as? TuneableAmethystEntity else null
    }
}

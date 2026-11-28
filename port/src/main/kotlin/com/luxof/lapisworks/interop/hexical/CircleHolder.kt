package com.luxof.lapisworks.interop.hexical

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.block.circle.BlockCircleComponent
import at.petrak.hexcasting.api.casting.circles.ICircleComponent.ControlFlow
import at.petrak.hexcasting.api.casting.eval.env.CircleCastEnv
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.core.UUIDUtil
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.Container
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.item.ItemStack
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
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import java.util.EnumSet
import java.util.UUID

internal class CircleHolder(properties: Properties) : BlockCircleComponent(properties), EntityBlock {
    init {
        registerDefaultState(defaultBlockState().setValue(ENERGIZED, false).setValue(HAND, 0))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        super.createBlockStateDefinition(builder)
        builder.add(HAND)
    }

    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext) = SHAPE
    override fun newBlockEntity(pos: BlockPos, state: BlockState) = CircleHolderEntity(pos, state)

    override fun useItemOn(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player,
                           hand: InteractionHand, hit: BlockHitResult) = exchange(level, pos, player, hand)

    override fun useWithoutItem(state: BlockState, level: Level, pos: BlockPos, player: Player,
                                hit: BlockHitResult) = exchange(level, pos, player, InteractionHand.MAIN_HAND)

    private fun exchange(level: Level, pos: BlockPos, player: Player, hand: InteractionHand): InteractionResult {
        if (level !is ServerLevel) return InteractionResult.SUCCESS
        val holder = level.getBlockEntity(pos) as? CircleHolderEntity ?: return InteractionResult.PASS
        val previous = holder.getItem(0)
        val offered = player.getItemInHand(hand)
        if (offered.isEmpty) holder.toggleHand(level)
        holder.setItem(0, offered)
        player.setItemInHand(hand, previous)
        return InteractionResult.SUCCESS
    }

    override fun getAnalogOutputSignal(state: BlockState, level: Level, pos: BlockPos, side: Direction): Int =
        AbstractContainerMenu.getRedstoneSignalFromContainer(level.getBlockEntity(pos) as? CircleHolderEntity)

    override fun normalDir(pos: BlockPos, state: BlockState, level: Level, recursionLeft: Int) = Direction.UP
    override fun particleHeight(pos: BlockPos, state: BlockState, level: Level) = 0.5f - 15f / 16f

    override fun canEnterFromDirection(enter: Direction, pos: BlockPos, state: BlockState, level: ServerLevel) =
        enter != Direction.DOWN

    override fun possibleExitDirections(pos: BlockPos, state: BlockState, level: Level): EnumSet<Direction> =
        EnumSet.complementOf(EnumSet.of(Direction.UP))

    override fun acceptControlFlow(image: CastingImage, env: CircleCastEnv, enter: Direction, pos: BlockPos,
                                   state: BlockState, level: ServerLevel): ControlFlow {
        val holder = level.getBlockEntity(pos) as? CircleHolderEntity
        val source = holder?.getItem(0)?.let { HexAPI.instance().findIotaHolder(it) }
        val datum = source?.readIota()
        val next = when {
            holder != null && source == null -> CircleHolderHands.bind(image, env, holder)
            datum == null -> image
            image.parenCount > 0 -> image.withNewParenthesized(datum, false)
            else -> image.copy(stack = image.stack.appended(datum))
        }
        val exits = possibleExitDirections(pos, state, level)
        exits.remove(enter.opposite)
        return ControlFlow.Continue(next, exits.map { exitPositionFromDirection(pos, it) })
    }

    companion object {
        val HAND: IntegerProperty = IntegerProperty.create("state", 0, 1)
        private val SHAPE = box(2.0, 0.0, 2.0, 14.0, 16.0, 14.0)
    }
}

internal class CircleHolderEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapixical.holderEntity.get(), pos, state), Container {
    private var held = ItemStack.EMPTY
    var anchor = UUID.randomUUID()
        private set
    val hand: InteractionHand
        get() = if (blockState.getValue(CircleHolder.HAND) == 0) InteractionHand.MAIN_HAND else InteractionHand.OFF_HAND

    fun toggleHand(world: ServerLevel) {
        world.setBlock(blockPos, blockState.cycle(CircleHolder.HAND), Block.UPDATE_ALL)
        setChanged()
    }

    override fun getContainerSize() = 1
    override fun stillValid(player: Player) = false
    override fun isEmpty() = held.isEmpty
    override fun getItem(slot: Int): ItemStack = if (slot == 0) held else ItemStack.EMPTY

    override fun setItem(slot: Int, stack: ItemStack) {
        if (slot != 0) return
        held = stack
        changed()
    }

    override fun removeItem(slot: Int, amount: Int): ItemStack {
        if (slot != 0) return ItemStack.EMPTY
        val result = held.split(amount)
        if (!result.isEmpty) changed()
        return result
    }

    override fun removeItemNoUpdate(slot: Int): ItemStack {
        if (slot != 0) return ItemStack.EMPTY
        val result = held
        setItem(0, ItemStack.EMPTY)
        return result
    }

    override fun clearContent() = setItem(0, ItemStack.EMPTY)

    private fun changed() {
        setChanged()
        (level as? ServerLevel)?.let {
            it.updateNeighbourForOutputSignal(blockPos, blockState.block)
            it.sendBlockUpdated(blockPos, blockState, blockState, Block.UPDATE_CLIENTS)
        }
    }

    override fun preRemoveSideEffects(pos: BlockPos, state: BlockState) {
        val item = held
        held = ItemStack.EMPTY
        if (!item.isEmpty) (level as? ServerLevel)?.let { Block.popResource(it, pos, item) }
        super.preRemoveSideEffects(pos, state)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.store("held_item", ItemStack.OPTIONAL_CODEC, held)
        output.store("holder_uuid", UUIDUtil.CODEC, anchor)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        held = input.read("held_item", ItemStack.OPTIONAL_CODEC).orElseGet {
            val id = input.getString("item").orElse(null)?.let(Identifier::tryParse)
            val item = id?.let { BuiltInRegistries.ITEM.get(it).orElse(null) }
            if (item == null) ItemStack.EMPTY else ItemStack(item, input.getIntOr("amount", 0))
        }
        anchor = input.read("holder_uuid", UUIDUtil.CODEC).orElse(anchor)
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)
}

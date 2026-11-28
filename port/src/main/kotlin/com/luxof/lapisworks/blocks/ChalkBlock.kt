package com.luxof.lapisworks.blocks

import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.ritual.ChalkRituals
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.tags.TagKey
import net.minecraft.util.RandomSource
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.ScheduledTickAccess
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BooleanProperty
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext

open class ChalkBlock(properties: Properties) : Block(properties) {
    init {
        registerDefaultState(stateDefinition.any().setValue(ATTACHED, Direction.DOWN).setValue(CONNECTIONS, 0).setValue(POWERED, false))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(ATTACHED, CONNECTIONS, POWERED)
    }

    override fun useItemOn(
        stack: ItemStack, state: BlockState, world: Level, pos: BlockPos, player: Player,
        hand: InteractionHand, hit: BlockHitResult,
    ): InteractionResult = ChalkRituals.start(world, pos, state, player, stack)

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState {
        val attached = context.clickedFace.opposite
        val pos = context.clickedPos
        val level = context.level
        var mask = 0
        for ((index, side) in tangentSides(attached).withIndex()) {
            if (joins(level.getBlockState(pos.relative(side)), attached)) mask = mask or (1 shl index)
        }
        return defaultBlockState().setValue(ATTACHED, attached).setValue(CONNECTIONS, mask)
    }

    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean {
        val attached = state.getValue(ATTACHED)
        val support = pos.relative(attached)
        val surface = level.getBlockState(support)
        return !surface.`is`(FORBIDDEN) && surface.isFaceSturdy(level, support, attached.opposite)
    }

    override fun updateShape(
        state: BlockState, level: LevelReader, ticks: ScheduledTickAccess, pos: BlockPos, side: Direction,
        neighborPos: BlockPos, neighborState: BlockState, random: RandomSource,
    ): BlockState {
        val attached = state.getValue(ATTACHED)
        if (side == attached && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState()
        val index = tangentSides(attached).indexOf(side)
        if (index < 0) return state
        val connection = 1 shl index
        val mask = state.getValue(CONNECTIONS)
        return state.setValue(CONNECTIONS, if (joins(neighborState, attached)) mask or connection else mask and connection.inv())
    }

    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext) =
        shapeFor(state.getValue(ATTACHED))

    companion object {
        @JvmField val ATTACHED: EnumProperty<Direction> = EnumProperty.create("attached", Direction::class.java)
        @JvmField val POWERED: BooleanProperty = BooleanProperty.create("powered")
        @JvmField val CONNECTIONS: IntegerProperty = IntegerProperty.create("connections", 0, 15)
        private val FORBIDDEN = TagKey.create(Registries.BLOCK, Lapisworks.id("cant_place_chalk_on"))
        private val CONNECTABLE = TagKey.create(Registries.BLOCK, Lapisworks.id("chalk_connectable"))
        private val FLOOR = box(0.0, 0.0, 0.0, 16.0, 1.0, 16.0)
        private val CEILING = box(0.0, 15.0, 0.0, 16.0, 16.0, 16.0)
        private val NORTH = box(0.0, 0.0, 0.0, 16.0, 16.0, 1.0)
        private val SOUTH = box(0.0, 0.0, 15.0, 16.0, 16.0, 16.0)
        private val WEST = box(0.0, 0.0, 0.0, 1.0, 16.0, 16.0)
        private val EAST = box(15.0, 0.0, 0.0, 16.0, 16.0, 16.0)

        fun shapeFor(attached: Direction) = when (attached) {
            Direction.DOWN -> FLOOR
            Direction.UP -> CEILING
            Direction.NORTH -> NORTH
            Direction.SOUTH -> SOUTH
            Direction.WEST -> WEST
            Direction.EAST -> EAST
        }

        private val tangentDirections = mapOf(
            Direction.DOWN to listOf(Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.EAST),
            Direction.UP to listOf(Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST),
            Direction.NORTH to listOf(Direction.UP, Direction.WEST, Direction.DOWN, Direction.EAST),
            Direction.SOUTH to listOf(Direction.DOWN, Direction.WEST, Direction.UP, Direction.EAST),
            Direction.WEST to listOf(Direction.NORTH, Direction.UP, Direction.SOUTH, Direction.DOWN),
            Direction.EAST to listOf(Direction.NORTH, Direction.DOWN, Direction.SOUTH, Direction.UP),
        )

        private fun tangentSides(attached: Direction) = tangentDirections.getValue(attached)

        private fun joins(neighbor: BlockState, attached: Direction): Boolean =
            neighbor.`is`(CONNECTABLE) && (!neighbor.hasProperty(ATTACHED) || neighbor.getValue(ATTACHED) == attached)
    }
}

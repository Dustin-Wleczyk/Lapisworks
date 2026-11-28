package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.block.circle.BlockCircleComponent
import at.petrak.hexcasting.api.casting.circles.ICircleComponent.ControlFlow
import at.petrak.hexcasting.api.casting.eval.env.CircleCastEnv
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.common.blocks.circles.BlockSlate
import com.mojang.datafixers.util.Pair
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.FluidTags
import net.minecraft.util.RandomSource
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.ScheduledTickAccess
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.SimpleWaterloggedBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.AttachFace
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.shapes.CollisionContext
import java.util.EnumSet
import kotlin.math.abs
import kotlin.math.round

class JumpSlate(properties: Properties, private val rebound: Boolean) : BlockCircleComponent(properties), SimpleWaterloggedBlock {
    init {
        registerDefaultState(stateDefinition.any().setValue(ENERGIZED, false)
            .setValue(BlockSlate.FACING, Direction.NORTH).setValue(BlockSlate.ATTACH_FACE, AttachFace.FLOOR)
            .setValue(BlockSlate.WATERLOGGED, false))
    }

    override fun acceptControlFlow(
        imageIn: CastingImage, env: CircleCastEnv, enterDir: Direction, pos: BlockPos, state: BlockState, world: ServerLevel,
    ): ControlFlow {
        val number = (imageIn.stack.lastOrNull() as? DoubleIota)?.double
        val integer = number?.takeIf { it.isFinite() && DoubleIota.tolerates(it, round(it)) }?.let(::round)
        val image = if (integer == null) imageIn else imageIn.copy(stack = imageIn.stack.dropRight(1))
        val strength = integer?.takeIf { abs(it) <= RANGE }?.toInt() ?: 1
        if (strength != 0 && strength != 1) {
            val cost = MediaConstants.DUST_UNIT * 5 * abs(strength) / 2
            if (env.extractMedia(cost, true) <= 0) {
                env.extractMedia(cost, false)
                val movement = if (strength < 0) enterDir.opposite else enterDir
                return ControlFlow.Continue(image, listOf(Pair.of(pos.relative(enterDir, strength), landingDirection(movement))))
            }
        }
        return ControlFlow.Continue(image, listOf(Pair.of(pos.relative(enterDir), landingDirection(enterDir))))
    }

    fun landingDirection(movement: Direction): Direction = if (rebound) movement.opposite else movement

    override fun canEnterFromDirection(enterDir: Direction, pos: BlockPos, state: BlockState, world: ServerLevel) =
        enterDir != normal(state).opposite

    override fun possibleExitDirections(pos: BlockPos, state: BlockState, world: Level): EnumSet<Direction> =
        EnumSet.complementOf(EnumSet.of(normal(state)))

    override fun normalDir(pos: BlockPos, state: BlockState, world: Level, recursionLeft: Int) = normal(state)

    override fun particleHeight(pos: BlockPos, state: BlockState, world: Level) = 0.5f - 15f / 16

    override fun getShape(state: BlockState, world: BlockGetter, pos: BlockPos, context: CollisionContext) =
        when (normal(state)) {
            Direction.UP -> BlockSlate.AABB_FLOOR
            Direction.DOWN -> BlockSlate.AABB_CEILING
            Direction.NORTH -> BlockSlate.AABB_NORTH_WALL
            Direction.EAST -> BlockSlate.AABB_EAST_WALL
            Direction.SOUTH -> BlockSlate.AABB_SOUTH_WALL
            Direction.WEST -> BlockSlate.AABB_WEST_WALL
        }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        val fluid = context.level.getFluidState(context.clickedPos)
        return context.nearestLookingDirections.firstNotNullOfOrNull { direction ->
            val face = when (direction) {
                Direction.UP -> AttachFace.CEILING
                Direction.DOWN -> AttachFace.FLOOR
                else -> AttachFace.WALL
            }
            val facing = if (face == AttachFace.WALL) direction.opposite else context.horizontalDirection.opposite
            defaultBlockState().setValue(BlockSlate.ATTACH_FACE, face).setValue(BlockSlate.FACING, facing)
                .setValue(BlockSlate.WATERLOGGED, fluid.`is`(FluidTags.WATER) && fluid.amount == 8)
                .takeIf { it.canSurvive(context.level, context.clickedPos) }
        }
    }

    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos) =
        BlockSlate.canAttach(level, pos, normal(state).opposite)

    override fun getFluidState(state: BlockState) =
        if (state.getValue(BlockSlate.WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)

    override fun propagatesSkylightDown(state: BlockState) = !state.getValue(BlockSlate.WATERLOGGED)

    override fun updateShape(
        state: BlockState, level: LevelReader, ticks: ScheduledTickAccess, pos: BlockPos, side: Direction,
        neighborPos: BlockPos, neighborState: BlockState, random: RandomSource,
    ): BlockState {
        if (state.getValue(BlockSlate.WATERLOGGED)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return if (side == normal(state).opposite && !state.canSurvive(level, pos)) state.fluidState.createLegacyBlock()
        else super.updateShape(state, level, ticks, pos, side, neighborPos, neighborState, random)
    }

    override fun rotate(state: BlockState, rotation: Rotation) =
        state.setValue(BlockSlate.FACING, rotation.rotate(state.getValue(BlockSlate.FACING)))

    override fun mirror(state: BlockState, mirror: Mirror) =
        rotate(state, mirror.getRotation(state.getValue(BlockSlate.FACING)))

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        super.createBlockStateDefinition(builder)
        builder.add(BlockSlate.ATTACH_FACE, BlockSlate.FACING, BlockSlate.WATERLOGGED)
    }

    private fun normal(state: BlockState) = when (state.getValue(BlockSlate.ATTACH_FACE)) {
        AttachFace.FLOOR -> Direction.UP
        AttachFace.CEILING -> Direction.DOWN
        AttachFace.WALL -> state.getValue(BlockSlate.FACING)
    }

    companion object {
        const val RANGE = 100
    }
}

package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.asActionResult
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.mod.HexTags
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.phys.Vec3

private const val SCRY_COST = MediaConstants.DUST_UNIT / 100

internal object EmptyPurification : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val position = args.getBlockPos(0, argc)
        env.assertPosInRange(position)
        return env.world.isEmptyBlock(position).asActionResult
    }
}

internal object EmptyDistillation : ConstMediaAction {
    override val argc = 2
    override val mediaCost = SCRY_COST

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val start = args.getVec3(0, argc)
        val end = args.getVec3(1, argc)
        env.assertVecInRange(start)
        env.assertVecInRange(end)
        val direction = end.subtract(start).normalize()
        return (!opaqueBetween(env.world, start.add(direction), end.subtract(direction))).asActionResult
    }
}

internal object VisibleDistillation : ConstMediaAction {
    override val argc = 2
    override val mediaCost = SCRY_COST

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val entity = args.getEntity(env.world, 0, argc)
        val end = args.getVec3(1, argc)
        env.assertEntityInRange(entity)
        env.assertVecInRange(end)
        val start = entity.eyePosition
        val direction = end.subtract(start).normalize()
        return (entity.lookAngle.dot(direction) >= 0.1
                && !opaqueBetween(env.world, start, end.subtract(direction))).asActionResult
    }
}

internal object IsConjureable : ConstMediaAction {
    override val argc = 1
    override val mediaCost = SCRY_COST

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val position = args.getBlockPos(0, argc)
        env.assertPosInRange(position)
        return env.world.getBlockState(position).`is`(HexTags.Blocks.CHEAP_TO_BREAK_BLOCK).asActionResult
    }
}

private fun opaqueBetween(level: ServerLevel, start: Vec3, end: Vec3): Boolean {
    val endCell = BlockPos.containing(end)
    return BlockGetter.traverseBlocks(start, end, level, { world, position ->
        if (position != endCell && world.getBlockState(position).isSolidRender) true else null
    }, { false })
}

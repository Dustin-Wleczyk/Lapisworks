package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.mod.HexTags
import at.petrak.hexcasting.common.items.pigment.ItemDyePigment
import at.petrak.hexcasting.forge.casting.SpellPermissions
import com.luxof.lapisworks.blocks.ConjuredColorable
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.DirectionalPlaceContext
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState

internal object ConjureColor : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        val color = args.getIntBetween(1, 0, 15, argc)
        env.assertPosInRangeForEditing(pos)
        if (!env.world.getBlockState(pos).canBeReplaced(placement(env, pos)))
            throw MishapBadBlock.of(pos, "replaceable")
        val particles = env.castingEntity?.let { listOf(ParticleSpray.burst(it.position(), 1.0, 10)) }.orEmpty()
        return SpellAction.Result(PlaceColor(pos, color), 2 * MediaConstants.DUST_UNIT, particles)
    }

    private class PlaceColor(private val pos: BlockPos, private val color: Int) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            if (!env.canEditBlockAt(pos) || !env.world.getBlockState(pos).canBeReplaced(placement(env, pos))) return
            val caster = env.castingEntity as? ServerPlayer
            if (!SpellPermissions.isPlacingAllowed(env.world, pos, ItemStack.EMPTY, caster)) return
            val pigment = (env.pigment.item().item as? ItemDyePigment)?.dyeColor ?: DyeColor.PURPLE
            val placed = Lapisworks.CONJURED_COLOR.get().defaultBlockState()
                .setValue(ConjuredColorable.COLOR, color)
                .setValue(ConjuredColorable.PIGMENT, pigment)
            env.world.setBlock(pos, placed, Block.UPDATE_ALL)
        }
    }

    private fun placement(env: CastingEnvironment, pos: BlockPos) =
        DirectionalPlaceContext(env.world, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP)
}

internal object EraseColor : SpellAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRangeForEditing(pos)
        if (!canErase(env.world.getBlockState(pos)))
            throw MishapBadBlock(pos, Component.translatable("mishaps.lapisworks.descs.cheap_to_break_block"))
        return SpellAction.Result(Erase(pos), MediaConstants.DUST_UNIT / 100, emptyList())
    }

    private class Erase(private val pos: BlockPos) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            val state = env.world.getBlockState(pos)
            if (env.canEditBlockAt(pos) && canErase(state)
                && SpellPermissions.isBreakingAllowed(env.world, pos, state, env.castingEntity as? ServerPlayer)) {
                env.world.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)
            }
        }
    }

    private fun canErase(state: BlockState) = state.`is`(HexTags.Blocks.CHEAP_TO_BREAK_BLOCK) || state.`is`(Blocks.LIGHT)
}

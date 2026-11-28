package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.CastingRegistries
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.PatternIota
import at.petrak.hexcasting.api.casting.math.HexCoord
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.common.casting.PatternRegistryManifest
import at.petrak.hexcasting.common.items.storage.ItemScroll
import com.luxof.lapisworks.blocks.SimpleMindEntity
import net.minecraft.world.phys.Vec3

internal object ThoughtSieve : SpellAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRangeForEditing(pos)
        val mind = env.world.getBlockEntity(pos) as? SimpleMindEntity ?: throw MishapBadBlock.of(pos, "simple_mind")
        if (mind.completion < 100.0) throw MishapBadBlock.of(pos, "full_simple_mind")
        val held = env.getHeldItemToOperateOn { it.item is ItemScroll }
            ?: throw MishapBadOffhandItem.of(null, "lapisworks.scroll")
        val stack = held.stack()
        val scroll = stack.item as ItemScroll
        val input = (scroll.readIota(stack) as? PatternIota)?.pattern
            ?: throw MishapBadOffhandItem.of(stack, "lapisworks.inscribed_scroll")
        val shapes = HexDir.entries.map { footprint(HexPattern(it, input.signature)) }.toSet()
        val overworld = env.world.server.overworld()
        val corrected = CastingRegistries.active().actions().get().listElements()
            .map { PatternRegistryManifest.getCanonicalStrokesPerWorld(it.key(), overworld) }
            .filter { it != null && footprint(it) in shapes }.findFirst().orElse(null)
            ?: throw MishapBadOffhandItem.of(stack, "lapisworks.great_scroll")
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (env.world.getBlockEntity(pos) !== mind || mind.completion < 100.0 || !env.canEditBlockAt(pos) ||
                    env.primaryStacks.none { it.stack() === stack } ||
                    (scroll.readIota(stack) as? PatternIota)?.pattern != input) return
                mind.setCompletion(env.world, 50.0)
                if (env.world.random.nextInt(4) <= 2) scroll.writeDatum(stack, PatternIota(corrected))
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(Vec3.atCenterOf(pos), 2.0, 15)))
    }

    private fun footprint(pattern: HexPattern): Map<HexCoord, Int> {
        val points = pattern.positions()
        val origin = points.minWith(compareBy(HexCoord::r, HexCoord::q))
        return points.zipWithNext().flatMap { (start, end) -> listOf(start - origin, end - origin) }
            .groupingBy { it }.eachCount()
    }
}

package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getPositiveInt
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.misc.MediaConstants
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.Vec3

internal object HastenNature : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        val times = args.getPositiveInt(1, argc)
        env.assertPosInRangeForEditing(pos)
        val state = env.world.getBlockState(pos)
        val price = MediaConstants.SHARD_UNIT * times * if (state.`is`(Blocks.BUDDING_AMETHYST)) 3 else 1
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                val world = env.world
                if (!env.canEditBlockAt(pos) || world.getBlockState(pos) != state) return
                repeat(times) { world.getBlockState(pos).randomTick(world, pos, world.random) }
            }
        }
        return SpellAction.Result(effect, price, listOf(ParticleSpray.burst(Vec3.atCenterOf(pos), 2.0, 15)), times.toLong())
    }
}

internal object QuenchedIndigo : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val held = env.getHeldItemToOperateOn { it.`is`(Items.LAPIS_LAZULI) }
            ?: throw MishapBadOffhandItem.of(null, "lapisworks.lapis")
        val input = held.stack()
        val amount = input.count
        if (amount < 2) throw MissingReagent(Items.LAPIS_LAZULI.defaultInstance.hoverName, 2)
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                env.replaceItem({ it === input && it.count == amount }, ItemStack(Items.AMETHYST_SHARD, amount / 2), held.hand())
            }
        }
        return SpellAction.Result(effect, 0, listOf(ParticleSpray.burst(env.mishapSprayPos(), 3.0, 10 + amount)))
    }
}

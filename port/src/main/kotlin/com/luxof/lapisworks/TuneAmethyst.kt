package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import at.petrak.hexcasting.api.casting.mishaps.MishapStackSize
import at.petrak.hexcasting.api.misc.MediaConstants
import com.luxof.lapisworks.blocks.TuneableAmethystEntity
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.Vec3

internal object TuneAmethyst : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRangeForEditing(pos)
        val block = TuneableAmethystEntity.loaded(env.world, pos) ?: throw MishapBadBlock.of(pos, "lapisworks.tuneable_amethyst")
        val frequency = args[1]
        MishapOthersName.getTrueNameMishapFromDatum(env.world, frequency, env.castingEntity as? ServerPlayer)?.let { throw it }
        if (IotaType.isTooLargeToSerialize(listOf(frequency))) throw MishapStackSize()

        val vault = Vault(env)
        val amel: (ItemStack) -> Boolean = { it.`is`(Lapisworks.amelTag) }
        if (vault.drain(1, true, false, amel) != 1)
            throw MishapBadOffhandItem.of(ItemStack.EMPTY, "lapisworks.amel")

        val effect = object : RenderedSpell {
            override fun cast(current: CastingEnvironment) {
                if (TuneableAmethystEntity.loaded(current.world, pos) !== block || !current.canEditBlockAt(pos)) return
                if (vault.drain(1, false, false, amel) == 1) block.tune(frequency)
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT, listOf(
            ParticleSpray.burst(env.mishapSprayPos(), 3.0, 20),
            ParticleSpray.burst(Vec3.atCenterOf(pos), 3.0, 20),
        ))
    }
}

internal object GetAmethystTuning : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRange(pos)
        val block = TuneableAmethystEntity.loaded(env.world, pos) ?: throw MishapBadBlock.of(pos, "lapisworks.tuneable_amethyst")
        return listOf(block.tuning ?: NullIota())
    }
}

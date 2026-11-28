package com.luxof.lapisworks.ritual

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.ResolvedPatternType
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import at.petrak.hexcasting.api.casting.mishaps.MishapStackSize
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.TreeList
import net.minecraft.network.chat.Component
import net.minecraft.world.item.DyeColor

private fun CastingEnvironment.ritual(singleUse: Boolean = false): ChalkRitualEnv {
    val ritual = this as? ChalkRitualEnv
    if (ritual == null || singleUse && !ritual.isSingleUse) throw MishapOutsideRitual(singleUse)
    return ritual
}

internal class ChangeRitualCaster(private val enabled: Boolean) : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val ritual = env.ritual(singleUse = true)
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) = ritual.setCasterEnabled(enabled)
        }, 0, listOf(ParticleSpray.burst(env.mishapSprayPos(), 1.0, 5)))
    }
}

internal object TuneRitual : SpellAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val ritual = env.ritual(singleUse = true)
        val frequency = args[0]
        MishapOthersName.getTrueNameMishapFromDatum(env.world, frequency, ritual.castingEntity)?.let { throw it }
        if (IotaType.isTooLargeToSerialize(listOf(frequency))) throw MishapStackSize()
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) = ritual.tune(frequency.takeUnless { it is NullIota })
        }, MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(env.mishapSprayPos(), 3.0, 20)))
    }
}

internal object ReadRitualFrequency : ConstMediaAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> =
        listOf(env.ritual().frequency() ?: NullIota())
}

private class MishapOutsideRitual(private val singleUse: Boolean) : Mishap() {
    override fun resolutionType(env: CastingEnvironment) = ResolvedPatternType.INVALID
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.LIGHT_BLUE)
    override fun errorMessage(env: CastingEnvironment, errorCtx: Context) =
        Component.translatable(if (singleUse) "mishaps.lapisworks.ritual.cast_outside_one_time_ritual"
            else "mishaps.lapisworks.ritual.cast_outside_ritual")

    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>): TreeList<Iota> {
        env.mishapEnvironment.dropHeldItems()
        return stack
    }
}

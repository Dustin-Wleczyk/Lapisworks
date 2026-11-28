package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.asActionResult
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getDouble
import at.petrak.hexcasting.api.casting.getList
import at.petrak.hexcasting.api.casting.getPositiveIntUnderInclusive
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import net.minecraft.network.chat.Component

internal object Hadamard : ConstMediaAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> =
        args.getVec3(0, argc).multiply(args.getVec3(1, argc)).asActionResult
}

internal object InsertIota : ConstMediaAction {
    override val argc = 3

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val entries = args.getList(0, argc)
        val index = args.getPositiveIntUnderInclusive(1, entries.size - 1, argc)
        return entries.take(index).appended(args[2]).appendedAll(entries.drop(index)).asActionResult
    }
}

internal object ChooseIota : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val entries = args.getList(0, argc)
        if (entries.isEmpty()) {
            throw MishapInvalidIota(args[0], 0, Component.translatable("mishaps.lapisworks.descs.list_with_one"))
        }
        return listOf(entries[env.world.random.nextInt(entries.size)])
    }
}

internal class MinMax(private val minimum: Boolean) : ConstMediaAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val first = args.getDouble(0, argc)
        val second = args.getDouble(1, argc)
        val useFirst = if (minimum) first < second else first > second
        return (if (useFirst) first else second).asActionResult
    }
}

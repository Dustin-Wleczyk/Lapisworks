package com.luxof.lapisworks

import at.petrak.hexcasting.api.addldata.ADIotaHolder
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.asActionResult
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.forge.cap.HexCapabilities
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack

internal object ReadSpecificHand : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val hand = args.selectedHand(0, argc)
        val stack = env.stackIn(hand)
        val datum = stack.dataHolder()?.readOrEmpty()
            ?: throw BadHandItem(stack, hand, "readable", "noniotaholder")
        return listOf(datum)
    }
}

internal class CheckSpecificHand(private val checkWritable: Boolean) : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val holder = env.stackIn(args.selectedHand(0, argc)).dataHolder()
        return (if (checkWritable) holder?.writeable() == true else holder?.readOrEmpty() != null).asActionResult
    }
}

internal object WriteSpecificHand : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val datum = args[0]
        val hand = args.selectedHand(1, argc)
        val stack = env.stackIn(hand)
        val holder = stack.dataHolder() ?: throw BadHandItem(stack, hand, "writeable", "noniotaholder")
        if (!holder.writeIota(datum, true))
            throw BadHandItem(stack, hand, "writeable", "readonly")
        MishapOthersName.getTrueNameMishapFromDatum(env.world, datum, env.castingEntity as? ServerPlayer)
            ?.let { throw it }
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                holder.writeIota(datum, false)
            }
        }, 0, emptyList())
    }
}

private fun List<Iota>.selectedHand(index: Int, argc: Int): InteractionHand =
    if (getIntBetween(index, 0, 1, argc) == 0) InteractionHand.MAIN_HAND else InteractionHand.OFF_HAND

private fun CastingEnvironment.stackIn(hand: InteractionHand): ItemStack =
    primaryStacks.firstOrNull { it.hand == hand }?.stack ?: ItemStack.EMPTY

private fun ItemStack.dataHolder(): ADIotaHolder? = getCapability(HexCapabilities.Item.IOTA)

private fun ADIotaHolder.readOrEmpty(): Iota? = readIota() ?: emptyIota()

private class BadHandItem(
    private val item: ItemStack,
    private val hand: InteractionHand,
    private val required: String,
    private val found: String
) : Mishap() {
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.BROWN)

    override fun errorMessage(env: CastingEnvironment, errorCtx: Context): Component {
        val expected = Component.translatable("mishaps.lapisworks.descs.$required")
        val side = Component.translatable(if (hand == InteractionHand.MAIN_HAND) "hands.lapisworks.main" else "hands.lapisworks.off")
        if (item.isEmpty) return Component.translatable("mishaps.lapisworks.some_hand.no_item", expected, side)
        val incorrect = Component.translatable("mishaps.lapisworks.descs.$found")
        return Component.translatable("mishaps.lapisworks.some_hand.bad_item", expected, side, incorrect, item.count, item.hoverName)
    }

    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>): TreeList<Iota> {
        env.mishapEnvironment.dropHeldItems()
        return stack
    }
}

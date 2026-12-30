package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.OperationResult
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.ContinuationFrame
import at.petrak.hexcasting.api.casting.eval.vm.FrameForEach
import at.petrak.hexcasting.api.casting.eval.vm.SpellContinuation
import at.petrak.hexcasting.api.casting.getList
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapNotEnoughArgs
import at.petrak.hexcasting.api.casting.mishaps.MishapStackSize
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.common.lib.hex.HexEvalSounds
import net.minecraft.network.chat.Component
import net.minecraft.world.item.DyeColor

internal interface ThothStyleFrame : ContinuationFrame {
    val instructions: TreeList<Iota>
    fun remainingDatum(): TreeList<Iota>
    fun withDatum(data: TreeList<Iota>): ContinuationFrame
    fun withInstructions(code: TreeList<Iota>): ContinuationFrame
}

internal enum class ThothManipulations(private val modifies: Boolean, private val datum: Boolean) : Action {
    GET_DATUM(false, true),
    SET_DATUM(true, true),
    GET_CODE(false, false),
    SET_CODE(true, false);

    override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
        val input = if (modifies) {
            if (image.stack.isEmpty()) throw MishapNotEnoughArgs(1, 0)
            val arg = image.stack.takeRight(1).getList(0, 1)
            if (IotaType.isTooLargeToSerialize(listOf(ListIota(arg)))) throw MishapStackSize()
            arg
        } else null

        var cursor = continuation
        val prefix = ArrayList<ContinuationFrame>()
        while (cursor is SpellContinuation.NotDone && cursor.frame !is FrameForEach && cursor.frame !is ThothStyleFrame) {
            prefix.add(cursor.frame)
            cursor = cursor.next
        }
        if (cursor !is SpellContinuation.NotDone) throw MishapNoEditableThoth()
        val frame = cursor.frame
        if (input != null) {
            val replacement = when (frame) {
                is FrameForEach -> if (datum) frame.copy(data = input) else frame.copy(code = input)
                is ThothStyleFrame -> if (datum) frame.withDatum(input) else frame.withInstructions(input)
                else -> throw MishapNoEditableThoth()
            }
            var next = cursor.next.pushFrame(replacement)
            for (earlier in prefix.asReversed()) next = next.pushFrame(earlier)
            return OperationResult(image.withUsedOp().copy(stack = image.stack.dropRight(1)),
                emptyList(), next, HexEvalSounds.NORMAL_EXECUTE.get())
        }
        val result = when (frame) {
            is FrameForEach -> if (datum) frame.data else frame.code
            is ThothStyleFrame -> if (datum) frame.remainingDatum() else frame.instructions
            else -> throw MishapNoEditableThoth()
        }
        val output = ListIota(result)
        if (IotaType.isTooLargeToSerialize(listOf(output))) throw MishapStackSize()
        return OperationResult(image.withUsedOp().copy(stack = image.stack.appended(output)),
            emptyList(), continuation, HexEvalSounds.NORMAL_EXECUTE.get())
    }
}

private class MishapNoEditableThoth : Mishap() {
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.MAGENTA)
    override fun errorMessage(env: CastingEnvironment, errorCtx: Context) = Component.translatable("mishap.lapisworks.requires_thoth")
    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack
}

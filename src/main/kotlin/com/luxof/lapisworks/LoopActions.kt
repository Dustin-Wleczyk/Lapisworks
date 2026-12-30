package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.eval.CastResult
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.OperationResult
import at.petrak.hexcasting.api.casting.eval.ResolvedPatternType
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM
import at.petrak.hexcasting.api.casting.eval.vm.ContinuationFrame
import at.petrak.hexcasting.api.casting.eval.vm.FrameEvaluate
import at.petrak.hexcasting.api.casting.eval.vm.FrameFinishEval
import at.petrak.hexcasting.api.casting.eval.vm.SpellContinuation
import at.petrak.hexcasting.api.casting.getEvaluatable
import at.petrak.hexcasting.api.casting.getInt
import at.petrak.hexcasting.api.casting.getPositiveInt
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.mishaps.MishapNotEnoughArgs
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.common.lib.hex.HexEvalSounds
import com.mojang.serialization.Codec
import com.mojang.serialization.MapCodec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.server.level.ServerLevel
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

internal object LoopActions {
    private val frames = DeferredRegister.create(HexRegistries.CONTINUATION_TYPE, Lapisworks.MOD_ID)
    private val iotas = TreeList.codecOf(IotaType.TYPED_CODEC)
    private val stream = IotaType.TYPED_STREAM_CODEC.apply(TreeList.streamCodecOp())

    fun register(bus: IEventBus) {
        frames.register("execute_many_times", Supplier { RepeatFrame.TYPE })
        frames.register("for_n_in_range", Supplier { RangeFrame.TYPE })
        frames.register(bus)
    }

    object Repeat : Action {
        override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
            val args = image.arguments(2)
            val code = args.codeAt(1)
            val count = args.getInt(0, 2)
            val stack = image.stack.dropRight(2)
            val next = if (count > 0) continuation.withBarrier().pushFrame(RepeatFrame(code, stack, count)) else continuation
            return OperationResult(image.withUsedOp().copy(stack = stack), emptyList(), next, HexEvalSounds.THOTH.get())
        }
    }

    object Range : Action {
        override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
            val args = image.arguments(3)
            val code = args.codeAt(2)
            val start = args.getInt(0, 3)
            val end = args.getInt(1, 3)
            val stack = image.stack.dropRight(3)
            if (start == end)
                return OperationResult(image.withUsedOp().copy(stack = stack), emptyList(), continuation, HexEvalSounds.THOTH.get())
            val next = continuation.withBarrier().pushFrame(RangeFrame(code, stack, TreeList.empty(), start, end))
            return OperationResult(image.withUsedOp().copy(stack = TreeList.empty()), emptyList(), next, HexEvalSounds.THOTH.get())
        }
    }

    object Halt : Action {
        override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
            val args = image.arguments(1)
            var remaining = args.getPositiveInt(0, 1)
            var stack = image.stack.dropRight(1)
            var next = continuation
            while (remaining > 0 && next is SpellContinuation.NotDone) {
                val (boundary, unwound) = next.frame.breakDownwards(stack)
                if (boundary) remaining--
                stack = unwound
                next = next.next
            }
            if (remaining > 0) stack = TreeList.empty()
            return OperationResult(image.withUsedOp().copy(stack = stack), emptyList(), next, HexEvalSounds.SPELL.get())
        }
    }

    private fun CastingImage.arguments(count: Int): TreeList<Iota> {
        if (stack.size < count) throw MishapNotEnoughArgs(count, stack.size)
        return stack.takeRight(count)
    }

    private fun TreeList<Iota>.codeAt(index: Int): TreeList<Iota> =
        getEvaluatable(index, size).map({ TreeList.empty<Iota>().appended(it) }, { it })

    private fun SpellContinuation.withBarrier(): SpellContinuation =
        if (this is SpellContinuation.NotDone && frame is FrameFinishEval) this else pushFrame(FrameFinishEval)

    private data class RepeatFrame(
        val code: TreeList<Iota>, val base: TreeList<Iota>, val remaining: Int
    ) : ContinuationFrame {
        override val type get() = TYPE

        override fun breakDownwards(stack: TreeList<Iota>) = true to stack

        override fun evaluate(continuation: SpellContinuation, level: ServerLevel, harness: CastingVM): CastResult {
            val image = harness.image.withResetEscape().copy(stack = base)
            if (remaining == 0) return result(code, continuation, image)
            val next = continuation.pushFrame(copy(remaining = remaining - 1)).pushFrame(FrameEvaluate(code, true))
            return result(code, next, image.withUsedOp())
        }

        override fun size() = code.size + base.size

        companion object {
            val TYPE = object : ContinuationFrame.Type<RepeatFrame> {
                override fun codec(): MapCodec<RepeatFrame> = RecordCodecBuilder.mapCodec { instance ->
                    instance.group(
                        iotas.fieldOf("instrs").forGetter(RepeatFrame::code),
                        iotas.fieldOf("baseStack").forGetter(RepeatFrame::base),
                        Codec.intRange(0, Int.MAX_VALUE).fieldOf("howManyTimes").forGetter(RepeatFrame::remaining)
                    ).apply(instance, ::RepeatFrame)
                }

                override fun streamCodec(): StreamCodec<RegistryFriendlyByteBuf, RepeatFrame> = StreamCodec.composite(
                    stream, RepeatFrame::code,
                    stream, RepeatFrame::base,
                    ByteBufCodecs.VAR_INT, RepeatFrame::remaining,
                    ::RepeatFrame
                )
            }
        }
    }

    private data class RangeFrame(
        val code: TreeList<Iota>, val base: TreeList<Iota>, val results: TreeList<Iota>, val cursor: Int, val end: Int
    ) : ContinuationFrame {
        override val type get() = TYPE

        override fun breakDownwards(stack: TreeList<Iota>) = true to base.appended(ListIota(results.appendedAll(stack)))

        override fun evaluate(continuation: SpellContinuation, level: ServerLevel, harness: CastingVM): CastResult {
            val accumulated = results.appendedAll(harness.image.stack)
            val image = harness.image.withResetEscape()
            if (cursor == end) return result(code, continuation, image.copy(stack = base.appended(ListIota(accumulated))))
            val offset = if (cursor < end) 1 else -1
            val following = copy(results = accumulated, cursor = cursor + offset)
            val next = continuation.pushFrame(following).pushFrame(FrameEvaluate(code, true))
            return result(code, next, image.withUsedOp().copy(stack = TreeList.from(listOf(DoubleIota(cursor.toDouble())))))
        }

        override fun size() = code.size + base.size + results.size

        companion object {
            val TYPE = object : ContinuationFrame.Type<RangeFrame> {
                override fun codec(): MapCodec<RangeFrame> = RecordCodecBuilder.mapCodec { instance ->
                    instance.group(
                        iotas.fieldOf("code").forGetter(RangeFrame::code),
                        iotas.fieldOf("base_stack").forGetter(RangeFrame::base),
                        iotas.fieldOf("accumulator").forGetter(RangeFrame::results),
                        Codec.INT.fieldOf("cursor").forGetter(RangeFrame::cursor),
                        Codec.INT.fieldOf("end").forGetter(RangeFrame::end)
                    ).apply(instance, ::RangeFrame)
                }

                override fun streamCodec(): StreamCodec<RegistryFriendlyByteBuf, RangeFrame> = StreamCodec.composite(
                    stream, RangeFrame::code,
                    stream, RangeFrame::base,
                    stream, RangeFrame::results,
                    ByteBufCodecs.VAR_INT, RangeFrame::cursor,
                    ByteBufCodecs.VAR_INT, RangeFrame::end,
                    ::RangeFrame
                )
            }
        }
    }

    private fun result(code: TreeList<Iota>, continuation: SpellContinuation, image: CastingImage) =
        CastResult(ListIota(code), continuation, image, emptyList(), ResolvedPatternType.EVALUATED, HexEvalSounds.THOTH.get())
}

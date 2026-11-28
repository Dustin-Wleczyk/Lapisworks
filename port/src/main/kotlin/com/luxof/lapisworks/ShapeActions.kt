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
import at.petrak.hexcasting.api.casting.getBool
import at.petrak.hexcasting.api.casting.getEvaluatable
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapEvalTooMuch
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.casting.mishaps.MishapNotEnoughArgs
import at.petrak.hexcasting.api.casting.mishaps.MishapStackSize
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.common.lib.hex.HexEvalSounds
import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import com.mojang.serialization.MapCodec
import com.mojang.serialization.codecs.RecordCodecBuilder
import io.netty.buffer.ByteBuf
import net.minecraft.core.BlockPos
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier
import kotlin.math.max
import kotlin.math.min

internal object ShapeActions {
    private val frames = DeferredRegister.create(HexRegistries.CONTINUATION_TYPE, Lapisworks.MOD_ID)

    fun register(bus: IEventBus) {
        frames.register("shape", Supplier { ShapeFrame.TYPE })
        frames.register("shape_datum", Supplier { ShapeDatumFrame.TYPE })
        frames.register(bus)
    }

    object Cuboid : Action {
        override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
            val args = image.arguments(4)
            val program = args.program()
            val a = args.finiteVector(1)
            val b = args.finiteVector(2)
            val lower = Vec3(min(a.x, b.x), min(a.y, b.y), min(a.z, b.z))
            val upper = Vec3(max(a.x, b.x), max(a.y, b.y), max(a.z, b.z))
            val span = upper.subtract(lower)
            if (!span.isFinite || max(span.x, max(span.y, span.z)) > Int.MAX_VALUE) throw MishapEvalTooMuch()
            val dimensions = BlockPos.containing(span)
            if (!validDimensions(dimensions)) throw MishapEvalTooMuch()
            return begin(image, continuation, 4, program, Shape(lower, dimensions, 0, args.getBool(3, 4)))
        }
    }

    class Sphere(private val hollow: Boolean) : Action {
        override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
            val args = image.arguments(3)
            val program = args.program()
            val center = args.finiteVector(1)
            val radius = args.getIntBetween(2, 1, 64, 3)
            val width = 2 * radius + 1
            val lower = center.subtract(radius.toDouble(), radius.toDouble(), radius.toDouble())
            return begin(image, continuation, 3, program, Shape(lower, BlockPos(width, width, width), radius, hollow))
        }
    }

    private fun CastingImage.arguments(count: Int): TreeList<Iota> {
        if (stack.size < count) throw MishapNotEnoughArgs(count, stack.size)
        return stack.takeRight(count)
    }

    private fun TreeList<Iota>.program(): TreeList<Iota> = getEvaluatable(0, size)
        .map({ TreeList.empty<Iota>().appended(it) }, { it })

    private fun TreeList<Iota>.finiteVector(index: Int): Vec3 {
        val vec = getVec3(index, size)
        if (!vec.isFinite) throw MishapInvalidIota.ofType(get(index), size - 1 - index, "vector")
        return vec
    }

    private fun validDimensions(size: BlockPos): Boolean {
        if (size.x < 0 || size.y < 0 || size.z < 0) return false
        return size.z == 0 || size.x.toLong() * size.y <= Long.MAX_VALUE / size.z
    }

    private fun begin(image: CastingImage, continuation: SpellContinuation, argc: Int,
                      code: TreeList<Iota>, shape: Shape): OperationResult {
        val base = image.stack.dropRight(argc)
        val next = if (shape.volume == 0L) continuation else {
            val outside = if (continuation is SpellContinuation.NotDone && continuation.frame is FrameFinishEval)
                continuation else continuation.pushFrame(FrameFinishEval)
            outside.pushFrame(ShapeFrame(code, base, shape, 0))
        }
        return OperationResult(image.withUsedOp().copy(stack = base), emptyList(), next, HexEvalSounds.THOTH.get())
    }

    private data class Shape(val origin: Vec3, val size: BlockPos, val radius: Int, val hollow: Boolean) {
        val volume = size.x.toLong() * size.y * size.z

        fun nextPoint(index: Long): Pair<Long, Vec3>? {
            val xy = size.x.toLong() * size.y
            var at = index
            while (at < volume) {
                val x = (at % size.x).toInt()
                val y = (at / size.x % size.y).toInt()
                val z = (at / xy).toInt()
                at++
                if (radius > 0) {
                    val dx = x - radius
                    val dy = y - radius
                    val dz = z - radius
                    val squared = dx * dx + dy * dy + dz * dz
                    if (squared > radius * radius || hollow && squared < (radius - 1) * (radius - 1)) continue
                } else if (hollow && y in 1 until size.y - 1 && z in 1 until size.z - 1 && x in 1 until size.x - 1) {
                    at += size.x - 2L - x
                    continue
                }
                return at to origin.add(x.toDouble(), y.toDouble(), z.toDouble())
            }
            return null
        }

        companion object {
            val CODEC: Codec<Shape> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Vec3.CODEC.fieldOf("origin").forGetter(Shape::origin),
                    BlockPos.CODEC.fieldOf("size").forGetter(Shape::size),
                    Codec.intRange(0, 64).fieldOf("radius").forGetter(Shape::radius),
                    Codec.BOOL.fieldOf("hollow").forGetter(Shape::hollow)
                ).apply(instance, ::Shape)
            }.validate { shape ->
                val diameter = shape.radius * 2 + 1
                if (shape.origin.isFinite && validDimensions(shape.size)
                    && (shape.radius == 0 || shape.size == BlockPos(diameter, diameter, diameter))) DataResult.success(shape)
                else DataResult.error { "Invalid Lapisworks shape bounds" }
            }
            private val DIMENSIONS_STREAM: StreamCodec<ByteBuf, BlockPos> = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, { it.x }, ByteBufCodecs.VAR_INT, { it.y },
                ByteBufCodecs.VAR_INT, { it.z }, ::BlockPos
            )
            val STREAM_CODEC = StreamCodec.composite(
                Vec3.STREAM_CODEC, Shape::origin, DIMENSIONS_STREAM, Shape::size,
                ByteBufCodecs.VAR_INT, Shape::radius, ByteBufCodecs.BOOL, Shape::hollow, ::Shape
            )
        }
    }

    private fun evaluateShape(
        continuation: SpellContinuation, harness: CastingVM, code: TreeList<Iota>, base: TreeList<Iota>,
        instruction: Pair<ContinuationFrame, Iota>?,
    ): CastResult {
        var image = harness.image.withResetEscape().copy(stack = base)
        var next = continuation
        if (instruction != null) {
            val (frame, datum) = instruction
            image = image.withUsedOp().copy(stack = base.appended(datum))
            next = continuation.pushFrame(frame).pushFrame(FrameEvaluate(code, true))
        }
        return CastResult(ListIota(code), next, image, emptyList(), ResolvedPatternType.EVALUATED, HexEvalSounds.THOTH.get())
    }

    private data class ShapeDatumFrame(
        val code: TreeList<Iota>, val base: TreeList<Iota>, val data: TreeList<Iota>,
    ) : ThothStyleFrame {
        override val type get() = TYPE
        override val instructions get() = code
        override fun remainingDatum() = data
        override fun withDatum(data: TreeList<Iota>) = copy(data = data)
        override fun withInstructions(code: TreeList<Iota>) = copy(code = code)
        override fun breakDownwards(stack: TreeList<Iota>) = true to stack
        override fun size() = code.size + base.size + data.size

        override fun evaluate(continuation: SpellContinuation, level: ServerLevel, harness: CastingVM): CastResult =
            evaluateShape(continuation, harness, code, base,
                if (data.isEmpty()) null else copy(data = data.tail()) to data.head())

        companion object {
            val TYPE = object : ContinuationFrame.Type<ShapeDatumFrame> {
                override fun codec(): MapCodec<ShapeDatumFrame> = RecordCodecBuilder.mapCodec { instance ->
                    val iotas = TreeList.codecOf(IotaType.TYPED_CODEC)
                    instance.group(
                        iotas.fieldOf("code").forGetter(ShapeDatumFrame::code),
                        iotas.fieldOf("base_stack").forGetter(ShapeDatumFrame::base),
                        iotas.fieldOf("data").forGetter(ShapeDatumFrame::data),
                    ).apply(instance, ::ShapeDatumFrame)
                }

                override fun streamCodec(): StreamCodec<RegistryFriendlyByteBuf, ShapeDatumFrame> {
                    val iotas = IotaType.TYPED_STREAM_CODEC.apply(TreeList.streamCodecOp())
                    return StreamCodec.composite(iotas, ShapeDatumFrame::code, iotas, ShapeDatumFrame::base,
                        iotas, ShapeDatumFrame::data, ::ShapeDatumFrame)
                }
            }
        }
    }

    private data class ShapeFrame(val code: TreeList<Iota>, val base: TreeList<Iota>, val shape: Shape, val cursor: Long)
        : ThothStyleFrame {
        override val type get() = TYPE
        override val instructions get() = code

        override fun breakDownwards(stack: TreeList<Iota>) = true to stack

        override fun remainingDatum(): TreeList<Iota> {
            val data = ArrayList<Iota>()
            var at = cursor
            while (true) {
                val (following, point) = shape.nextPoint(at) ?: return TreeList.from(data)
                if (data.size >= IotaType.MAX_SERIALIZATION_TOTAL - 1) throw MishapStackSize()
                data.add(Vec3Iota(point))
                at = following
            }
        }

        override fun withDatum(data: TreeList<Iota>) = ShapeDatumFrame(code, base, data)
        override fun withInstructions(code: TreeList<Iota>) = copy(code = code)

        override fun evaluate(continuation: SpellContinuation, level: ServerLevel, harness: CastingVM): CastResult {
            val next = shape.nextPoint(cursor)?.let { (following, point) -> copy(cursor = following) to Vec3Iota(point) }
            return evaluateShape(continuation, harness, code, base, next)
        }

        override fun size() = code.size + base.size

        companion object {
            val TYPE = object : ContinuationFrame.Type<ShapeFrame> {
                override fun codec(): MapCodec<ShapeFrame> = RecordCodecBuilder.mapCodec { instance ->
                    val iotas = TreeList.codecOf(IotaType.TYPED_CODEC)
                    instance.group(
                        iotas.fieldOf("code").forGetter(ShapeFrame::code),
                        iotas.fieldOf("base_stack").forGetter(ShapeFrame::base),
                        Shape.CODEC.fieldOf("shape").forGetter(ShapeFrame::shape),
                        Codec.LONG.validate { index ->
                            if (index >= 0) DataResult.success(index) else DataResult.error { "Negative shape cursor" }
                        }.fieldOf("cursor").forGetter(ShapeFrame::cursor)
                    ).apply(instance, ::ShapeFrame)
                }

                override fun streamCodec(): StreamCodec<RegistryFriendlyByteBuf, ShapeFrame> {
                    val iotas = IotaType.TYPED_STREAM_CODEC.apply(TreeList.streamCodecOp())
                    return StreamCodec.composite(
                        iotas, ShapeFrame::code, iotas, ShapeFrame::base, Shape.STREAM_CODEC, ShapeFrame::shape,
                        ByteBufCodecs.VAR_LONG, ShapeFrame::cursor, ::ShapeFrame
                    )
                }
            }
        }
    }
}

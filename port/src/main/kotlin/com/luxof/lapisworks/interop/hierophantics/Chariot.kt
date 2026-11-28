package com.luxof.lapisworks.interop.hierophantics

import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.ActionRegistryEntry
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getDouble
import at.petrak.hexcasting.api.casting.getList
import at.petrak.hexcasting.api.casting.getPositiveIntUnder
import at.petrak.hexcasting.api.casting.getPositiveIntUnderInclusive
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import at.petrak.hexcasting.api.misc.MediaConstants
import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.interop.hierophantics.blocks.ChariotMind
import com.luxof.lapisworks.interop.hierophantics.blocks.ChariotMindEntity
import com.luxof.lapisworks.interop.hierophantics.data.AmalgamationIota
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.block.BedBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.properties.BedPart
import net.minecraft.world.level.material.MapColor
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import java.util.function.Supplier

object Chariot {
    internal val FLAY_BED = ResourceKey.create(Registries.BLOCK, Identifier.parse("hierophantics:flay_bed"))
    private val blocks = DeferredRegister.createBlocks(Lapisworks.MOD_ID)
    private val items = DeferredRegister.createItems(Lapisworks.MOD_ID)
    private val entities = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Lapisworks.MOD_ID)
    private val actions = DeferredRegister.create(HexRegistries.ACTION, Lapisworks.MOD_ID)
    private val iotas = DeferredRegister.create(HexRegistries.IOTA_TYPE, Lapisworks.MOD_ID)
    private val attachments = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Lapisworks.MOD_ID)
    private val fused = attachments.register("fused_amalgamations", Supplier {
        AttachmentType.builder(Supplier { emptyList<AmalgamationIota.Data>() })
            .serialize(AmalgamationIota.DATA.codec().listOf().fieldOf("amalgamations")) { it.isNotEmpty() }
            .build()
    })
    private val ingredients = DeferredRegister.create(
        at.petrak.hexcasting.common.lib.HexRegistries.BRAINSWEEPEE_INGREDIENT, Lapisworks.MOD_ID
    )
    @JvmField val MIND = blocks.registerBlock("chariotmind", ::ChariotMind, Supplier {
        BlockBehaviour.Properties.ofFullCopy(Lapisworks.MIND.get()).mapColor(MapColor.COLOR_LIGHT_GRAY)
    })
    @JvmField val MIND_ITEM = items.registerSimpleBlockItem(MIND)
    @JvmField val MIND_ENTITY = entities.register("chariotmind", Supplier {
        BlockEntityType(::ChariotMindEntity, MIND.get())
    })
    @JvmField val LESSER_FISHERMAN = ingredients.register("lesser_fisherman", Supplier {
        LesserFishermanIngredient.Type()
    })

    init {
        iotas.register("amalgamation", Supplier { AmalgamationIota.TYPE })
        action("get_amalgamation", "qaqqaqqa", HexDir.NORTH_EAST, 1) { args, env ->
            val pos = args.getBlockPos(0, 1)
            env.assertPosInRange(pos)
            listOf(AmalgamationIota(container(env, pos).data()))
        }
        query("get_amalgam_notiflevel", "waqaaqawqqwqqwq", HexDir.NORTH_WEST) { DoubleIota(it.loudness().toDouble()) }
        query("get_amalgam_range", "qqqwqwqqqaqqqwqwqqqqaqqa", HexDir.NORTH_EAST) { DoubleIota(it.range()) }
        query("get_amalgam_greater", "qwewqaqwewqqaqqa", HexDir.NORTH_EAST) { BooleanIota(!it.lesser()) }
        query("get_amalgam_err", "eqaqqaqqadqeqaqqaqqad", HexDir.NORTH_WEST) { DoubleIota(it.error()) }
        query("get_amalgam_hex", "qaqqaqqadaqdee", HexDir.NORTH_EAST) { ListIota(it.program()) }
        action("get_self_amalgams_num", "qwedewqqaqqa", HexDir.NORTH_EAST, 0) { _, env ->
            val player = env.castingEntity as? ServerPlayer ?: throw MishapBadCaster()
            listOf(DoubleIota(embedded(player).size.toDouble()))
        }
        action("remove_self_amalgam", "edeedeed", HexDir.NORTH_WEST, 1) { args, env ->
            val player = env.castingEntity as? ServerPlayer ?: throw MishapBadCaster()
            val list = embedded(player).toMutableList()
            list.removeAt(args.getPositiveIntUnder(0, list.size, 1))
            if (list.isEmpty()) player.removeData(fused) else player.setData(fused, list.toList())
            emptyList()
        }

        edit("set_amalgam_notiflevel", "wdeddedweeweewe", HexDir.NORTH_EAST) { data, args, _ ->
            replace(data, loudness = args.getPositiveIntUnderInclusive(1, 3, 2))
        }
        edit("set_amalgam_range", "eeeweweeedeeeweweeeedeed", HexDir.NORTH_WEST) { data, args, _ ->
            val range = args.getDouble(1, 2)
            if (!range.isFinite() || range !in 0.0..data.maximumRange()) {
                throw MishapInvalidIota.ofType(args[1], 0, "lapisworks.amalgamation_range")
            }
            replace(data, range = range)
        }
        edit("set_amalgam_hex", "edeedeedadeaqq", HexDir.NORTH_WEST) { data, args, env ->
            val program = args.getList(1, 2).toList()
            val player = env.castingEntity as? ServerPlayer
            if (player != null) {
                MishapOthersName.getTrueNameMishapFromDatum(env.world, ListIota(program), player)?.let { throw it }
            }
            val next = replace(data, program = program)
            if (IotaType.isTooLargeToSerialize(listOf(AmalgamationIota(next)))) {
                throw MishapInvalidIota.ofType(args[1], 0, "lapisworks.amalgamation_program")
            }
            next
        }
    }

    @JvmStatic
    fun register(bus: IEventBus) {
        blocks.register(bus)
        items.register(bus)
        entities.register(bus)
        actions.register(bus)
        iotas.register(bus)
        ingredients.register(bus)
        attachments.register(bus)
        ChariotCounterspells.register(bus)
    }

    internal fun embedded(player: ServerPlayer): List<AmalgamationIota.Data> =
        player.getExistingData(fused).orElse(emptyList())

    internal fun embed(env: CastingEnvironment, bed: BlockPos, source: BlockPos): SpellAction.Result {
        val world = env.world
        val carrier = container(env, source)
        val bedEntity = world.getBlockEntity(bed) ?: throw MishapBadBlock.of(bed, "lapisworks.flay_bed")
        val sleeper = playerInBed(world, bed)
        if (sleeper != null && !canEmbed(sleeper)) throw MishapBadBlock.of(bed, "lapisworks.fused_amalgamations_full")
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (world.getBlockEntity(source) !== carrier || world.getBlockEntity(bed) !== bedEntity ||
                    !env.canEditBlockAt(source) || !env.canEditBlockAt(bed) ||
                    playerInBed(world, bed) !== sleeper || (sleeper != null && !canEmbed(sleeper))) return
                val next = carrier.data()
                if (world.setBlock(source, Lapisworks.MIND.get().defaultBlockState(), Block.UPDATE_ALL) && sleeper != null) {
                    sleeper.setData(fused, embedded(sleeper) + next)
                }
            }
        }
        return SpellAction.Result(effect, 5 * MediaConstants.CRYSTAL_UNIT,
            listOf(ParticleSpray.burst(env.mishapSprayPos(), 10.0, 50)))
    }

    private fun canEmbed(player: ServerPlayer) = embedded(player).size < Lapisworks.maxFusedAmalgamations.get()

    private fun playerInBed(world: ServerLevel, pos: BlockPos): ServerPlayer? {
        val state = world.getBlockState(pos)
        if (!state.`is`(FLAY_BED)) return null
        val head = if (state.getValue(BedBlock.PART) == BedPart.HEAD) pos
            else pos.relative(state.getValue(BedBlock.FACING))
        val headState = world.getBlockState(head)
        if (!headState.`is`(FLAY_BED) || !headState.getValue(BedBlock.OCCUPIED)) return null
        return world.getEntitiesOfClass(ServerPlayer::class.java, AABB(head).inflate(0.3)) {
            it.isAlive && it.isSleeping && it.sleepingPos.orElse(null) == head
        }.firstOrNull()
    }

    private fun query(path: String, drawing: String, direction: HexDir, read: (AmalgamationIota.Data) -> Iota) {
        action(path, drawing, direction, 1) { args, _ -> listOf(args[0], read(snapshot(args[0], 0))) }
    }

    private fun edit(path: String, drawing: String, direction: HexDir,
                     change: (AmalgamationIota.Data, List<Iota>, CastingEnvironment) -> AmalgamationIota.Data) {
        action(path, drawing, direction, 2) { args, env ->
            val reference = snapshot(args[0], 1)
            val pos = reference.origin().pos()
            if (reference.origin().dimension() != env.world.dimension()) throw invalidContainer(pos)
            env.assertPosInRangeForEditing(pos)
            val carrier = container(env, pos)
            val data = carrier.data()
            if (data.originId() != reference.originId()) throw invalidContainer(pos)
            val next = change(data, args, env)
            carrier.update(next)
            listOf(AmalgamationIota(next))
        }
    }

    private fun action(path: String, drawing: String, direction: HexDir, count: Int,
                       perform: (List<Iota>, CastingEnvironment) -> List<Iota>) {
        actions.register(path) { ->
            ActionRegistryEntry(HexPattern.fromAngleString(drawing, direction), object : ConstMediaAction {
                override val argc = count
                override fun execute(args: List<Iota>, env: CastingEnvironment) = perform(args, env)
            })
        }
    }

    private fun snapshot(value: Iota, stackIndex: Int) =
        (value as? AmalgamationIota)?.data() ?: throw MishapInvalidIota.ofType(value, stackIndex, "lapisworks:amalgamation")

    private fun container(env: CastingEnvironment, pos: BlockPos) =
        env.world.getBlockEntity(pos) as? ChariotMindEntity ?: throw invalidContainer(pos)

    private fun invalidContainer(pos: BlockPos) = MishapBadBlock(pos, Component.translatable("block.lapisworks.chariotmind"))

    private fun replace(data: AmalgamationIota.Data, loudness: Int = data.loudness(), range: Double = data.range(),
                        program: List<Iota> = data.program()) =
        AmalgamationIota.Data(data.origin(), data.originId(), data.lesser(), loudness, range, program)
}

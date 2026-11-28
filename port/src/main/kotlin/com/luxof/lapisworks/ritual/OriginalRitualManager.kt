package com.luxof.lapisworks.ritual

import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.pigment.FrozenPigment
import at.petrak.hexcasting.api.utils.TreeList
import com.luxof.lapisworks.blocks.readTuneableFrequency
import com.mojang.logging.LogUtils
import com.mojang.serialization.Dynamic
import java.io.IOException
import java.nio.file.Files
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.UUIDUtil
import net.minecraft.nbt.ByteTag
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.DoubleTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.LongArrayTag
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtException
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.ReportedNbtException
import net.minecraft.nbt.Tag
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.Util
import net.minecraft.util.datafix.DataFixers
import net.minecraft.util.datafix.fixes.References
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.dimension.DimensionType
import net.minecraft.world.level.storage.LevelResource

internal object OriginalRitualManager {
    private const val ORIGINAL_DATA_VERSION = 3465
    private val logger = LogUtils.getLogger()

    internal data class Import(val runs: List<ChalkRituals.Run>, val unsupported: Int)

    @JvmStatic
    fun read(world: ServerLevel): Import? {
        val root = world.server.getWorldPath(LevelResource.ROOT)
        val dimension = when (world.dimension()) {
            Level.OVERWORLD -> root
            Level.NETHER -> root.resolve("DIM-1")
            Level.END -> root.resolve("DIM1")
            else -> DimensionType.getStorageFolder(world.dimension(), root)
        }
        val source = dimension.resolve("data/lapisworks_rituals.dat")
        if (!Files.isRegularFile(source)) return null
        return try {
            val rootTag = NbtIo.readCompressed(source, NbtAccounter.create(8 * 1024 * 1024L))
            val data = rootTag.getCompound("data").orElseThrow { IllegalArgumentException("missing data envelope") }
            // The original writer nests its list; the original reader also describes a flat list.
            val rawRuns = data.get("rituals").let { if (it is CompoundTag) it.get("rituals") else it }
            require(rawRuns is ListTag) { "missing ritual list" }
            val version = rootTag.getIntOr("DataVersion", ORIGINAL_DATA_VERSION)
            val runs = rawRuns.mapIndexedNotNull { index, raw ->
                try {
                    readRun(raw as? CompoundTag ?: throw IllegalArgumentException("expected a ritual record"), world, version)
                } catch (failure: IllegalArgumentException) {
                    logger.warn("Preserved original Lapisworks ritual {} in {}: {}", index, source, failure.message)
                    null
                }
            }
            Import(runs, rawRuns.size - runs.size)
        } catch (failure: IOException) {
            logger.warn("Could not read original Lapisworks ritual manager {}", source, failure)
            null
        } catch (failure: NbtException) {
            logger.warn("Rejected original Lapisworks ritual manager {}: {}", source, failure.message)
            null
        } catch (failure: ReportedNbtException) {
            logger.warn("Could not decode original Lapisworks ritual manager {}", source, failure)
            null
        } catch (failure: IllegalArgumentException) {
            logger.warn("Could not interpret original Lapisworks ritual manager {}", source, failure)
            null
        }
    }

    @JvmStatic
    fun log(world: ServerLevel, original: Import, conflicts: Int) {
        logger.info("Original Lapisworks rituals in {}: imported {}, preserved {} unsupported, skipped {} native conflicts",
            world.dimension().identifier(), original.runs.size - conflicts, original.unsupported, conflicts)
    }

    private fun readRun(raw: CompoundTag, world: ServerLevel, version: Int): ChalkRituals.Run {
        val cursor = position(raw.compound("currentPos"))
        val facing = Direction.CODEC.parse(NbtOps.INSTANCE, raw.get("forward") ?: bad("forward"))
            .result().orElse(null) ?: bad("forward")
        val trailing = raw.getList("visitedPositions").orElseThrow { IllegalArgumentException("missing visitedPositions") }
        require(trailing.size <= 1) { "unsupported one-time trail length" }
        val trail = trailing.map { position(it as? CompoundTag ?: bad("visitedPositions")) }
        require(trail.isEmpty() || trail.single().relative(facing) == cursor) { "trail and cursor do not connect" }
        val media = raw.getLong("media").orElseThrow { IllegalArgumentException("missing media") }
        require(media >= 0) { "negative media" }
        val owner = raw.get("caster")?.let(::uuid)
        val image = readImage(raw.compound("image"), world)
        val pigment = raw.get("pigment")?.let { readPigment(it as? CompoundTag ?: bad("pigment"), world, version) }
            ?: FrozenPigment.DEFAULT.get()
        val tuned = raw.get("tuned")?.let { readFrequency(it, world) }?.takeUnless { it is NullIota }
        return ChalkRituals.Run(cursor, facing, trail.lastOrNull(), owner ?: Util.NIL_UUID, owner != null,
            media, image, pigment, tuned, null, trail)
    }

    private fun readImage(raw: CompoundTag, world: ServerLevel): CastingImage {
        require(raw.getCompound("userdata").orElseGet(::CompoundTag).isEmpty) { "unsupported casting image userdata" }
        val stack = readIotas(raw.get("stack"), world)
        val open = raw.getIntOr("open_parens", -1)
        val ops = raw.getLongOr("ops_consumed", -1)
        require(open >= 0 && ops >= 0) { "invalid casting image cursor" }
        val parens = raw.compound("parenthesized")
        val values = readIotas(parens.get("iotas"), world)
        val escaped = parens.getByteArray("escaped").orElse(null)
        require((escaped == null && values.isEmpty()) || escaped?.size == values.size) { "invalid escaped iotas" }
        require(!IotaType.isTooLargeToSerialize(stack + values)) { "casting image exceeds native iota limits" }
        val quoted = values.mapIndexed { index, iota -> CastingImage.ParenthesizedIota(iota, escaped!![index] != 0.toByte()) }
        return CastingImage(TreeList.from(stack), open, TreeList.from(quoted), raw.getBooleanOr("escape_next", false),
            false, ops, emptyMap())
    }

    private fun readIotas(raw: Tag?, world: ServerLevel): List<Iota> {
        require(raw is ListTag && raw.size < IotaType.MAX_SERIALIZATION_TOTAL) { "unsupported old iota list" }
        return raw.map { readIota(it as? CompoundTag ?: bad("stored iota"), world) }
    }

    private fun readIota(raw: CompoundTag, world: ServerLevel): Iota =
        readTuneableFrequency(raw, world.registryAccess()) ?: bad("unsupported stored iota")

    private fun readFrequency(raw: Tag, world: ServerLevel): Iota {
        if (raw is CompoundTag && (raw.contains("hexcasting:type") || raw.contains("type"))) return readIota(raw, world)
        // The original ritual writer stored the unwrapped payload for its frequency.
        val type = when (raw) {
            is ByteTag -> "hexcasting:boolean"
            is DoubleTag -> "hexcasting:double"
            is LongArrayTag -> "hexcasting:vec3"
            is ListTag -> "hexcasting:list"
            is CompoundTag -> if (raw.contains("start_dir") && raw.contains("angles")) "hexcasting:pattern" else bad("tuned")
            else -> bad("tuned")
        }
        val envelope = CompoundTag()
        envelope.putString("hexcasting:type", type)
        envelope.put("hexcasting:data", raw)
        return readIota(envelope, world)
    }

    private fun readPigment(raw: CompoundTag, world: ServerLevel, version: Int): FrozenPigment {
        val owner = uuid(raw.get("owner") ?: bad("pigment owner"))
        val original = raw.compound("stack")
        val fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, Dynamic(NbtOps.INSTANCE, original),
            version, SharedConstants.getCurrentVersion().dataVersion().version()).value
        val item = ItemStack.CODEC.parse(world.registryAccess().createSerializationContext(NbtOps.INSTANCE), fixed)
            .result().orElse(null) ?: bad("pigment item")
        require(!item.isEmpty) { "empty pigment item" }
        return FrozenPigment(item, owner)
    }

    private fun position(tag: CompoundTag) = BlockPos(
        tag.getInt("x").orElseThrow { IllegalArgumentException("missing x") },
        tag.getInt("y").orElseThrow { IllegalArgumentException("missing y") },
        tag.getInt("z").orElseThrow { IllegalArgumentException("missing z") },
    )

    private fun uuid(tag: Tag) = UUIDUtil.CODEC.parse(NbtOps.INSTANCE, tag).result().orElse(null) ?: bad("owner UUID")

    private fun CompoundTag.compound(key: String) = getCompound(key).orElseThrow { IllegalArgumentException("missing $key") }

    private fun bad(field: String): Nothing = throw IllegalArgumentException(field)
}

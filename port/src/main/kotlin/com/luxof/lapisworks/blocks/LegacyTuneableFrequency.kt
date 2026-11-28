package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.casting.eval.vm.LegacyContinuationNbt
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.GarbageIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.ByteTag
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.LongArrayTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.RegistryOps
import net.minecraft.world.phys.Vec3

internal fun readTuneableFrequency(tag: CompoundTag, registries: HolderLookup.Provider): Iota? {
    val ops = RegistryOps.create(NbtOps.INSTANCE, registries)
    if (tag.contains("type")) {
        val decoded = IotaType.TYPED_CODEC.parse(ops, tag).result().orElse(null)
        if (decoded !is GarbageIota || tag.getStringOr("type", "") == "hexcasting:garbage") return decoded
        return null
    }
    if (!tag.contains("hexcasting:type")) return null
    return try {
        OriginalTuneableFrequency(ops).read(tag, 0)
    } catch (_: IllegalArgumentException) {
        null
    }
}

private class OriginalTuneableFrequency(private val ops: RegistryOps<Tag>) {
    private var elements = 0

    fun read(source: CompoundTag, depth: Int): Iota {
        require(++elements < IotaType.MAX_SERIALIZATION_TOTAL && depth < IotaType.MAX_SERIALIZATION_DEPTH)
        val type = source.getStringOr("hexcasting:type", "")
        val payload = source.get("hexcasting:data")
        return when (type) {
            "hexcasting:double", "hexcasting:pattern" -> {
                val original = ListTag().apply { add(source) }
                decode(LegacyContinuationNbt.iotas(original).first())
            }
            "hexcasting:boolean" -> {
                require(payload is ByteTag && payload.byteValue() in 0..1)
                BooleanIota(payload.byteValue() != 0.toByte())
            }
            "hexcasting:vec3" -> Vec3Iota(vector(requireNotNull(payload)))
            "hexcasting:list" -> {
                require(payload is ListTag && payload.size < IotaType.MAX_SERIALIZATION_TOTAL)
                ListIota(payload.map {
                    require(it is CompoundTag)
                    read(it, depth + 1)
                })
            }
            "hexcasting:null" -> NullIota()
            "hexcasting:garbage" -> GarbageIota()
            "moreiotas:string" -> {
                require(payload is StringTag)
                decode(CompoundTag().apply {
                    putString("type", type)
                    put("value", payload)
                })
            }
            else -> throw IllegalArgumentException("Unsupported original Tuneable Amethyst frequency type")
        }
    }

    private fun decode(tag: Tag): Iota {
        val result = requireNotNull(IotaType.TYPED_CODEC.parse(ops, tag).result().orElse(null))
        require(result !is GarbageIota)
        return result
    }

    private fun vector(payload: Tag): Vec3 {
        val point = when (payload) {
            is LongArrayTag -> {
                val values = payload.asLongArray
                require(values.size == 3)
                Vec3(Double.fromBits(values[0]), Double.fromBits(values[1]), Double.fromBits(values[2]))
            }
            is CompoundTag -> Vec3(
                payload.getDoubleOr("x", Double.NaN),
                payload.getDoubleOr("y", Double.NaN),
                payload.getDoubleOr("z", Double.NaN),
            )
            else -> throw IllegalArgumentException("Unsupported original Tuneable Amethyst vector")
        }
        require(point.isFinite)
        return point
    }
}

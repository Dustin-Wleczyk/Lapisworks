package com.luxof.lapisworks

import com.mojang.serialization.Codec
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeInstance
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.storage.ValueInput

internal object HistoricalBodilyEnhancements {
    const val UNCONVERTED = "lapisworks:unconverted_bodily_enhancements"

    private val bakedAttributes = mapOf(
        "LAPISWORKS_JUICED_FISTS" to BodilyEnhancement.ATTACK,
        "LAPISWORKS_JUICED_SKIN" to BodilyEnhancement.HEART,
        "LAPISWORKS_JUICED_FEET" to BodilyEnhancement.FEET,
    )
    private val originalEnchantments = listOf(
        GreatBodyEnchant.FIERY_FISTS,
        GreatBodyEnchant.LIGHTNING,
        GreatBodyEnchant.FALL,
        GreatBodyEnchant.LONG_BREATH,
        GreatBodyEnchant.FIRE_RESISTANCE,
    )

    @JvmStatic
    fun importFrom(entity: LivingEntity, input: ValueInput): CompoundTag? {
        if (entity.level().isClientSide) return null
        val unconverted = input.read(UNCONVERTED, CompoundTag.CODEC).orElse(null) ?: CompoundTag()
        for ((key, enhancement) in bakedAttributes) {
            importField(input, unconverted, key) { importBakedAttribute(entity, input, enhancement, it) }
        }
        importField(input, unconverted, "LAPISWORKS_JUICED_REACH") { importReach(entity, it) }
        importField(input, unconverted, "LAPISWORKS_ENCHANTMENTS") { importEnchantments(entity, it) }
        return unconverted.takeUnless { it.isEmpty }
    }

    private inline fun importField(
        input: ValueInput, unconverted: CompoundTag, key: String, convert: (Tag) -> Boolean,
    ) {
        val original = input.read(key, Codec.PASSTHROUGH).orElse(null)?.convert(NbtOps.INSTANCE)?.value ?: return
        if (!convert(original)) unconverted.put(key, original.copy())
    }

    private fun importBakedAttribute(
        entity: LivingEntity, input: ValueInput, enhancement: BodilyEnhancement, tag: Tag,
    ): Boolean {
        val amount = tag.asDouble().orElse(null) ?: return false
        if (!amount.isFinite() || amount < 0.0) return false
        if (amount == 0.0) return true
        val attribute = entity.getAttribute(enhancement.attribute) ?: return false
        if (attribute.getModifier(enhancement.id) != null) return true
        // Player loading refreshes movement speed from abilities after loading the saved attributes.
        val walkingPlayer = (entity as? Player)?.takeIf { enhancement == BodilyEnhancement.FEET }
        val bakedBase = if (walkingPlayer == null) attribute.baseValue else {
            input.read("attributes", AttributeInstance.Packed.LIST_CODEC).orElse(emptyList())
                .firstOrNull { it.attribute() == enhancement.attribute }?.baseValue() ?: return false
        }
        val base = bakedBase - amount
        if (!base.isFinite() || enhancement.attribute.value().sanitizeValue(base) != base) return false
        walkingPlayer?.abilities?.setWalkingSpeed(base.toFloat())
        attribute.baseValue = base
        enhancement.apply(attribute, amount)
        return true
    }

    private fun importReach(entity: LivingEntity, tag: Tag): Boolean {
        val enabled = tag.asByte().orElse(null)?.toInt() ?: return false
        if (enabled == 0) return true
        if (enabled != 1) return false
        val reach = BodilyEnhancement.REACH
        val attack = BodilyEnhancement.ATTACK_REACH
        val blocks = entity.getAttribute(reach.attribute) ?: return false
        val entities = entity.getAttribute(attack.attribute) ?: return false
        if (blocks.getModifier(reach.id) == null && entities.getModifier(attack.id) == null) {
            reach.apply(blocks, 3.0)
            attack.apply(entities, 1.0)
        }
        return true
    }

    private fun importEnchantments(entity: LivingEntity, tag: Tag): Boolean {
        val levels = tag.asIntArray().orElse(null) ?: return false
        if (levels.size > originalEnchantments.size ||
            levels.indices.any { levels[it] !in 0..originalEnchantments[it].max }) return false
        if (!GreatBodyEnchantments.hasStoredLevels(entity)) {
            for ((index, level) in levels.withIndex()) {
                if (level > 0) GreatBodyEnchantments.set(entity, originalEnchantments[index], level)
            }
        }
        return true
    }
}

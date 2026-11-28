package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.casting.mishaps.MishapUnenlightened
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.TreeList
import com.mojang.serialization.Codec
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import java.util.function.Supplier

internal enum class GreatBodyEnchant(val id: String, val max: Int, val amel: Int, val crystals: Int) {
    FIERY_FISTS("fireyfists", 1, 48, 10),
    LIGHTNING("lightningbending", 3, 64, 20),
    FALL("falldmgres", 3, 20, 5),
    LONG_BREATH("longbreath", 2, 10, 1),
    FIRE_RESISTANCE("fireresist", 1, 48, 10);

    val label: Component get() = Component.translatable("lapisenchantments.lapisworks.$id")
}

internal object GreatBodyEnchantments {
    private val types = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Lapisworks.MOD_ID)
    private val levels = types.register("bodily_enchantments", Supplier {
        AttachmentType.builder(Supplier { emptyMap<String, Int>() })
            .serialize(Codec.unboundedMap(Codec.STRING, Codec.intRange(1, 3)).fieldOf("levels")).build()
    })
    private val oxygen = Lapisworks.id("long_breath")

    fun register(bus: IEventBus) {
        types.register(bus)
        NeoForge.EVENT_BUS.addListener(::onMeleeHit)
        NeoForge.EVENT_BUS.addListener { event: LivingDeathEvent ->
            if (event.entity.hasData(levels.get())) event.entity.removeData(levels)
        }
    }

    @JvmStatic
    fun level(entity: LivingEntity, enchant: GreatBodyEnchant): Int =
        entity.getExistingData(levels).orElse(emptyMap())[enchant.id]?.coerceIn(0, enchant.max) ?: 0

    fun hasStoredLevels(entity: LivingEntity): Boolean = entity.hasData(levels.get())

    fun set(entity: LivingEntity, enchant: GreatBodyEnchant, level: Int) {
        val values = entity.getExistingData(levels).orElse(emptyMap()).toMutableMap()
        if (level == 0) values.remove(enchant.id) else values[enchant.id] = level
        if (values.isEmpty()) entity.removeData(levels) else entity.setData(levels, values)
        if (enchant == GreatBodyEnchant.LONG_BREATH) {
            entity.getAttribute(Attributes.OXYGEN_BONUS)?.let { breath ->
                if (level == 0) breath.removeModifier(oxygen)
                else breath.addOrReplacePermanentModifier(AttributeModifier(oxygen, 2.0 * level, AttributeModifier.Operation.ADD_VALUE))
            }
        }
    }

    private fun onMeleeHit(event: LivingDamageEvent.Post) {
        if (event.healthDamage <= 0) return
        val source = event.source
        val attacker = source.entity as? LivingEntity ?: return
        if (source.directEntity !== attacker ||
            !(source.`is`(DamageTypes.PLAYER_ATTACK) || source.`is`(DamageTypes.MOB_ATTACK) || source.`is`(DamageTypes.MOB_ATTACK_NO_AGGRO))) return
        val target = event.entity
        val world = target.level() as? ServerLevel ?: return
        if (level(attacker, GreatBodyEnchant.FIERY_FISTS) > 0) target.igniteForSeconds(3f)
        val thunder = when (level(attacker, GreatBodyEnchant.LIGHTNING)) {
            1 -> world.isThundering
            2 -> world.isRaining
            3 -> true
            else -> false
        }
        if (thunder) {
            val bolt = EntityTypes.LIGHTNING_BOLT.create(world, EntitySpawnReason.TRIGGERED) ?: return
            bolt.setPos(target.position())
            world.addFreshEntity(bolt)
        }
    }
}

internal class GreatBodyEnchantment(private val enchant: GreatBodyEnchant) : SpellAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        if (!env.isEnlightened) throw MishapUnenlightened()
        val target = bodilyTarget(args, env, argumentCount = argc)
        val current = GreatBodyEnchantments.level(target, enchant)
        if (current >= enchant.max) throw BodilyEnchantmentLimit(target, enchant)
        val vault = prepareBodilyAmel(env, enchant.amel)
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (!target.isAlive || target.level() !== env.world || GreatBodyEnchantments.level(target, enchant) != current) return
                if (vault.drain(enchant.amel, false, false) { it.`is`(Lapisworks.amelTag) } == enchant.amel) {
                    GreatBodyEnchantments.set(target, enchant, current + 1)
                }
            }
        }, enchant.crystals * MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(target.position(), 3.0, 25)))
    }
}

internal object InspectGreatBodyEnchantment : ConstMediaAction {
    override val argc = 2
    override val mediaCost = MediaConstants.DUST_UNIT / 100

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val entity = bodilyTarget(args, env)
        val enchant = GreatBodyEnchant.entries[args.getIntBetween(1, 0, GreatBodyEnchant.entries.lastIndex, argc)]
        return listOf(DoubleIota(GreatBodyEnchantments.level(entity, enchant).toDouble()))
    }
}

internal object RemoveGreatBodyEnchantment : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val entity = bodilyTarget(args, env)
        if (entity is Player && entity !== env.castingEntity) throw MishapInvalidIota.ofType(args[0], 1, "lapisworks.self_or_mob")
        val enchant = GreatBodyEnchant.entries[args.getIntBetween(1, 0, GreatBodyEnchant.entries.lastIndex, argc)]
        val current = GreatBodyEnchantments.level(entity, enchant)
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (current > 0 && entity.isAlive && entity.level() === env.world && GreatBodyEnchantments.level(entity, enchant) == current) {
                    GreatBodyEnchantments.set(entity, enchant, current - 1)
                }
            }
        }, if (current > 0) MediaConstants.CRYSTAL_UNIT else 0, listOf(
            ParticleSpray.cloud(entity.position(), 2.0, 20),
            ParticleSpray.cloud(env.mishapSprayPos(), 2.0, 20),
        ))
    }
}

private class BodilyEnchantmentLimit(private val entity: LivingEntity, private val enchant: GreatBodyEnchant) : Mishap() {
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.PURPLE)
    override fun errorMessage(env: CastingEnvironment, errorCtx: Context) =
        Component.translatable("mishap.lapisworks.body_enchant_limit", entity.displayName, enchant.label, enchant.max)

    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack
}

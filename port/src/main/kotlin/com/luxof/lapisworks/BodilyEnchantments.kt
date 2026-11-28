package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getDouble
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import net.minecraft.core.Holder
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeInstance
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import kotlin.math.abs
import kotlin.math.ceil

private val isAmel: (ItemStack) -> Boolean = { it.`is`(Lapisworks.amelTag) }

internal enum class BodilyEnhancement(
    path: String,
    val attribute: Holder<Attribute>,
    val multiplier: Double,
    val limit: Double,
    val reagentPerUnit: Int,
) {
    HEART("heart_enhancement", Attributes.MAX_HEALTH, 1.0, 2.0, 2),
    ATTACK("attack_enhancement", Attributes.ATTACK_DAMAGE, 1.0, 4.0, 5),
    FEET("speed_enhancement", Attributes.MOVEMENT_SPEED, 10.0, 3.0, 5),
    REACH("reach_enhancement", Attributes.BLOCK_INTERACTION_RANGE, 1.0, 1.0, 0),
    ATTACK_REACH("attack_reach_enhancement", Attributes.ENTITY_INTERACTION_RANGE, 1.0, 1.0, 0);

    val id: Identifier = Lapisworks.id(path)

    fun amount(instance: AttributeInstance?) = instance?.getModifier(id)?.amount() ?: 0.0

    fun apply(instance: AttributeInstance, value: Double) {
        if (value == 0.0) instance.removeModifier(id)
        else instance.addOrReplacePermanentModifier(AttributeModifier(id, value, AttributeModifier.Operation.ADD_VALUE))
    }
}

internal class EnchantBody(private val enhancement: BodilyEnhancement) : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val entity = bodilyTarget(args, env)
        val attr = entity.getAttribute(enhancement.attribute)
            ?: throw MishapInvalidIota.ofType(args[0], 1, "living")
        val requested = args.getDouble(1, argc)
        if (!requested.isFinite() || requested < 0.0) throw MishapInvalidIota.ofType(args[1], 0, "positive_double")
        val old = enhancement.amount(attr)
        val added = minOf(requested / enhancement.multiplier, attr.baseValue * (enhancement.limit - 1.0))
        val count = abs(ceil((added - old) * enhancement.reagentPerUnit)).toInt()
        val vault = prepareBodilyAmel(env, count)
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (!entity.isAlive || entity.level() !== env.world || enhancement.amount(attr) != old) return
                if (vault.drain(count, false, false, isAmel) != count) return
                enhancement.apply(attr, added)
                if (enhancement == BodilyEnhancement.HEART && entity.health > entity.maxHealth) entity.health = entity.maxHealth
            }
        }, count * MediaConstants.SHARD_UNIT, listOf(bodySpray(env)))
    }
}

internal object EnchantArms : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val owner = bodilyTarget(args, env, playersOnly = true)
        val enabled = (args[1] as? BooleanIota)?.bool ?: throw MishapInvalidIota.ofType(args[1], 0, "boolean")
        val block = owner.getAttribute(Attributes.BLOCK_INTERACTION_RANGE)
            ?: throw MishapInvalidIota.ofType(args[0], 1, "player")
        val attack = owner.getAttribute(Attributes.ENTITY_INTERACTION_RANGE)
            ?: throw MishapInvalidIota.ofType(args[0], 1, "player")
        val blockReach = BodilyEnhancement.REACH
        val attackReach = BodilyEnhancement.ATTACK_REACH
        val oldBlock = blockReach.amount(block)
        val oldAttack = attackReach.amount(attack)
        val desiredBlock = if (enabled) 3.0 else 0.0
        val desiredAttack = if (enabled) 1.0 else 0.0
        val changes = oldBlock != desiredBlock || oldAttack != desiredAttack
        val amount = if (changes && enabled) 16 else 0
        val vault = prepareBodilyAmel(env, amount)
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (!changes || !owner.isAlive || owner.level() !== env.world) return
                if (blockReach.amount(block) != oldBlock || attackReach.amount(attack) != oldAttack) return
                if (vault.drain(amount, false, false, isAmel) != amount) return
                blockReach.apply(block, desiredBlock)
                attackReach.apply(attack, desiredAttack)
            }
        }, if (changes) 4 * MediaConstants.SHARD_UNIT else 0, listOf(bodySpray(env)))
    }
}

internal object ReadBodilyEnhancement : ConstMediaAction {
    override val argc = 2
    override val mediaCost = MediaConstants.DUST_UNIT / 100

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val selector = args.getIntBetween(1, 0, 4, argc)
        val enhancement = BodilyEnhancement.entries[selector]
        val entity = bodilyTarget(args, env, playersOnly = selector == 2 || selector == 4)
        return listOf(DoubleIota(enhancement.amount(entity.getAttribute(enhancement.attribute)) * enhancement.multiplier))
    }
}

internal fun bodilyTarget(
    args: List<Iota>, env: CastingEnvironment, playersOnly: Boolean = false, argumentCount: Int = 2,
): LivingEntity {
    val entity = args.getEntity(env.world, 0, argumentCount)
    if (entity !is LivingEntity || entity is ArmorStand || playersOnly && entity !is Player) {
        throw MishapInvalidIota.ofType(args[0], argumentCount - 1, if (playersOnly) "player" else "living")
    }
    env.assertEntityInRange(entity)
    return entity
}

internal fun prepareBodilyAmel(env: CastingEnvironment, count: Int): Vault {
    val vault = Vault(env)
    if (vault.drain(count, true, false, isAmel) != count) {
        throw MishapBadOffhandItem.of(ItemStack.EMPTY, "lapisworks.amel")
    }
    return vault
}

private fun bodySpray(env: CastingEnvironment) = ParticleSpray.burst(env.mishapSprayPos(), 2.0, 25)

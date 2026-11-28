package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.env.PackagedItemCastEnv
import at.petrak.hexcasting.api.casting.eval.env.PlayerBasedCastEnv
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getDoubleBetween
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.api.utils.scanPlayerForMediaStuff
import com.luxof.lapisworks.blocks.CondenserCharge
import com.luxof.lapisworks.blocks.MediaCondenserEntity
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.DyeColor
import net.minecraft.world.phys.Vec3

internal class CondenserTransfer(private val deposit: Boolean) : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val amount = (args.getDoubleBetween(1, 0.0, MAX_TRANSFER / UNIT, argc) * UNIT).toLong().coerceAtMost(MAX_TRANSFER)
        MediaEndpoint.target(args[0], env, true)?.let { return transferDirect(env, it, amount) }
        val pos = args.getBlockPos(0, argc)
        val start = env.condenser(pos, edit = true)
        val receiver = if (deposit) null else MediaEndpoint.receiver(env)
        val limit = receiver?.insert?.invoke(amount, true) ?: amount
        val plan = transferPlan(env, start, limit)
        val available = plan.sumOf(Transfer::amount)
        val fee = available / 10
        val cost = if (deposit) available + fee else fee
        if (deposit && !env.canFundDeposit(cost)) throw DepositNeedsMedia()

        val spell = object : RenderedSpell {
            override fun cast(current: CastingEnvironment) {
                if (plan.any { !it.canApply(current) }) return
                var remaining = if (receiver == null) available else {
                    if (!receiver.isCurrent(current)) return
                    receiver.insert(available, false).coerceIn(0, available)
                }
                if (remaining == 0L) return
                for ((block, _, planned) in plan) {
                    val transfer = minOf(planned, remaining)
                    val charge = block.charge
                    val balance = if (deposit) charge.media + transfer else charge.media - transfer
                    block.store(charge.copy(media = balance))
                    remaining -= transfer
                    if (remaining == 0L) break
                }
            }
        }
        return SpellAction.Result(spell, cost, listOf(ParticleSpray.burst(Vec3.atCenterOf(pos), 1.0)))
    }

    private fun transferDirect(env: CastingEnvironment, source: MediaEndpoint, amount: Long): SpellAction.Result {
        val receiver = if (deposit) null else MediaEndpoint.receiver(env)
        val expected = if (deposit) source.insert(amount, true)
            else if (source.identity === receiver!!.identity) 0L
            else minOf(source.withdraw(amount, true), receiver.insert(amount, true))
        val fee = expected / 10
        val cost = if (deposit) expected + fee else fee
        if (deposit && !env.canFundDeposit(cost)) throw DepositNeedsMedia()
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (expected == 0L || !source.isCurrent(env)) return
                if (receiver != null) {
                    if (!receiver.isCurrent(env) || source.withdraw(expected, true) != expected) return
                    val placed = receiver.insert(expected, false).coerceIn(0, expected)
                    if (placed > 0L) source.withdraw(placed, false)
                } else {
                    source.insert(expected, false)
                }
            }
        }
        return SpellAction.Result(effect, cost, listOf(ParticleSpray.burst(source.position, 1.0)))
    }

    private fun transferPlan(env: CastingEnvironment, start: MediaCondenserEntity, limit: Long): List<Transfer> {
        val seen = hashSetOf(start.blockPos)
        val pending = ArrayDeque<MediaCondenserEntity>()
        pending.add(start)
        val plan = mutableListOf<Transfer>()
        var remaining = limit
        while (pending.isNotEmpty() && remaining > 0) {
            val block = pending.removeFirst()
            val charge = block.charge
            val available = if (deposit) charge.capacity - charge.media else charge.media
            val amount = minOf(remaining, available)
            if (amount > 0) {
                plan.add(Transfer(block, charge, amount))
                remaining -= amount
            }
            if (remaining == 0L) break
            for (pos in block.linkPositions()) {
                if (!seen.add(pos) || !env.hasEditPermissionsAt(pos)) continue
                val next = MediaCondenserEntity.loaded(env.world, pos) ?: continue
                if (block.isLinkedTo(next)) pending.add(next)
            }
        }
        return plan
    }

    private data class Transfer(val block: MediaCondenserEntity, val expectedCharge: CondenserCharge, val amount: Long) {
        fun canApply(env: CastingEnvironment): Boolean =
            MediaCondenserEntity.loaded(env.world, block.blockPos) === block &&
                env.hasEditPermissionsAt(block.blockPos) && block.charge == expectedCharge
    }

    companion object {
        private val UNIT = MediaConstants.DUST_UNIT.toDouble()
        private val bottomlessTrinket = Identifier.parse("oneironaut:bottomless_trinket")
        private const val MAX_TRANSFER = (Long.MAX_VALUE / 11) * 10

        // Depositing persistent media requires a real source, including for an enlightened player.
        private fun CastingEnvironment.canFundDeposit(cost: Long): Boolean {
            if (cost == 0L || this !is PlayerBasedCastEnv) return true
            val caster = castingEntity as? ServerPlayer ?: return false
            if (caster.isCreative) return true
            if (this is PackagedItemCastEnv) {
                val stack = caster.getItemInHand(castingHand)
                if (BuiltInRegistries.ITEM.getKey(stack.item) == bottomlessTrinket) return false
                if ((HexAPI.instance().findMediaHolder(stack)?.withdrawMedia(cost, true) ?: 0) >= cost) return true
                if (HexAPI.instance().findHexHolder(stack)?.canDrawMediaFromInventory() != true) return false
            }
            var remaining = cost
            for (source in scanPlayerForMediaStuff(caster)) {
                remaining -= source.withdrawMedia(remaining, true)
                if (remaining <= 0) return true
            }
            return false
        }
    }
}


internal object ReadCondenserMedia : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        MediaEndpoint.target(args[0], env, false)?.let {
            return listOf(DoubleIota(it.media().toDouble() / MediaConstants.DUST_UNIT))
        }
        val condenser = env.condenser(args.getBlockPos(0, argc), edit = false)
        return listOf(DoubleIota(condenser.charge.media.toDouble() / MediaConstants.DUST_UNIT))
    }
}


private class DepositNeedsMedia : Mishap() {
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.RED)

    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack

    override fun errorMessage(env: CastingEnvironment, errorCtx: Context): Component =
        Component.translatable("mishaps.lapisworks.descs.deposit_needs_media")
}

package com.luxof.lapisworks.interop.hexal

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import com.luxof.lapisworks.MediaEndpoint
import net.minecraft.world.entity.Entity
import ram.talia.hexal.api.casting.eval.env.WispCastEnv
import ram.talia.hexal.api.casting.mishaps.MishapOthersWisp
import ram.talia.hexal.common.entities.BaseCastingWisp

internal object LapisalMedia {
    private const val WISP_CAPACITY = 9_000_000_000L

    fun target(entity: Entity, env: CastingEnvironment): MediaEndpoint? {
        val wisp = entity as? BaseCastingWisp ?: return null
        if (wisp.caster == null || wisp.caster !== env.castingEntity) throw MishapOthersWisp(wisp.caster)
        return endpoint(wisp) { current -> wisp.isAlive && wisp.caster === current.castingEntity && current.isEntityInRange(wisp) }
    }

    fun receiver(env: CastingEnvironment): MediaEndpoint? {
        val wisp = (env as? WispCastEnv)?.wisp ?: return null
        return endpoint(wisp) { current -> wisp.isAlive && (current as? WispCastEnv)?.wisp === wisp }
    }

    private fun endpoint(wisp: BaseCastingWisp, current: (CastingEnvironment) -> Boolean) = MediaEndpoint(
        wisp, wisp.position(), { wisp.media },
        { amount, simulate ->
            val accepted = minOf(amount, (WISP_CAPACITY - wisp.media).coerceAtLeast(0))
            if (!simulate && accepted > 0) wisp.media += accepted
            accepted
        },
        { amount, simulate ->
            val removed = minOf(amount, wisp.media)
            if (!simulate && removed > 0) {
                wisp.media -= removed
                if (wisp.media == 0L) wisp.discard()
            }
            removed
        }, current,
    )
}

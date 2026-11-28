package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.ImageComponentType
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.common.casting.actions.spells.OpAddMotion
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.UUIDUtil
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.EntityTickEvent
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import java.util.UUID
import java.util.function.Supplier

internal object Pull : SpellAction {
    private val effects = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Lapisworks.MOD_ID)
    private val pending = effects.register("pull_effects", Supplier {
        AttachmentType.builder(Supplier { emptyList<Acceleration>() })
            .serialize(Acceleration.CODEC.listOf().fieldOf("accelerations")).build()
    })
    private val components = DeferredRegister.create(HexRegistries.IMAGE_COMPONENT, Lapisworks.MOD_ID)
    private val targets = components.register("pull_targets", Supplier {
        ImageComponentType(UUIDUtil.CODEC.listOf(), UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), false)
    })

    fun register(bus: IEventBus) {
        effects.register(bus)
        components.register(bus)
        NeoForge.EVENT_BUS.addListener(::afterTick)
    }

    override val argc = 3

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result =
        prepare(args, env, emptyList())

    override fun executeWithImage(args: List<Iota>, env: CastingEnvironment, image: CastingImage): SpellAction.Result =
        prepare(args, env, image.getComponent(targets.get()).orEmpty())

    private fun prepare(args: List<Iota>, env: CastingEnvironment, prior: List<UUID>): SpellAction.Result {
        val target = args.getEntity(env.world, 0, argc)
        env.assertEntityInRange(target)
        val vector = args.getVec3(1, argc)
        if (!vector.isFinite) throw MishapInvalidIota.ofType(args[1], 1, "vector")
        val duration = args.getIntBetween(2, 1, Int.MAX_VALUE, argc)
        val surcharge = if (target.uuid in prior) MediaConstants.DUST_UNIT else 0L
        val energy = (vector.lengthSqr() * duration * MediaConstants.DUST_UNIT).toLong()
        val amount = energy.coerceAtMost(Long.MAX_VALUE - surcharge) + surcharge
        val maxMotion = OpAddMotion.MAX_MOTION
        val move = if (vector.lengthSqr() > maxMotion * maxMotion) vector.normalize().scale(maxMotion) else vector
        return SpellAction.Result(PullSpell(target, move, duration), amount, listOf(
            ParticleSpray.cloud(env.mishapSprayPos(), 10.0, 10),
            ParticleSpray.burst(target.position(), 3.0, 50)
        ))
    }

    private class PullSpell(val target: Entity, val motion: Vec3, val duration: Int) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            if (target is Player) {
                queue(target, motion, duration)
                return
            }
            apply(target, motion)
            if (duration > 1) queue(target, motion, duration - 1)
        }

        override fun cast(env: CastingEnvironment, image: CastingImage): CastingImage {
            cast(env)
            val already = image.getComponent(targets.get()).orEmpty()
            return if (target.uuid in already) image else image.withComponent(targets.get(), already + target.uuid)
        }
    }

    private fun queue(target: Entity, motion: Vec3, ticks: Int) {
        if (motion != Vec3.ZERO) target.setData(pending.get(), target.getData(pending.get()) + Acceleration(motion, ticks))
    }

    private fun afterTick(event: EntityTickEvent.Post) {
        val entity = event.entity
        if (entity.level().isClientSide || !entity.hasData(pending.get())) return
        if (entity is Player && (entity.isSpectator || (entity.isCreative && entity.abilities.flying))) return
        val remaining = entity.getData(pending.get())
        var motion = Vec3.ZERO
        for (effect in remaining.asReversed()) motion = motion.add(effect.motion)
        apply(entity, motion)
        val next = remaining.filter { it.ticks > 1 }.map { it.copy(ticks = it.ticks - 1) }
        if (next.isEmpty()) entity.removeData(pending.get()) else entity.setData(pending.get(), next)
    }

    private fun apply(entity: Entity, motion: Vec3) {
        entity.push(motion)
        entity.syncVelocity = true
    }

    private data class Acceleration(val motion: Vec3, val ticks: Int) {
        companion object {
            val CODEC: Codec<Acceleration> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Vec3.CODEC.fieldOf("motion").forGetter(Acceleration::motion),
                    Codec.intRange(1, Int.MAX_VALUE).fieldOf("ticks").forGetter(Acceleration::ticks)
                ).apply(instance, ::Acceleration)
            }
        }
    }
}

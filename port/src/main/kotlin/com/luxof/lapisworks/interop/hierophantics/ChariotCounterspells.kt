package com.luxof.lapisworks.interop.hierophantics

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.eval.CastResult
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.CastingEnvironmentComponent
import at.petrak.hexcasting.api.casting.eval.env.PlayerBasedCastEnv
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.PatternIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.api.pigment.FrozenPigment
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.common.lib.HexSounds
import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.interop.hierophantics.data.AmalgamationIota
import net.minecraft.core.Holder
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import java.util.UUID
import java.util.function.Supplier
import kotlin.math.cos
import kotlin.math.sin

internal object ChariotCounterspells {
    private val attachments = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Lapisworks.MOD_ID)
    private val lastAttempt = attachments.register("amalgamation_attempt_tick", Supplier {
        AttachmentType.builder(Supplier { -1 }).build()
    })

    fun register(bus: IEventBus) {
        attachments.register(bus)
        CastingEnvironment.addCreateEventListener { environment, image ->
            if (environment !is CounterspellEnv) environment.addExtension(ObserveStack(environment, image.stack))
        }
    }

    private object StackObserverKey : CastingEnvironmentComponent.Key<ObserveStack>

    private class ObserveStack(private val environment: CastingEnvironment, private var previous: TreeList<Iota>) :
        CastingEnvironmentComponent.PostExecution, CastingEnvironmentComponent.PostCast {
        override fun getKey() = StackObserverKey

        override fun onPostExecution(result: CastResult) {
            val stack = result.newData?.stack ?: return
            val old = previous
            previous = stack
            if (!result.resolutionType.success || result.cast !is PatternIota || stack === old) return
            val world = environment.world
            val origin = environment.mishapSprayPos()
            val candidates = linkedSetOf<UUID>()
            val known = old.toHashSet()
            for (value in stack) {
                if (value !in known) collectEntities(value, candidates)
            }
            for (id in candidates) {
                val player = world.getPlayerByUUID(id) as? ServerPlayer ?: continue
                if (player !== environment.castingEntity && player.isAlive) trigger(player, origin, world)
            }
        }

        override fun onPostCast(image: CastingImage) {
            previous = image.stack
        }
    }

    private fun collectEntities(value: Iota, ids: MutableSet<UUID>) {
        if (value is EntityIota) ids.add(value.entityId)
        else value.subIotas()?.forEach { collectEntities(it, ids) }
    }

    private fun trigger(player: ServerPlayer, origin: Vec3, world: ServerLevel) {
        val tick = world.server.tickCount
        if (player.getExistingData(lastAttempt).orElse(-1) == tick) return
        val distance = player.position().distanceTo(origin)
        val matching = Chariot.embedded(player).filter { it.program().isNotEmpty() && distance <= it.range() }
        if (matching.isEmpty()) return
        player.setData(lastAttempt, tick)
        val selected = matching.firstOrNull { !it.lesser() || 1.0 / it.error() < world.random.nextDouble() } ?: return
        cast(player, origin, selected)
    }

    private fun cast(player: ServerPlayer, origin: Vec3, data: AmalgamationIota.Data) {
        val loudness = data.loudness()
        if (loudness >= 1) player.sendSystemMessage(Component.translatable("notif.lapisworks.amalgamation.heyicasted"))
        if (loudness >= 2) {
            val seed = player.random.nextLong()
            for (sound in listOf(Holder.direct(SoundEvents.AMETHYST_BLOCK_CHIME), HexSounds.CAST_HERMES)) {
                player.connection.send(ClientboundSoundPacket(sound, SoundSource.PLAYERS, player.x, player.y, player.z, 5f, 2f, seed))
            }
        }
        if (loudness >= 3) player.connection.send(ClientboundSetTitleTextPacket(
            Component.translatable("notif.lapisworks.amalgamation.heyyyicasted")))
        val target = if (data.lesser()) origin else {
            val random = player.level().random
            val angle = random.nextDouble() * Math.PI * 2
            val error = random.nextDouble() * data.error()
            val z = random.nextDouble() * 2 - 1
            origin.add(cos(angle) * error, sin(angle) * error, z * error)
        }
        val image = CastingImage().copy(stack = TreeList.from(listOf(Vec3Iota(target))))
        CastingVM(image, CounterspellEnv(player, loudness == 0)).queueExecuteAndWrapIotas(data.program(), player.level())
    }

    private class CounterspellEnv(player: ServerPlayer, private val muted: Boolean) :
        PlayerBasedCastEnv(player, InteractionHand.MAIN_HAND) {
        override fun getCastingHand(): InteractionHand = castingHand
        override fun getPigment() = HexAPI.instance().getPigment(caster)
        override fun extractMediaEnvironment(cost: Long, simulate: Boolean): Long =
            if (caster.isCreative) 0 else extractMediaFromInventory(cost, canOvercast(), simulate)

        override fun produceParticles(particles: ParticleSpray, pigment: FrozenPigment) {
            if (!muted) super.produceParticles(particles, pigment)
        }
    }
}

package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.CastingEnvironmentComponent
import at.petrak.hexcasting.api.casting.eval.env.PlayerBasedCastEnv
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getDoubleBetween
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.api.casting.mishaps.MishapBadLocation
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.common.lib.HexAttributes
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.ai.attributes.AttributeInstance
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.level.Level
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.event.tick.PlayerTickEvent
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import java.util.Optional
import java.util.function.Supplier

internal object EnchantedSentinels {
    private val attributes = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Lapisworks.MOD_ID)
    private val modifier = Lapisworks.id("sentinel_ambit")
    private val sentinel = attributes.register("enchanted_sentinel", Supplier {
        AttachmentType.builder(Supplier { Optional.empty<Mark>() })
            .serialize(Mark.CODEC.optionalFieldOf("sentinel")) { it.isPresent }
            .sync({ holder, recipient -> holder === recipient && recipient.connection != null }, ByteBufCodecs.optional(Mark.STREAM))
            .build()
    })

    fun register(bus: IEventBus) {
        attributes.register(bus)
        NeoForge.EVENT_BUS.addListener { event: PlayerEvent.PlayerLoggedInEvent ->
            (event.entity as? ServerPlayer)?.let(::refresh)
        }
        NeoForge.EVENT_BUS.addListener { event: PlayerTickEvent.Post ->
            val player = event.entity as? ServerPlayer ?: return@addListener
            val mark = get(player) ?: return@addListener
            if (player.getAttribute(HexAttributes.AMBIT_RADIUS)?.hasModifier(modifier) == false) refresh(player)
            if (mark.dimension != player.level().dimension() ||
                player.position().distanceTo(mark.center) > player.getAttributeValue(HexAttributes.AMBIT_RADIUS)) {
                set(player, null)
            } else {
                ParticleSpray.burst(mark.center, 2.0, 1).sprayParticles(player.level(), HexAPI.instance().getPigment(player))
            }
        }
        CastingEnvironment.addCreateEventListener { env, _ ->
            if (env is PlayerBasedCastEnv) env.addExtension(SentinelAmbit(env))
        }
    }

    fun get(player: ServerPlayer): Mark? = player.getExistingData(sentinel).flatMap { it }.orElse(null)

    fun set(player: ServerPlayer, mark: Mark?) {
        if (mark == null) player.removeData(sentinel)
        else player.setData(sentinel, Optional.of(mark))
        refresh(player)
    }

    @JvmStatic
    fun importOriginal(player: ServerPlayer, input: ValueInput) {
        if (get(player) != null || !input.getBooleanOr("LAPISWORKS_EnchSent_exists", false)) return
        val center = Vec3(input.getDoubleOr("LAPISWORKS_EnchSent_posX", Double.NaN),
            input.getDoubleOr("LAPISWORKS_EnchSent_posY", Double.NaN),
            input.getDoubleOr("LAPISWORKS_EnchSent_posZ", Double.NaN))
        val radius = input.getDoubleOr("LAPISWORKS_EnchSent_Ambit", -1.0)
        if (center.isFinite && radius.isFinite() && radius in 0.0..2.0 * unmodifiedAmbit(player)) {
            set(player, Mark(player.level().dimension(), center, radius))
        }
    }

    fun unmodifiedAmbit(player: ServerPlayer): Double {
        val current = player.getAttribute(HexAttributes.AMBIT_RADIUS) ?: return 0.0
        if (!current.hasModifier(modifier)) return current.value
        val independent = AttributeInstance(current.attribute) {}
        independent.replaceFrom(current)
        independent.removeModifier(modifier)
        return independent.value
    }

    private fun refresh(player: ServerPlayer) {
        val attribute = player.getAttribute(HexAttributes.AMBIT_RADIUS) ?: return
        attribute.removeModifier(modifier)
        get(player)?.let {
            attribute.addTransientModifier(AttributeModifier(modifier, -it.radius / 2.0, AttributeModifier.Operation.ADD_VALUE))
        }
    }

    data class Mark(val dimension: ResourceKey<Level>, val center: Vec3, val radius: Double) {
        companion object {
            val CODEC: Codec<Mark> = RecordCodecBuilder.create { instance ->
                instance.group(Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Mark::dimension),
                    Vec3.CODEC.fieldOf("center").forGetter(Mark::center),
                    Codec.doubleRange(0.0, Double.MAX_VALUE).fieldOf("radius").forGetter(Mark::radius))
                    .apply(instance, ::Mark)
            }
            val STREAM: StreamCodec<RegistryFriendlyByteBuf, Mark> = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION), Mark::dimension, Vec3.STREAM_CODEC, Mark::center,
                ByteBufCodecs.DOUBLE, Mark::radius, ::Mark,
            )
        }
    }

    private class SentinelAmbit(private val env: CastingEnvironment) : CastingEnvironmentComponent.IsVecInRange {
        override fun getKey() = KEY

        override fun onIsVecInRange(vec: Vec3, current: Boolean): Boolean {
            if (current) return true
            val player = env.castingEntity as? ServerPlayer ?: return false
            val mark = get(player) ?: return false
            return env.world.dimension() == mark.dimension && vec.distanceToSqr(mark.center) <= mark.radius * mark.radius
        }

        companion object {
            val KEY = object : CastingEnvironmentComponent.Key<CastingEnvironmentComponent.IsVecInRange> {}
        }
    }
}

internal object CreateEnchantedSentinel : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val caster = env.sentinelCaster()
        val center = args.getVec3(0, argc)
        val ambit = EnchantedSentinels.unmodifiedAmbit(caster)
        val radius = args.getDoubleBetween(1, 0.0, 2.0 * ambit, argc)
        if (!center.isFinite || center.distanceTo(caster.position()) > ambit - radius / 2.0)
            throw MishapBadLocation(center, "too_far")
        val mark = EnchantedSentinels.Mark(env.world.dimension(), center, radius)
        return SpellAction.Result(sentinelEffect { EnchantedSentinels.set(caster, mark) }, 5 * MediaConstants.DUST_UNIT,
            listOf(ParticleSpray.burst(caster.position(), 2.0, 15)))
    }
}

internal object BanishMyEnchantedSentinel : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val caster = env.sentinelCaster()
        return SpellAction.Result(sentinelEffect { EnchantedSentinels.set(caster, null) }, MediaConstants.DUST_UNIT / 100,
            listOf(ParticleSpray.burst(env.mishapSprayPos(), 3.0, 20)))
    }
}

internal object BanishEnchantedSentinels : SpellAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        val center = Vec3.atCenterOf(pos)
        env.assertVecInRange(center)
        return SpellAction.Result(sentinelEffect { cast ->
            for (player in cast.world.players()) {
                val mark = EnchantedSentinels.get(player) ?: continue
                if (mark.dimension == cast.world.dimension() && BlockPos.containing(mark.center) == pos) {
                    EnchantedSentinels.set(player, null)
                }
            }
        }, 5 * MediaConstants.DUST_UNIT,
            listOf(ParticleSpray.burst(env.mishapSprayPos(), 3.0, 20), ParticleSpray.cloud(center, 3.0, 20)))
    }
}

internal object FindEnchantedSentinel : ConstMediaAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val mark = EnchantedSentinels.get(env.sentinelCaster())?.takeIf { it.dimension == env.world.dimension() }
        return listOf(mark?.center?.let(::Vec3Iota) ?: NullIota())
    }
}

private fun CastingEnvironment.sentinelCaster(): ServerPlayer = castingEntity as? ServerPlayer ?: throw MishapBadCaster()

private fun sentinelEffect(callback: (CastingEnvironment) -> Unit) = object : RenderedSpell {
    override fun cast(env: CastingEnvironment) = callback(env)
}

package com.luxof.lapisworks.interop.hexal

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.casting.mishaps.MishapUnenlightened
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.pigment.FrozenPigment
import at.petrak.hexcasting.common.lib.HexItems
import at.petrak.hexcasting.forge.casting.SpellPermissions
import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.MissingReagent
import com.luxof.lapisworks.Vault
import com.luxof.lapisworks.blocks.SimpleMindEntity
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.material.PushReaction
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.registries.DeferredRegister
import ram.talia.hexal.HexalNative
import ram.talia.hexal.common.entities.WanderingWisp
import java.util.UUID
import java.util.function.Supplier

internal object Lapisal {
    private const val AMEL_COST = 48
    private val blocks = DeferredRegister.createBlocks(Lapisworks.MOD_ID)
    private val entities = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Lapisworks.MOD_ID)
    val rift = blocks.registerBlock("amel_constructs/enchslipway", ::EnchantedSlipway, Supplier {
        BlockBehaviour.Properties.of().noCollision().noOcclusion().noLootTable().lightLevel { 15 }
            .strength(-1.0f, 3_600_000f).pushReaction(PushReaction.IMMOVEABLE)
    })
    val riftEntity = entities.register("ench_slipway_entity_type", Supplier {
        BlockEntityType(::EnchantedSlipwayEntity, rift.get())
    })

    fun register(bus: IEventBus) {
        blocks.register(bus)
        entities.register(bus)
        LapisalWispItems.register(bus)
    }

    fun isSlipway(state: BlockState): Boolean = state.`is`(HexalNative.SLIPWAY.get())

    fun makeWisp(target: BlockPos, mind: SimpleMindEntity): SpellAction.Result {
        val center = Vec3.atCenterOf(target)
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                val world = env.world
                val source = mind.blockPos
                if (world.getBlockEntity(source) !== mind || mind.completion < 100.0 ||
                    !world.getBlockState(target).`is`(Blocks.AIR) ||
                    !env.canEditBlockAt(source) || !env.canEditBlockAt(target)) return
                if (world.addFreshEntity(WanderingWisp(world, center))) mind.setCompletion(world, 0.0)
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(center, 2.0, 15)))
    }

    fun openSlipway(env: CastingEnvironment, target: BlockPos, mind: SimpleMindEntity): SpellAction.Result {
        if (!env.isEnlightened) throw MishapUnenlightened()
        val world = env.world
        val slipway = world.getBlockEntity(target) ?: throw MishapBadBlock.of(target, "lapisworks.slipway")
        val center = Vec3.atCenterOf(target)
        val caster = env.castingEntity as? ServerPlayer
        val vault = Vault(env)
        if (!drainAmel(vault, true)) throw MissingReagent(Component.literal(Lapisworks.amelTag.location().toString()), AMEL_COST)
        if (!SpellPermissions.isPlacingAllowed(world, target, ItemStack.EMPTY, caster)) {
            throw MishapBadBlock.of(target, "lapisworks.slipway")
        }
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (world.getBlockEntity(target) !== slipway || world.getBlockEntity(mind.blockPos) !== mind ||
                    mind.completion < 100.0 || !env.canEditBlockAt(target) || !env.canEditBlockAt(mind.blockPos) ||
                    !SpellPermissions.isPlacingAllowed(world, target, ItemStack.EMPTY, caster) ||
                    !drainAmel(vault, true)) return
                if (!world.setBlock(target, rift.get().defaultBlockState(), Block.UPDATE_ALL)) return
                drainAmel(vault, false)
                mind.setCompletion(world, 0.0)
                val opened = world.getBlockEntity(target) as EnchantedSlipwayEntity
                opened.open(world)
                val advancement = world.server.advancements.get(Lapisworks.id("cluedin"))
                if (caster != null && advancement != null) caster.advancements.award(advancement, "grant")
                ParticleSpray.burst(center, 5.0, 50).sprayParticles(world, pigment(DyeColor.PURPLE))
                world.explode(null, center.x, center.y, center.z, 0.25f, Level.ExplosionInteraction.NONE)
                world.playSound(null, target, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 2.0f, 0.85f)
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(center, 2.0, 15)))
    }

    private fun drainAmel(vault: Vault, simulate: Boolean): Boolean =
        vault.drain(AMEL_COST, simulate, true) { it.`is`(Lapisworks.amelTag) } == AMEL_COST

    fun spawn(world: ServerLevel, center: Vec3, velocity: Vec3): Boolean {
        val wisp = WanderingWisp(world, center)
        wisp.deltaMovement = velocity
        wisp.setPigment(pigment(DyeColor.entries[world.random.nextInt(DyeColor.entries.size)]))
        return world.addFreshEntity(wisp)
    }

    private fun pigment(color: DyeColor) =
        FrozenPigment(ItemStack(HexItems.DYE_PIGMENTS.getValue(color).get()), UUID(0, 0))
}

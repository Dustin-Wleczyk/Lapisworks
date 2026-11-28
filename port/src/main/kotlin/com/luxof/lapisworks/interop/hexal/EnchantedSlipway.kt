package com.luxof.lapisworks.interop.hexal

import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.animal.allay.Allay
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import ram.talia.hexal.common.entities.WanderingWisp
import kotlin.math.roundToLong

internal class EnchantedSlipway(properties: Properties) : Block(properties), EntityBlock {
    override fun getShape(state: BlockState, world: BlockGetter, pos: BlockPos, context: CollisionContext) = Shapes.empty()
    override fun getRenderShape(state: BlockState) = RenderShape.INVISIBLE
    override fun newBlockEntity(pos: BlockPos, state: BlockState) = EnchantedSlipwayEntity(pos, state)

    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? {
        if (level !is ServerLevel || type != Lapisal.riftEntity.get()) return null
        return BlockEntityTicker { _, _, _, entity -> (entity as EnchantedSlipwayEntity).serverTick(level) }
    }
}

internal class EnchantedSlipwayEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapisal.riftEntity.get(), pos, state) {
    private val center = Vec3.atCenterOf(pos)
    private val pushRange = AABB.ofSize(center, 20.0, 20.0, 20.0)
    private val populationRange = AABB.ofSize(center, 64.0, 64.0, 64.0)
    private var nextSpawnTick = 0L
    var degrees = Math.floorMod(pos.hashCode(), 360)
        private set

    fun open(world: ServerLevel) {
        degrees = world.random.nextInt(360)
        setChanged()
        world.sendBlockUpdated(blockPos, blockState, blockState, Block.UPDATE_CLIENTS)
        push(world, AABB.ofSize(center, 32.0, 32.0, 32.0), 2.5, 0.2, true)
        repeat(world.random.nextIntBetweenInclusive(2, 10)) {
            Lapisal.spawn(world, center, Vec3.ZERO)
        }
    }

    fun serverTick(world: ServerLevel) {
        val random = world.random
        if (world.gameTime >= nextSpawnTick &&
            world.getEntitiesOfClass(WanderingWisp::class.java, populationRange).size < 40) {
            val direction = Vec3(0.5 - random.nextDouble(), 0.5 - random.nextDouble(), 0.5 - random.nextDouble()).normalize()
            if (Lapisal.spawn(world, center, direction)) {
                nextSpawnTick = world.gameTime + (40.0 * (1.0 + random.nextGaussian())).roundToLong()
                setChanged()
            }
        }
        push(world, pushRange, 0.05, 1.0, false)
    }

    private fun push(world: ServerLevel, range: AABB, strength: Double, near: Double, opening: Boolean) {
        for (entity in world.getEntitiesOfClass(LivingEntity::class.java, range) { it.isAlive && it !is Allay }) {
            if (!opening && entity is Player && (entity.isCreative || entity.isSpectator)) continue
            val offset = entity.position().subtract(center)
            val distance = offset.length()
            if (distance < 1e-6) continue
            entity.push(offset.scale(strength * maxOf(1.0, near / distance) / distance))
            entity.syncVelocity = true
        }
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.putLong("nextSpawnTick", nextSpawnTick)
        output.putInt("degrees", degrees)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        nextSpawnTick = input.getLongOr("nextSpawnTick", 0L)
        degrees = input.getIntOr("degrees", degrees)
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)
}

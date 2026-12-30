package com.luxof.lapisworks.interop.hexical

import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.core.UUIDUtil
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import java.util.UUID

internal class ItemCradle(properties: Properties) : Block(properties), EntityBlock {
    override fun getShape(state: BlockState, world: BlockGetter, pos: BlockPos, context: CollisionContext) = SHAPE
    override fun newBlockEntity(pos: BlockPos, state: BlockState) = ItemCradleEntity(pos, state)

    override fun useItemOn(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player,
                           hand: InteractionHand, hit: BlockHitResult): InteractionResult =
        exchange(level, pos, player, hand)

    override fun useWithoutItem(state: BlockState, level: Level, pos: BlockPos, player: Player,
                                hit: BlockHitResult): InteractionResult =
        exchange(level, pos, player, InteractionHand.MAIN_HAND)

    private fun exchange(level: Level, pos: BlockPos, player: Player, hand: InteractionHand): InteractionResult {
        if (level !is ServerLevel) return InteractionResult.SUCCESS
        val cradle = level.getBlockEntity(pos) as? ItemCradleEntity ?: return InteractionResult.PASS
        val incoming = player.getItemInHand(hand)
        val previous = cradle.exchange(level, incoming)
        player.setItemInHand(hand, previous)
        return InteractionResult.SUCCESS
    }

    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? {
        if (level !is ServerLevel || type != Lapixical.cradleEntity.get()) return null
        return BlockEntityTicker { _, _, _, entity -> (entity as ItemCradleEntity).serverTick(level) }
    }

    companion object {
        private val SHAPE = Shapes.or(box(0.0, 0.0, 6.0, 16.0, 16.0, 10.0), box(6.0, 0.0, 0.0, 10.0, 16.0, 16.0))
    }
}

internal class ItemCradleEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapixical.cradleEntity.get(), pos, state) {
    private var stack = ItemStack.EMPTY
    private var lastSent = ItemStack.EMPTY
    private var displayed: CradledItem? = null
    private var carrierId = UUID.randomUUID()

    fun held(): ItemStack {
        val proxy = displayed ?: return stack
        if (!proxy.isRemoved) return proxy.item
        return if (proxy.removalReason?.shouldDestroy() == true) ItemStack.EMPTY else stack
    }

    fun exchange(level: ServerLevel, incoming: ItemStack): ItemStack {
        val previous = held()
        stack = incoming
        val proxy = displayed
        if (incoming.isEmpty || proxy?.isRemoved == true) clearDisplayed()
        else if (proxy != null) proxy.item = incoming
        serverTick(level)
        return previous
    }

    fun serverTick(level: ServerLevel) {
        stack = held()
        if (stack.isEmpty) {
            clearDisplayed()
        } else if (displayed?.isRemoved != false) {
            val center = Vec3.atCenterOf(blockPos)
            val entity = CradledItem(level, center, stack)
            if (level.getEntity(carrierId) != null) carrierId = UUID.randomUUID()
            entity.uuid = carrierId
            if (level.addFreshEntity(entity)) displayed = entity
        }
        if (!ItemStack.matches(lastSent, stack)) {
            lastSent = stack.copy()
            setChanged()
            level.sendBlockUpdated(blockPos, blockState, blockState, Block.UPDATE_CLIENTS)
        }
    }

    private fun clearDisplayed() {
        displayed?.takeUnless { it.isRemoved }?.discard()
        displayed = null
    }

    override fun preRemoveSideEffects(pos: BlockPos, state: BlockState) {
        val saved = held()
        clearDisplayed()
        stack = ItemStack.EMPTY
        (level as? ServerLevel)?.let { if (!saved.isEmpty) Block.popResource(it, pos, saved) }
        super.preRemoveSideEffects(pos, state)
    }

    override fun setRemoved() {
        stack = held()
        clearDisplayed()
        super.setRemoved()
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.store("item", ItemStack.OPTIONAL_CODEC, held())
        output.store("carrier_uuid", UUIDUtil.CODEC, carrierId)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        stack = input.read("item", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY)
        carrierId = input.read("carrier_uuid", UUIDUtil.CODEC).orElse(carrierId)
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)

    private class CradledItem(level: ServerLevel, private val center: Vec3, stack: ItemStack) :
        ItemEntity(level, center.x, center.y, center.z, stack, 0.0, 0.0, 0.0) {
        init {
            setNeverPickUp()
            setUnlimitedLifetime()
            setNoGravity(true)
            setPermanentlyInvulnerable(true)
            setPos(center)
        }

        override fun shouldBeSaved() = false
        override fun makeBoundingBox(pos: Vec3): AABB = AABB.ofSize(pos, 1.0, 1.0, 1.0)

        override fun tick() {
            if (item.isEmpty) {
                discard()
                return
            }
            deltaMovement = Vec3.ZERO
            setPos(center)
        }
    }
}

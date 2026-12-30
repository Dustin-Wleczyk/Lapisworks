package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import com.luxof.lapisworks.AmelJar
import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.ritual.ChalkRituals
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.BlockHitResult

class Ritus(properties: Properties) : Block(properties), EntityBlock {
    init {
        registerDefaultState(stateDefinition.any().setValue(ChalkBlock.ATTACHED, Direction.DOWN).setValue(ChalkBlock.POWERED, false))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(ChalkBlock.ATTACHED, ChalkBlock.POWERED)
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState =
        defaultBlockState().setValue(ChalkBlock.ATTACHED, context.clickedFace.opposite)

    override fun newBlockEntity(pos: BlockPos, state: BlockState) = RitusEntity(pos, state)

    override fun useItemOn(
        stack: ItemStack, state: BlockState, world: Level, pos: BlockPos, player: Player,
        hand: InteractionHand, hit: BlockHitResult,
    ): InteractionResult {
        val holder = HexAPI.instance().findIotaHolder(stack)
        val other = player.getItemInHand(if (hand == InteractionHand.MAIN_HAND) InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND)
        val fuel = sequenceOf(stack, other).firstOrNull(::hasAmel)
        if (holder == null && fuel == null && !player.hasInfiniteMaterials()) return InteractionResult.TRY_WITH_EMPTY_HAND
        if (!player.mayBuild() || !world.mayInteract(player, pos)) return InteractionResult.FAIL
        if (world !is ServerLevel || player !is ServerPlayer) return InteractionResult.SUCCESS
        val entity = world.getBlockEntity(pos) as? RitusEntity ?: return InteractionResult.FAIL
        if (holder != null) {
            val frequency = holder.readIota()
            if (frequency != null && (IotaType.isTooLargeToSerialize(listOf(frequency)) ||
                    MishapOthersName.getTrueNameMishapFromDatum(world, frequency, player) != null)) return InteractionResult.FAIL
            entity.tune(frequency)
            entity.clearDisplay()
            return InteractionResult.SUCCESS
        }
        if (!ChalkRituals.startReusable(world, entity, player)) return InteractionResult.FAIL
        if (!player.hasInfiniteMaterials() && fuel != null) {
            if (fuel.item is AmelJar) AmelJar.setAmount(fuel, AmelJar.amount(fuel) - 1) else fuel.shrink(1)
        }
        entity.clearDisplay()
        return InteractionResult.SUCCESS
    }

    private fun hasAmel(stack: ItemStack): Boolean =
        stack.`is`(Lapisworks.amelTag) || stack.item is AmelJar && AmelJar.amount(stack) > 0
}

class RitusEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapisworks.RITUS_ENTITY.get(), pos, state) {
    var media: Long = 0
        private set
    var tuning: Iota? = null
        private set
    var display: Component? = null
        private set
    var displayItem: ItemStack = ItemStack.EMPTY
        private set

    fun tune(frequency: Iota?) {
        tuning = frequency?.takeUnless { it is NullIota }
        publish()
    }

    fun postMessage(message: Component, mishap: Boolean) {
        display = message
        displayItem = ItemStack(if (mishap) Items.MUSIC_DISC_11 else Items.BOOK)
        publish()
    }

    fun clearDisplay() {
        if (display != null) {
            display = null
            displayItem = ItemStack.EMPTY
            publish()
        }
    }

    fun insert(amount: Long, simulate: Boolean): Long {
        val accepted = amount.coerceIn(0, CAPACITY - media)
        if (!simulate && accepted > 0) {
            media += accepted
            publish()
        }
        return accepted
    }

    fun withdraw(amount: Long, simulate: Boolean): Long {
        val accepted = amount.coerceIn(0, media)
        if (!simulate && accepted > 0) {
            media -= accepted
            publish()
        }
        return accepted
    }

    private fun publish() {
        setChanged()
        level?.sendBlockUpdated(blockPos, blockState, blockState, Block.UPDATE_CLIENTS)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.putLong("media", media)
        tuning?.let { output.store("frequency", IotaType.TYPED_CODEC, it) }
        display?.let { output.store("display", ComponentSerialization.CODEC, it) }
        if (!displayItem.isEmpty) output.store("display_item", ItemStack.CODEC, displayItem)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        media = input.getLongOr("media", 0).coerceIn(0, CAPACITY)
        tuning = input.read("frequency", IotaType.TYPED_CODEC).orElse(null)
        display = input.read("display", ComponentSerialization.CODEC).orElse(null)
        displayItem = input.read("display_item", ItemStack.CODEC).orElse(ItemStack.EMPTY)
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)

    companion object {
        const val CAPACITY = 9_000_000_000L
    }
}

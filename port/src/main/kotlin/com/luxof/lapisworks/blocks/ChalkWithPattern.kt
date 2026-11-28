package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.casting.math.HexPattern
import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput

class ChalkWithPattern(properties: Properties) : ChalkBlock(properties), EntityBlock {
    override fun newBlockEntity(pos: BlockPos, state: BlockState) = ChalkWithPatternEntity(pos, state)

    override fun useItemOn(
        stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player,
        hand: InteractionHand, hit: BlockHitResult,
    ): InteractionResult {
        if (!stack.`is`(Lapisworks.CHALK_ITEM.get())) return super.useItemOn(stack, state, level, pos, player, hand, hit)
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL
        if (GrandChalkPart.canForm(level, pos, state.getValue(ChalkBlock.ATTACHED))) {
            return InteractionResult.TRY_WITH_EMPTY_HAND
        }
        if (player is ServerPlayer) {
            val tile = level.getBlockEntity(pos) as? ChalkWithPatternEntity ?: return InteractionResult.FAIL
            player.openMenu(SimpleMenuProvider(
                { id, _, _ -> ChalkEditMenu(id, tile) },
                Component.translatable("gui.lapisworks.chalk_with_pattern.name"),
            )) { buffer ->
                buffer.writeBlockPos(pos)
                ChalkEditPayload.PATTERNS.encode(buffer, tile.patterns)
            }
        }
        return InteractionResult.SUCCESS
    }

}

class ChalkWithPatternEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapisworks.PATTERNED_CHALK_ENTITY.get(), pos, state) {
    var patterns: List<HexPattern> = emptyList()
        private set
    var facing: Direction = Direction.NORTH
        private set

    var revision: Int = 0
        private set

    fun stamp(pattern: HexPattern, direction: Direction) = replacePatterns(listOf(pattern), direction)

    fun replacePatterns(glyphs: List<HexPattern>, direction: Direction) {
        patterns = glyphs.toList()
        revision++
        facing = direction
        setChanged()
        level?.sendBlockUpdated(blockPos, blockState, blockState, Block.UPDATE_CLIENTS)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.store("patterns", HexPattern.CODEC.listOf(), patterns)
        output.store("facing", Direction.CODEC, facing)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        patterns = input.read("patterns", HexPattern.CODEC.listOf()).orElse(emptyList()).take(MAXIMUM_PATTERNS)
        facing = input.read("facing", Direction.CODEC).orElse(Direction.NORTH)
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)

    companion object {
        const val MAXIMUM_PATTERNS = 5
    }
}

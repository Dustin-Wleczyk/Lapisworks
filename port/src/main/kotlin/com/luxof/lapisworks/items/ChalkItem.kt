package com.luxof.lapisworks.items

import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.blocks.ChalkBlock
import com.luxof.lapisworks.blocks.GrandChalkPart
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.phys.BlockHitResult

class ChalkItem(block: Block, properties: Properties) : BlockItem(block, properties) {
    override fun useOn(context: UseOnContext): InteractionResult {
        val player = context.player ?: return InteractionResult.PASS
        val world = context.level
        val pos = context.clickedPos
        val previous = world.getBlockState(pos)
        if (previous.`is`(Lapisworks.PATTERNED_CHALK.get()) &&
            GrandChalkPart.canForm(world, pos, previous.getValue(ChalkBlock.ATTACHED))) {
            return GrandChalkPart.form(world, pos, player, previous.getValue(ChalkBlock.ATTACHED))
        }
        if (previous.`is`(block)) {
            if (!world.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.clickedFace, context.itemInHand)) {
                return InteractionResult.FAIL
            }
            val next = Lapisworks.PATTERNED_CHALK.get().defaultBlockState()
                .setValue(ChalkBlock.ATTACHED, previous.getValue(ChalkBlock.ATTACHED))
                .setValue(ChalkBlock.CONNECTIONS, previous.getValue(ChalkBlock.CONNECTIONS))
            if (!world.setBlock(pos, next, Block.UPDATE_ALL)) return InteractionResult.FAIL
            world.playSound(player, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 7f)
            world.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, next))
            return InteractionResult.SUCCESS
        }
        val hit = BlockHitResult(context.clickLocation, context.clickedFace, context.clickedPos, context.isInside)
        // BlockItem runs the ordinary placement lifecycle using a one-use stack.
        return super.place(BlockPlaceContext(context.level, player, context.hand, ItemStack(this), hit))
    }
}

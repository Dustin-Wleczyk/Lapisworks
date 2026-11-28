package com.luxof.lapisworks.items

import at.petrak.hexcasting.common.lib.HexSounds
import com.luxof.lapisworks.DiaryDrawings
import com.luxof.lapisworks.Lapisworks
import net.minecraft.ChatFormatting
import net.minecraft.advancements.triggers.CriteriaTriggers
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.stats.Stats
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.level.Level
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import java.util.function.Consumer

class WizardDiaries(properties: Properties) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResult {
        val reader = player as? ServerPlayer ?: return InteractionResult.SUCCESS
        reader.playSound(HexSounds.READ_LORE_FRAGMENT.value(), 1.0f, 1.0f)
        val advancements = reader.level().server.advancements
        val progress = reader.advancements
        val gate = advancements.get(Lapisworks.id("got_lapis"))
        if (gate == null || !progress.getOrStartProgress(gate).isDone) {
            reader.sendSystemMessage(Component.translatable("notif.lapisworks.wizard_diaries.unreadable_diary"))
            return InteractionResult.FAIL
        }

        val stack = reader.getItemInHand(hand)
        val unread = discoveries.mapNotNull { advancements.get(Lapisworks.id(it)) }
            .filterNot { progress.getOrStartProgress(it).isDone }
        if (unread.isEmpty()) {
            reader.sendOverlayMessage(Component.translatable("notif.lapisworks.wizard_diaries.all_gotten"))
            reader.giveExperiencePoints(100)
            stack.shrink(1)
        } else {
            val chosen = unread[level.random.nextInt(unread.size)]
            if (!progress.award(chosen, "grant")) return InteractionResult.FAIL
            refreshDrawings(reader)
            CriteriaTriggers.CONSUME_ITEM.trigger(reader, stack)
            reader.awardStat(Stats.ITEM_USED.get(this))
            if (!reader.isCreative) stack.shrink(1)
        }
        return InteractionResult.SUCCESS
    }

    override fun appendHoverText(stack: ItemStack, context: TooltipContext, display: TooltipDisplay,
                                 output: Consumer<Component>, flag: TooltipFlag) {
        for (line in 1..4) output.accept(Component.translatable("tooltips.lapisworks.wizard_diaries.$line")
            .withStyle(ChatFormatting.DARK_PURPLE))
    }

    companion object {
        private val discoveries = listOf("rediscover_enchsent", "rediscover_flay_artmind",
            "rediscover_hastenature", "rediscover_quenched_indigo")

        internal fun registerGuideProgress() {
            NeoForge.EVENT_BUS.addListener { event: PlayerEvent.PlayerLoggedInEvent ->
                (event.entity as? ServerPlayer)?.let(::refreshDrawings)
            }
        }

        private fun refreshDrawings(player: ServerPlayer) {
            val server = player.level().server
            val manager = server.advancements
            val advancements = player.advancements
            for (family in DiaryDrawings.entries) {
                val discovery = manager.get(Lapisworks.id(family.discovery)) ?: continue
                if (!advancements.getOrStartProgress(discovery).isDone) continue
                val selected = family.selected(server.overworld().seed)
                for (index in family.drawings.indices) {
                    val page = manager.get(Lapisworks.id("${family.discovery}/shape_$index")) ?: continue
                    if (index == selected) advancements.award(page, "grant")
                    else advancements.revoke(page, "grant")
                }
            }
        }
    }
}

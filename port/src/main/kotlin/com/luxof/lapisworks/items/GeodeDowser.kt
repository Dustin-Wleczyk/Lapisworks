package com.luxof.lapisworks.items

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.pigment.FrozenPigment
import at.petrak.hexcasting.api.utils.scanPlayerForMediaStuff
import at.petrak.hexcasting.common.lib.HexItems
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.Vec3

class GeodeDowser(properties: Properties) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResult {
        if (level !is ServerLevel || player !is ServerPlayer) return InteractionResult.SUCCESS
        if (!player.isCreative && !pay(player)) {
            player.sendSystemMessage(Component.translatable("notif.lapisworks.dowser.not_enough_media", 1))
            return InteractionResult.FAIL
        }
        val found = nearest(level, player.blockPosition())
        if (found == null) {
            player.sendSystemMessage(Component.translatable("notif.lapisworks.dowser.couldnt_find"))
            return InteractionResult.SUCCESS
        }
        val eye = player.eyePosition
        val point = eye.add(Vec3.atCenterOf(found).subtract(eye).normalize())
        val color = colorFor(found.distSqr(player.blockPosition()))
        val pigment = FrozenPigment(ItemStack(HexItems.DYE_PIGMENTS.getValue(color).get()), player.uuid)
        ParticleSpray.burst(point, 5.0, 30).sprayParticles(level, pigment)
        return InteractionResult.SUCCESS
    }

    private fun pay(player: ServerPlayer): Boolean {
        val sources = scanPlayerForMediaStuff(player).filter { it.canConstructBattery() }
        var remaining = MediaConstants.DUST_UNIT
        val payment = buildList {
            for (source in sources) {
                if (remaining <= 0) break
                val requested = remaining
                remaining -= source.withdrawMedia(requested, true)
                add(source to requested)
            }
        }
        if (remaining > 0) return false
        for ((source, requested) in payment) source.withdrawMedia(requested, false)
        return true
    }

    companion object {
        private const val RANGE = 100

        @JvmStatic
        fun nearest(level: ServerLevel, origin: BlockPos): BlockPos? {
            val min = origin.offset(-RANGE, -RANGE, -RANGE)
            val max = origin.offset(RANGE, RANGE, RANGE)
            var closest: BlockPos? = null
            var best = Double.POSITIVE_INFINITY
            for (chunkX in (min.x shr 4)..(max.x shr 4)) {
                for (chunkZ in (min.z shr 4)..(max.z shr 4)) {
                    val chunk = level.chunkSource.getChunkNow(chunkX, chunkZ) ?: continue
                    val x = chunkX shl 4
                    val z = chunkZ shl 4
                    for ((index, section) in chunk.sections.withIndex()) {
                        val y = level.getSectionYFromSectionIndex(index) shl 4
                        if (y > max.y || y + 15 < min.y || !section.maybeHas { it.`is`(Blocks.BUDDING_AMETHYST) }) continue
                        val positions = BlockPos.betweenClosed(maxOf(x, min.x), maxOf(y, min.y), maxOf(z, min.z),
                            minOf(x + 15, max.x), minOf(y + 15, max.y), minOf(z + 15, max.z))
                        for (pos in positions) {
                            val distance = pos.distSqr(origin)
                            if (distance < best && section.getBlockState(pos.x and 15, pos.y and 15, pos.z and 15)
                                    .`is`(Blocks.BUDDING_AMETHYST)) {
                                closest = pos.immutable()
                                best = distance
                            }
                        }
                    }
                }
            }
            return closest
        }

        @JvmStatic
        fun colorFor(distanceSquared: Double): DyeColor = when {
            distanceSquared < 16 * 16 -> DyeColor.BLUE
            distanceSquared < 32 * 32 -> DyeColor.LIGHT_BLUE
            distanceSquared < 48 * 48 -> DyeColor.PURPLE
            distanceSquared < 64 * 64 -> DyeColor.PINK
            distanceSquared < 80 * 80 -> DyeColor.ORANGE
            distanceSquared < 96 * 96 -> DyeColor.RED
            else -> DyeColor.BLACK
        }
    }
}

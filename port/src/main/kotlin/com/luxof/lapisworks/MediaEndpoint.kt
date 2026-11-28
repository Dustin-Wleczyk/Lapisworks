package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.addldata.ADMediaHolder
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.casting.mishaps.MishapEntityNotFound
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import com.luxof.lapisworks.blocks.TuneableAmethystEntity
import com.luxof.lapisworks.blocks.RitusEntity
import com.luxof.lapisworks.interop.hexal.LapisalMedia
import com.luxof.lapisworks.interop.hexical.ItemCradleEntity
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.Vec3
import net.neoforged.fml.ModList

internal class MediaEndpoint(
    val identity: Any,
    val position: Vec3,
    val media: () -> Long,
    val insert: (Long, Boolean) -> Long,
    val withdraw: (Long, Boolean) -> Long,
    val isCurrent: (CastingEnvironment) -> Boolean,
) {
    companion object {
        private val hexicalMediaJar = ResourceKey.create(Registries.BLOCK, Identifier.parse("hexical:media_jar"))

        fun target(iota: Iota, env: CastingEnvironment, edit: Boolean): MediaEndpoint? = when (iota) {
            is EntityIota -> {
                val entity = iota.getEntity(env.world) ?: throw MishapEntityNotFound.of(iota)
                env.assertEntityInRange(entity)
                if (entity is ItemEntity) {
                    val stack = entity.item
                    item(stack, entity.position()) { current ->
                        entity.isAlive && current.isEntityInRange(entity) && entity.item === stack && !stack.isEmpty
                    }
                } else if (ModList.get().isLoaded("hexal")) {
                    LapisalMedia.target(entity, env)
                } else {
                    null
                } ?: throw MishapInvalidIota.ofType(iota, if (edit) 1 else 0, "lapisworks.media_transfer_interface")
            }
            is Vec3Iota -> {
                val pos = BlockPos.containing(iota.vec3)
                env.assertPosInRange(pos)
                val block = if (env.world.hasChunkAt(pos)) env.world.getBlockEntity(pos) else null
                when {
                    block is TuneableAmethystEntity -> {
                        if (edit) env.assertPosInRangeForEditing(pos)
                        MediaEndpoint(block, Vec3.atCenterOf(pos), { block.media }, block::insert, block::withdraw) { current ->
                            TuneableAmethystEntity.loaded(current.world, pos) === block && current.canEditBlockAt(pos)
                        }
                    }
                    block is RitusEntity -> {
                        if (edit) env.assertPosInRangeForEditing(pos)
                        MediaEndpoint(block, Vec3.atCenterOf(pos), { block.media }, block::insert, block::withdraw) { current ->
                            current.world.hasChunkAt(pos) && current.world.getBlockEntity(pos) === block && current.canEditBlockAt(pos)
                        }
                    }
                    block is ItemCradleEntity -> {
                        if (edit) env.assertPosInRangeForEditing(pos)
                        val held = block.held()
                        item(held, Vec3.atCenterOf(pos)) { current ->
                            current.world.getBlockEntity(pos) === block && block.held() === held && current.canEditBlockAt(pos)
                        } ?: throw MishapInvalidIota.ofType(iota, if (edit) 1 else 0, "lapisworks.media_transfer_interface")
                    }
                    block is ADMediaHolder && block.blockState.`is`(hexicalMediaJar) -> {
                        if (edit) env.assertPosInRangeForEditing(pos)
                        holder(block, block, Vec3.atCenterOf(pos)) { current ->
                            current.world.getBlockEntity(pos) === block && current.canEditBlockAt(pos)
                        }
                    }
                    else -> null
                }
            }
            else -> null
        }

        fun receiver(env: CastingEnvironment): MediaEndpoint {
            if (ModList.get().isLoaded("hexal")) LapisalMedia.receiver(env)?.let { return it }
            val held = env.getHeldItemToOperateOn { HexAPI.instance().findMediaHolder(it)?.canRecharge() == true }
                ?: throw MishapBadOffhandItem.of(ItemStack.EMPTY, "rechargeable")
            return item(held.stack(), env.mishapSprayPos()) { current ->
                current.getHeldItemToOperateOn { it === held.stack() } != null
            } ?: throw MishapBadOffhandItem.of(ItemStack.EMPTY, "rechargeable")
        }

        private fun item(stack: ItemStack, position: Vec3, isCurrent: (CastingEnvironment) -> Boolean): MediaEndpoint? {
            val holder = HexAPI.instance().findMediaHolder(stack) ?: return null
            return holder(stack, holder, position, isCurrent)
        }

        private fun holder(identity: Any, holder: ADMediaHolder, position: Vec3,
                           isCurrent: (CastingEnvironment) -> Boolean): MediaEndpoint =
            MediaEndpoint(identity, position, holder::getMedia, holder::insertMedia, holder::withdrawMedia, isCurrent)
    }
}

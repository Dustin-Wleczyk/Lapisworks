package com.luxof.lapisworks.items

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.eval.vm.LegacyContinuationNbt
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.PatternIota
import at.petrak.hexcasting.api.item.IotaHolderItem
import at.petrak.hexcasting.common.lib.HexDataComponents
import at.petrak.hexcasting.common.misc.PatternTooltip
import com.luxof.lapisworks.blocks.ChalkWithPatternEntity
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtOps
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData
import net.minecraft.world.item.context.UseOnContext
import java.util.Optional

class AmethystStamp(properties: Properties) : Item(properties), IotaHolderItem {
    override fun writeable(stack: ItemStack) = true

    override fun canWrite(stack: ItemStack, iota: Iota?) = iota == null || iota is PatternIota

    override fun readIota(stack: ItemStack): PatternIota? {
        val modern = stack.get(HexDataComponents.IOTA_HOLDER_IOTA.get())
        if (modern != null) return modern as? PatternIota
        val old = stack.get(DataComponents.CUSTOM_DATA)?.copyTag() ?: return null
        val envelope = old.getCompound("data").orElseGet {
            val raw = old.getCompound("pattern").orElse(null) ?: return@orElseGet null
            CompoundTag().apply {
                putString("hexcasting:type", "hexcasting:pattern")
                put("hexcasting:data", raw)
            }
        } ?: return null
        if (envelope.getStringOr("hexcasting:type", "") != "hexcasting:pattern") return null
        return try {
            val contents = LegacyContinuationNbt.iotas(ListTag().apply { add(envelope) })
            IotaType.TYPED_CODEC.parse(NbtOps.INSTANCE, contents[0]).result().orElse(null) as? PatternIota
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override fun writeDatum(stack: ItemStack, iota: Iota?) {
        if (!canWrite(stack, iota)) return
        stack.set(HexDataComponents.IOTA_HOLDER_IOTA.get(), iota)
        val legacy = stack.get(DataComponents.CUSTOM_DATA) ?: return
        if (legacy.contains("data") || legacy.contains("pattern")) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack) {
                it.remove("data")
                it.remove("pattern")
            }
        }
    }

    override fun getTooltipImage(stack: ItemStack): Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> =
        Optional.ofNullable(readIota(stack)?.let { PatternTooltip(it.pattern, HexAPI.modLoc("textures/gui/slate.png")) })

    override fun useOn(context: UseOnContext): InteractionResult {
        val pos = context.clickedPos
        val player = context.player ?: return InteractionResult.PASS
        val world = context.level
        val chalk = world.getBlockEntity(pos) as? ChalkWithPatternEntity ?: return InteractionResult.FAIL
        val glyph = readIota(context.itemInHand)?.pattern ?: return InteractionResult.FAIL
        if (!world.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.clickedFace, context.itemInHand)) {
            return InteractionResult.FAIL
        }
        if (!world.isClientSide) {
            chalk.stamp(glyph, context.horizontalDirection)
            world.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 3f)
        }
        return InteractionResult.SUCCESS
    }
}

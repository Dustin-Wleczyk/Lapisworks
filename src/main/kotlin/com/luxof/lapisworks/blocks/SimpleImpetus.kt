package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.block.circle.BlockAbstractImpetus
import at.petrak.hexcasting.api.casting.circles.BlockEntityAbstractImpetus
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.api.utils.TreeList
import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.BlockPos
import net.minecraft.core.UUIDUtil
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.village.poi.PoiManager
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import java.util.UUID

class SimpleImpetus(properties: Properties) : BlockAbstractImpetus(properties) {
    override fun getBlockEntityType() = Lapisworks.simpleImpetusEntity.get()

    override fun newBlockEntity(pos: BlockPos, state: BlockState) = SimpleImpetusEntity(pos, state)

    override fun setPlacedBy(level: Level, pos: BlockPos, state: BlockState, placer: LivingEntity?, stack: ItemStack) {
        super.setPlacedBy(level, pos, state, placer, stack)
        if (placer is ServerPlayer) (level.getBlockEntity(pos) as? SimpleImpetusEntity)?.bind(placer)
    }
}

class SimpleImpetusEntity(pos: BlockPos, state: BlockState) : BlockEntityAbstractImpetus(Lapisworks.simpleImpetusEntity.get(), pos, state) {
    var teacher: UUID? = null
        private set
    var taught: HexPattern? = null
        private set

    fun bind(player: ServerPlayer) {
        teacher = player.uuid
        sync()
    }

    internal fun teach(pattern: HexPattern) {
        taught = pattern
        sync()
    }

    override fun startExecution(trigger: ServerPlayer?) {
        val level = level as? ServerLevel ?: return
        if (getExecutionState() != null) return
        val owner = teacher?.let(level::getEntity) as? ServerPlayer ?: return
        super.startExecution(owner)
        val wave = getExecutionState() ?: return
        val initiator: Iota = trigger?.let(::EntityIota) ?: NullIota()
        wave.currentImage = wave.currentImage.copy(stack = TreeList.from(listOf(initiator)))
        setChanged()
    }

    override fun saveModData(output: ValueOutput) {
        super.saveModData(output)
        output.putBoolean("tuned", taught != null)
        taught?.let { output.store("tuned_pattern", HexPattern.CODEC, it) }
        teacher?.let { output.store("player", UUIDUtil.CODEC, it) }
    }

    override fun loadModData(input: ValueInput) {
        super.loadModData(input)
        taught = if (input.getBooleanOr("tuned", false)) input.read("tuned_pattern", HexPattern.CODEC).orElse(null) else null
        teacher = input.read("player", UUIDUtil.CODEC).orElse(null)
    }

    companion object {
        @JvmStatic
        fun hearPattern(env: CastingEnvironment, drawing: HexPattern, valid: Boolean): Boolean {
            val level = env.world
            val center = BlockPos.containing(env.mishapSprayPos())
            val trigger = env.castingEntity as? ServerPlayer
            val signature = drawing.signature
            var claimed = false
            val type = Lapisworks.simpleImpetusPoi.get()
            val positions = level.poiManager.getInRange({ it.value() === type }, center, 32, PoiManager.Occupancy.ANY)
            positions.forEach { record ->
                val pos = record.pos
                val chunk = level.chunkSource.getChunkNow(pos.x shr 4, pos.z shr 4) ?: return@forEach
                val impetus = chunk.getBlockEntity(pos) as? SimpleImpetusEntity ?: return@forEach
                val filter = impetus.taught
                if (filter == null && valid) impetus.startExecution(trigger)
                else if (filter?.signature == signature) {
                    impetus.startExecution(trigger)
                    claimed = true
                }
            }
            return claimed
        }
    }
}

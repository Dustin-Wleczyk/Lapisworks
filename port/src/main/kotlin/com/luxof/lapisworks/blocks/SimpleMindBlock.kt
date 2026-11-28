package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.block.HexBlockEntity
import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.npc.villager.Villager
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.EntityTickEvent
import kotlin.math.floor

class SimpleMindBlock(properties: Properties) : Block(properties), EntityBlock {
    init {
        registerDefaultState(stateDefinition.any().setValue(FILLED, 0))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FILLED)
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState) = SimpleMindEntity(pos, state)

    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        if (level is ServerLevel && type === Lapisworks.MIND_ENTITY.get()) BlockEntityTicker { _, _, _, mind ->
            (mind as SimpleMindEntity).gather(level)
        } else null

    companion object {
        @JvmField val FILLED = IntegerProperty.create("filled", 0, 14)
    }
}

class SimpleMindEntity(pos: BlockPos, state: BlockState) : HexBlockEntity(Lapisworks.MIND_ENTITY.get(), pos, state) {
    var completion = 0.0
        private set

    internal fun setCompletion(level: ServerLevel, value: Double) {
        val next = value.coerceIn(0.0, 100.0)
        if (next == completion) return
        completion = next
        val filled = floor(completion / 7.14).toInt().coerceIn(0, 14)
        val state = blockState
        if (state.getValue(SimpleMindBlock.FILLED) != filled) {
            level.setBlock(blockPos, state.setValue(SimpleMindBlock.FILLED, filled), Block.UPDATE_ALL)
            sync()
        } else {
            setChanged()
        }
    }

    internal fun gather(level: ServerLevel) {
        if (completion >= 100.0) return
        val donors = level.getEntitiesOfClass(Villager::class.java, AABB.ofSize(Vec3.atCenterOf(blockPos), 10.0, 10.0, 10.0)) {
            it.isAlive && !HexAPI.instance().isBrainswept(it) &&
                it.persistentData.getDoubleOr(MIND_USED, 0.0) < 100.0 &&
                it.persistentData.getIntOr(SLEEP_COOLDOWN, 0) == 0
        }.toMutableList()
        var progress = completion
        for (index in 0 until minOf(3, donors.size)) {
            val donor = donors.removeAt(level.random.nextInt(donors.size))
            val data = donor.persistentData
            if (index == 0 && donor.isSleeping) {
                data.putInt(SLEEP_COOLDOWN, 24_000)
                progress += 15.0
                break
            }
            data.putDouble(MIND_USED, (data.getDoubleOr(MIND_USED, 0.0) + EXHAUSTION).coerceAtMost(100.0))
            data.putInt(RECOVERY_COOLDOWN, 400)
            progress += 100.0 / 24_000
        }
        setCompletion(level, progress)
    }

    override fun saveModData(output: ValueOutput) = output.putDouble("mindCompletion", completion)

    override fun loadModData(input: ValueInput) {
        completion = input.getDoubleOr("mindCompletion", 0.0).takeIf(Double::isFinite)?.coerceIn(0.0, 100.0) ?: 0.0
    }

    companion object {
        private const val MIND_USED = "LAPISWORKS_MIND_USED"
        private const val RECOVERY_COOLDOWN = "LAPISWORKS_MIND_HEAL_COOLDOWN"
        private const val SLEEP_COOLDOWN = "LAPISWORKS_MIND_SLEEP_COOLDOWN"
        private const val EXHAUSTION = 100.0 / 4_800
        private const val RECOVERY = 100.0 / 2_400

        internal fun registerDonorRecovery() {
            NeoForge.EVENT_BUS.addListener(::recover)
        }

        private fun recover(event: EntityTickEvent.Pre) {
            val villager = event.entity as? Villager ?: return
            if (villager.level() !is ServerLevel) return
            val data = villager.persistentData
            val cooldown = data.getIntOr(RECOVERY_COOLDOWN, 0)
            val used = data.getDoubleOr(MIND_USED, 0.0)
            if (cooldown > 1) data.putInt(RECOVERY_COOLDOWN, cooldown - 1)
            else if (cooldown == 1) data.remove(RECOVERY_COOLDOWN)
            else if (used > RECOVERY) data.putDouble(MIND_USED, used - RECOVERY)
            else if (used > 0.0) data.remove(MIND_USED)
            val sleep = data.getIntOr(SLEEP_COOLDOWN, 0)
            if (sleep > 1) data.putInt(SLEEP_COOLDOWN, sleep - 1)
            else if (sleep == 1) data.remove(SLEEP_COOLDOWN)
        }
    }
}

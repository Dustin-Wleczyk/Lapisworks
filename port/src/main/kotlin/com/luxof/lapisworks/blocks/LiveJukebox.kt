package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.block.HexBlockEntity
import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.entity.SkullBlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.BlockHitResult
import kotlin.math.pow

class LiveJukebox(properties: Properties) : Block(properties), EntityBlock {
    override fun newBlockEntity(pos: BlockPos, state: BlockState) = LiveJukeboxEntity(pos, state)

    override fun useWithoutItem(state: BlockState, level: Level, pos: BlockPos, player: Player, hit: BlockHitResult): InteractionResult {
        if (level is ServerLevel) (level.getBlockEntity(pos) as? LiveJukeboxEntity)?.play()
        return InteractionResult.SUCCESS
    }

    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        if (level is ServerLevel && type === Lapisworks.liveJukeboxEntity.get()) BlockEntityTicker { _, _, _, jukebox ->
            (jukebox as LiveJukeboxEntity).tick(level)
        } else null
}

class LiveJukeboxEntity(pos: BlockPos, state: BlockState) : HexBlockEntity(Lapisworks.liveJukeboxEntity.get(), pos, state) {
    private var notes = emptyList<Int>()
    private var rate = 0
    private var playing = ArrayDeque<Int>()
    private var phase = 0
    internal val melody get() = notes
    internal val tempo get() = rate

    internal fun teach(notes: List<Int>, rate: Int) {
        this.notes = notes.toList()
        this.rate = rate
        playing.clear()
        phase = 0
        sync()
    }

    internal fun play() {
        playing = if (rate == 0) ArrayDeque() else ArrayDeque(notes)
        phase = 0
        sync()
    }

    internal fun tick(level: ServerLevel) {
        if (playing.isEmpty() || rate == 0) return
        phase += rate
        if (phase < 20) {
            setChanged()
            return
        }
        phase -= 20
        val note = playing.removeFirst()
        if (playing.isEmpty()) phase = 0
        setChanged()
        val above = level.getBlockState(blockPos.above()).instrument()
        val below = level.getBlockState(blockPos.below()).instrument()
        val instrument = when {
            above.worksAboveNoteBlock() -> above
            below.worksAboveNoteBlock() -> NoteBlockInstrument.HARP
            else -> below
        }
        level.sendParticles(ParticleTypes.NOTE, blockPos.x + 0.5, blockPos.y + 1.2, blockPos.z + 0.5,
            0, note / 24.0, 0.0, 0.0, 1.0)
        val sound = if (instrument.hasCustomSound()) {
            val head = level.getBlockEntity(blockPos.above()) as? SkullBlockEntity
            head?.noteBlockSound?.let(SoundEvent::createVariableRangeEvent) ?: return
        } else instrument.soundEvent.value()
        level.playSound(null, blockPos, sound, SoundSource.BLOCKS, 1.0f,
            (0.5 * 2.0.pow(note / 12.0)).toFloat())
    }

    override fun saveModData(output: ValueOutput) {
        output.putIntArray("jukeboxNotes", notes.toIntArray())
        output.putInt("jukeboxFrequency", rate)
        output.putIntArray("jukeboxPlaying", playing.toIntArray())
        output.putInt("jukeboxPlaybackPhase", phase)
    }

    override fun loadModData(input: ValueInput) {
        notes = input.getIntArray("jukeboxNotes").orElseGet { intArrayOf() }.filter { it in 0..24 }
        rate = input.getIntOr("jukeboxFrequency", 0).coerceIn(0, 20)
        playing = if (rate == 0) ArrayDeque()
            else ArrayDeque(input.getIntArray("jukeboxPlaying").orElseGet { intArrayOf() }.filter { it in 0..24 })
        val elapsed = input.getIntOr("jukeboxTimeBetweenNotesATM", 0).coerceIn(0, 20)
        phase = if (playing.isEmpty()) 0 else input.getIntOr("jukeboxPlaybackPhase", elapsed * rate).coerceIn(0, 19)
    }
}

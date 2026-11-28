package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.eval.env.StaffCastEnv
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM
import at.petrak.hexcasting.api.casting.iota.PatternIota
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.common.lib.HexAttributes
import com.luxof.lapisworks.AmelJar
import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.items.AmethystStamp
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.core.UUIDUtil
import net.minecraft.core.registries.Registries
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.TagKey
import net.minecraft.util.RandomSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.ScheduledTickAccess
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.BooleanProperty
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import java.util.UUID

open class GrandChalkPart(properties: Properties, defaultRole: Int = 0) : Block(properties) {
    init {
        registerDefaultState(stateDefinition.any().setValue(ChalkBlock.ATTACHED, Direction.DOWN).setValue(ROLE, defaultRole))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(ChalkBlock.ATTACHED, ROLE)
    }

    override fun getShape(state: BlockState, world: BlockGetter, pos: BlockPos, context: CollisionContext) =
        ChalkBlock.shapeFor(state.getValue(ChalkBlock.ATTACHED))

    override fun canSurvive(state: BlockState, world: LevelReader, pos: BlockPos): Boolean {
        val attached = state.getValue(ChalkBlock.ATTACHED)
        val support = pos.relative(attached)
        val surface = world.getBlockState(support)
        return !surface.`is`(FORBIDDEN) && surface.isFaceSturdy(world, support, attached.opposite)
    }

    override fun updateShape(
        state: BlockState, world: LevelReader, ticks: ScheduledTickAccess, pos: BlockPos, side: Direction,
        neighborPos: BlockPos, neighborState: BlockState, random: RandomSource,
    ): BlockState =
        if (side == state.getValue(ChalkBlock.ATTACHED) && !canSurvive(state, world, pos)) Blocks.AIR.defaultBlockState()
        else state

    override fun affectNeighborsAfterRemoval(state: BlockState, world: ServerLevel, pos: BlockPos, movedByPiston: Boolean) {
        super.affectNeighborsAfterRemoval(state, world, pos, movedByPiston)
        val attached = state.getValue(ChalkBlock.ATTACHED)
        val center = centerOf(pos, attached, state.getValue(ROLE))
        if (state.getValue(ROLE) == CENTER || world.getBlockState(center).`is`(Lapisworks.GRAND_CHALK_CENTER.get())) {
            removeGroup(world, center, attached)
        }
    }

    override fun useItemOn(
        stack: ItemStack, state: BlockState, world: Level, pos: BlockPos, player: Player,
        hand: InteractionHand, hit: BlockHitResult,
    ): InteractionResult = interact(stack, state, world, pos, player, hand)

    override fun useWithoutItem(
        state: BlockState, world: Level, pos: BlockPos, player: Player, hit: BlockHitResult,
    ): InteractionResult = interact(ItemStack.EMPTY, state, world, pos, player, InteractionHand.MAIN_HAND)

    private fun interact(
        stack: ItemStack, state: BlockState, world: Level, pos: BlockPos, player: Player, hand: InteractionHand,
    ): InteractionResult {
        val center = centerOf(pos, state.getValue(ChalkBlock.ATTACHED), state.getValue(ROLE))
        val tile = world.getBlockEntity(center) as? GrandChalkEntity ?: return InteractionResult.PASS
        if (!player.mayBuild() || !world.mayInteract(player, center)) return InteractionResult.FAIL
        if (tile.active) return InteractionResult.FAIL
        when {
            stack.`is`(Lapisworks.CHALK_ITEM.get()) -> {
                if (world is ServerLevel) tile.toggleTexture()
                return InteractionResult.SUCCESS
            }
            stack.item is AmethystStamp -> {
                val glyph = (stack.item as AmethystStamp).readIota(stack)?.pattern
                    ?: return InteractionResult.FAIL
                if (world is ServerLevel) tile.stamp(glyph)
                return InteractionResult.SUCCESS
            }
            stack.isEmpty || stack.`is`(Lapisworks.amelTag) || stack.item is AmelJar -> {
                if (tile.pattern == null || player.getAttributeValue(HexAttributes.FEEBLE_MIND) > 0) return InteractionResult.FAIL
                val consumable = stack.`is`(Lapisworks.amelTag) || stack.item is AmelJar && AmelJar.amount(stack) > 0
                if (player is ServerPlayer && !tile.begin(player, hand, consumable)) return InteractionResult.FAIL
                return InteractionResult.SUCCESS
            }
            else -> return InteractionResult.PASS
        }
    }

    companion object {
        @JvmField val ROLE: IntegerProperty = IntegerProperty.create("role", 0, 8)
        const val CENTER = 4
        private val FORBIDDEN = TagKey.create(Registries.BLOCK, Lapisworks.id("cant_place_chalk_on"))

        private fun offset(pos: BlockPos, attached: Direction, role: Int, sign: Int): BlockPos {
            val across = if (attached.axis == Direction.Axis.X) Direction.UP else Direction.EAST
            val down = if (attached.axis == Direction.Axis.Z) Direction.UP else Direction.SOUTH
            return pos.relative(across, sign * (role % 3 - 1)).relative(down, sign * (role / 3 - 1))
        }

        private fun centerOf(pos: BlockPos, attached: Direction, role: Int) = offset(pos, attached, role, -1)

        fun canForm(world: Level, center: BlockPos, attached: Direction): Boolean = (0..8).all { role ->
            val pos = offset(center, attached, role, 1)
            if (!world.hasChunkAt(pos)) return@all false
            val state = world.getBlockState(pos)
            state.`is`(Lapisworks.PATTERNED_CHALK.get()) && state.getValue(ChalkBlock.ATTACHED) == attached
                && !state.getValue(ChalkBlock.POWERED) && state.canSurvive(world, pos)
        }

        fun form(world: Level, center: BlockPos, player: Player, attached: Direction): InteractionResult {
            if (!canForm(world, center, attached) || (0..8).any { !world.mayInteract(player, offset(center, attached, it, 1)) }) {
                return InteractionResult.FAIL
            }
            if (world is ServerLevel) {
                for (role in (0..8).filter { it != CENTER } + CENTER) {
                    val block = if (role == CENTER) Lapisworks.GRAND_CHALK_CENTER.get() else Lapisworks.GRAND_CHALK_PART.get()
                    var target = block.defaultBlockState().setValue(ChalkBlock.ATTACHED, attached).setValue(ROLE, role)
                    if (role == CENTER) target = target.setValue(GrandChalkCenter.FACING, player.direction)
                    world.setBlock(offset(center, attached, role, 1), target, UPDATE_ALL)
                }
                world.playSound(null, center, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 1f, 1f)
            }
            return InteractionResult.SUCCESS
        }

        fun isComplete(world: Level, center: BlockPos, attached: Direction): Boolean = (0..8).all { role ->
            val pos = offset(center, attached, role, 1)
            if (!world.hasChunkAt(pos)) return@all false
            val state = world.getBlockState(pos)
            val type = if (role == CENTER) Lapisworks.GRAND_CHALK_CENTER.get() else Lapisworks.GRAND_CHALK_PART.get()
            state.`is`(type) && state.getValue(ChalkBlock.ATTACHED) == attached && state.getValue(ROLE) == role
        }

        fun removeGroup(world: ServerLevel, center: BlockPos, attached: Direction) {
            val state = world.getBlockState(center)
            if (state.`is`(Lapisworks.GRAND_CHALK_CENTER.get()) && state.getValue(ChalkBlock.ATTACHED) == attached) {
                world.removeBlock(center, false)
            }
            for (role in 0..8) {
                if (role == CENTER) continue
                val pos = offset(center, attached, role, 1)
                if (!world.hasChunkAt(pos)) continue
                val part = world.getBlockState(pos)
                if (part.`is`(Lapisworks.GRAND_CHALK_PART.get()) && part.getValue(ROLE) == role &&
                    part.getValue(ChalkBlock.ATTACHED) == attached) world.removeBlock(pos, false)
            }
        }
    }
}

class GrandChalkCenter(properties: Properties) : GrandChalkPart(properties, CENTER), EntityBlock {
    init {
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ALTERNATE, false))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        super.createBlockStateDefinition(builder)
        builder.add(FACING, ALTERNATE)
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState) = GrandChalkEntity(pos, state)

    override fun <T : BlockEntity> getTicker(
        world: Level, state: BlockState, type: BlockEntityType<T>,
    ): BlockEntityTicker<T>? =
        if (type !== Lapisworks.GRAND_CHALK_ENTITY.get()) null
        else if (world is ServerLevel) BlockEntityTicker { _, _, _, tile -> (tile as GrandChalkEntity).advance(world) }
        else BlockEntityTicker { _, _, _, tile -> (tile as GrandChalkEntity).advanceVisual() }

    companion object {
        @JvmField val FACING = BlockStateProperties.HORIZONTAL_FACING
        @JvmField val ALTERNATE: BooleanProperty = BooleanProperty.create("alternate")
    }
}

class GrandChalkEntity(pos: BlockPos, state: BlockState) : BlockEntity(Lapisworks.GRAND_CHALK_ENTITY.get(), pos, state) {
    var pattern: HexPattern? = null
        private set
    var elapsed: Int = 0
        private set
    private var owner: UUID? = null
    private var offhand = false
    private var disappear = false
    val active get() = owner != null

    fun toggleTexture() {
        val world = level as? ServerLevel ?: return
        val state = blockState
        world.setBlock(blockPos, state.setValue(GrandChalkCenter.ALTERNATE, !state.getValue(GrandChalkCenter.ALTERNATE)), Block.UPDATE_CLIENTS)
        world.playSound(null, blockPos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 1f, 1f)
    }

    fun stamp(glyph: HexPattern) {
        if (active) return
        pattern = glyph
        publish()
        level?.playSound(null, blockPos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 3f)
    }

    fun begin(player: ServerPlayer, hand: InteractionHand, disappear: Boolean): Boolean {
        if (active || pattern == null || !GrandChalkPart.isComplete(player.level(), blockPos, blockState.getValue(ChalkBlock.ATTACHED))) {
            return false
        }
        owner = player.uuid
        elapsed = 0
        offhand = hand == InteractionHand.OFF_HAND
        this.disappear = disappear
        publish()
        return true
    }

    fun advanceVisual() {
        if (active && elapsed < 140) elapsed++
    }

    fun advance(world: ServerLevel) {
        val starter = owner ?: return
        elapsed++
        setChanged()
        if (elapsed == 100) {
            val player = world.getEntity(starter) as? ServerPlayer
            val glyph = pattern
            if (player != null && glyph != null && player.isAlive && player.getAttributeValue(HexAttributes.FEEBLE_MIND) <= 0) {
                val hand = if (offhand) InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND
                val api = HexAPI.instance()
                val env = object : StaffCastEnv(player, hand) {
                    override fun extractMediaEnvironment(cost: Long, simulate: Boolean) =
                        super.extractMediaEnvironment(cost / 2 + cost % 2, simulate)
                }
                val vm = CastingVM(api.getStaffcastVM(player, hand).image.withOverriddenUsedOps(0), env)
                val result = vm.queueExecuteAndWrapIota(PatternIota(glyph), world)
                if (result.isStackClear) {
                    api.setStaffcastImage(player, null)
                    api.setPatterns(player, emptyList())
                } else {
                    api.setStaffcastImage(player, vm.image.withOverriddenUsedOps(0))
                }
            }
            publish()
        }
        if (elapsed >= 140) {
            owner = null
            elapsed = 0
            publish()
            if (disappear) GrandChalkPart.removeGroup(world, blockPos, blockState.getValue(ChalkBlock.ATTACHED))
        }
    }

    private fun publish() {
        setChanged()
        level?.sendBlockUpdated(blockPos, blockState, blockState, Block.UPDATE_CLIENTS)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        pattern?.let { output.store("pattern", HexPattern.CODEC, it) }
        owner?.let { output.store("owner", UUIDUtil.CODEC, it) }
        output.putInt("elapsed", elapsed)
        output.putBoolean("offhand", offhand)
        output.putBoolean("disappear", disappear)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        pattern = input.read("pattern", HexPattern.CODEC).orElse(null)
        owner = input.read("owner", UUIDUtil.CODEC).orElse(null)
        elapsed = input.getIntOr("elapsed", 0).coerceIn(0, 140)
        offhand = input.getBooleanOr("offhand", false)
        disappear = input.getBooleanOr("disappear", false)
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(registries: HolderLookup.Provider) = saveWithoutMetadata(registries)
}

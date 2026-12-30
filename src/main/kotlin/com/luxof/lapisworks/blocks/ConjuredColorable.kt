package com.luxof.lapisworks.blocks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.pigment.FrozenPigment
import at.petrak.hexcasting.common.lib.HexItems
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.Util
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.block.state.properties.IntegerProperty

class ConjuredColorable(properties: Properties) : Block(properties) {
    init {
        registerDefaultState(stateDefinition.any().setValue(COLOR, 0).setValue(PIGMENT, DyeColor.BLACK))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(COLOR, PIGMENT)
    }

    override fun stepOn(level: Level, pos: BlockPos, state: BlockState, entity: Entity) {
        super.stepOn(level, pos, state, entity)
        if (level is ServerLevel) {
            val pigment = HexItems.DYE_PIGMENTS.getValue(state.getValue(PIGMENT)).get()
            ParticleSpray.cloud(entity.position(), 1.0, 1).sprayParticles(level, FrozenPigment(ItemStack(pigment), Util.NIL_UUID))
        }
    }

    companion object {
        @JvmField val COLOR: IntegerProperty = IntegerProperty.create("color", 0, 15)
        @JvmField val PIGMENT: EnumProperty<DyeColor> = EnumProperty.create("pigment", DyeColor::class.java)
    }
}

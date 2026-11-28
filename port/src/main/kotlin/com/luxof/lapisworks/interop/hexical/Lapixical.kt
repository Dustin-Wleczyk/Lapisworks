package com.luxof.lapisworks.interop.hexical

import com.luxof.lapisworks.Lapisworks
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.shapes.CollisionContext
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

internal object Lapixical {
    private val blocks = DeferredRegister.createBlocks(Lapisworks.MOD_ID)
    private val items = DeferredRegister.createItems(Lapisworks.MOD_ID)
    private val entities = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Lapisworks.MOD_ID)
    val rod = blocks.registerBlock("rod", ::Rod, Supplier { BlockBehaviour.Properties.ofFullCopy(Blocks.LIGHTNING_ROD.weathering().unaffected()) })
    val cradle = blocks.registerBlock("cradle", ::ItemCradle, Supplier {
        BlockBehaviour.Properties.ofFullCopy(Blocks.LIGHTNING_ROD.weathering().unaffected())
    })
    val holder = blocks.registerBlock("amel_constructs/holder", ::CircleHolder, Supplier {
        BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_TILES).strength(4f, 4f)
    })
    val cradleEntity = entities.register("cradle_entity_type", Supplier {
        BlockEntityType(::ItemCradleEntity, cradle.get())
    })
    val holderEntity = entities.register("holder_entity_type", Supplier {
        BlockEntityType(::CircleHolderEntity, holder.get())
    })

    fun register(bus: IEventBus) {
        items.registerSimpleBlockItem(rod)
        items.registerSimpleBlockItem(cradle)
        items.registerSimpleBlockItem(holder)
        blocks.register(bus)
        items.register(bus)
        entities.register(bus)
        CircleHolderHands.register(bus)
    }
}

internal class Rod(properties: Properties) : Block(properties) {
    override fun getShape(state: BlockState, world: BlockGetter, pos: BlockPos, context: CollisionContext) = SHAPE

    companion object {
        private val SHAPE = box(6.0, 0.0, 6.0, 10.0, 16.0, 10.0)
    }
}

package com.luxof.lapisworks.interop.hexical

import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.CastingRegistries
import at.petrak.hexcasting.api.casting.eval.env.CircleCastEnv
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.ImageComponentType
import com.luxof.lapisworks.Lapisworks
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.core.UUIDUtil
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.Identifier
import net.minecraft.world.InteractionHand
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModList
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.UUID
import java.util.function.Supplier

internal object CircleHolderHands {
    private val images = DeferredRegister.create(HexRegistries.IMAGE_COMPONENT, Lapisworks.MOD_ID)
    private val main = images.register("holder_main_hand", Supplier { ImageComponentType(Anchor.CODEC, Anchor.STREAM, false) })
    private val off = images.register("holder_off_hand", Supplier { ImageComponentType(Anchor.CODEC, Anchor.STREAM, false) })
    private val pedestalHand = Identifier.parse("hexical:impetus_hand")

    fun register(bus: IEventBus) = images.register(bus)

    fun bind(image: CastingImage, env: CircleCastEnv, holder: CircleHolderEntity): CastingImage {
        if (!env.canEditBlockAt(holder.blockPos)) return image
        val anchor = Anchor(holder.blockPos, holder.anchor)
        if (holder.hand == InteractionHand.MAIN_HAND) return image.withComponent(main.get(), anchor)
        val previous = CastingRegistries.active().imageComponents().get().getValue(pedestalHand)
        return (previous?.let(image::withoutComponent) ?: image).withComponent(off.get(), anchor)
    }

    @JvmStatic
    fun bound(env: CircleCastEnv, hand: InteractionHand): CircleHolderEntity? {
        if (!ModList.get().isLoaded("hexical")) return null
        val component = if (hand == InteractionHand.MAIN_HAND) main.get() else off.get()
        val anchor = env.circleState().currentImage.getComponent(component) ?: return null
        if (!env.world.hasChunkAt(anchor.pos) || !env.canEditBlockAt(anchor.pos)) return null
        return (env.world.getBlockEntity(anchor.pos) as? CircleHolderEntity)?.takeIf { it.anchor == anchor.id }
    }

    private data class Anchor(val pos: BlockPos, val id: UUID) {
        companion object {
            val CODEC = RecordCodecBuilder.create<Anchor> { instance ->
                instance.group(BlockPos.CODEC.fieldOf("pos").forGetter(Anchor::pos),
                    UUIDUtil.CODEC.fieldOf("id").forGetter(Anchor::id)).apply(instance, ::Anchor)
            }
            val STREAM = StreamCodec.composite(BlockPos.STREAM_CODEC, Anchor::pos, UUIDUtil.STREAM_CODEC, Anchor::id, ::Anchor)
        }
    }
}

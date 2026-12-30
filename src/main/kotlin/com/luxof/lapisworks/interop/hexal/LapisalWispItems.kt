package com.luxof.lapisworks.interop.hexal

import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.ActionRegistryEntry
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.api.casting.mishaps.MishapBadEntity
import at.petrak.hexcasting.api.misc.MediaConstants
import com.luxof.lapisworks.Lapisworks
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.registries.DeferredRegister
import net.neoforged.neoforge.registries.NeoForgeRegistries
import ram.talia.hexal.api.casting.mishaps.MishapOthersWisp
import ram.talia.hexal.common.entities.BaseCastingWisp
import java.util.function.Supplier

internal object LapisalWispItems {
    private const val COST = 5 * MediaConstants.DUST_UNIT / 2
    private val actions = DeferredRegister.create(HexRegistries.ACTION, Lapisworks.MOD_ID)
    private val attachments = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Lapisworks.MOD_ID)
    private val carried = attachments.register("wisp_held_stack", Supplier {
        AttachmentType.builder(Supplier { ItemStack.EMPTY })
            .serialize(ItemStack.OPTIONAL_CODEC.fieldOf("item")) { !it.isEmpty }
            .sync({ _, _ -> true }, ItemStack.OPTIONAL_STREAM_CODEC)
            .build()
    })

    init {
        actions.register("gib_wisp_item", Supplier {
            ActionRegistryEntry(HexPattern.fromAngleString("aqawewewaqaweqqaqqedeae", HexDir.NORTH_WEST), GiveItem)
        })
        actions.register("take_away_poor_baby_wisp_candy_like_evil_monster", Supplier {
            ActionRegistryEntry(HexPattern.fromAngleString("dedwqwqwdedwqeedeeqaqdq", HexDir.SOUTH_WEST), DropItem)
        })
    }

    fun register(bus: IEventBus) {
        actions.register(bus)
        attachments.register(bus)
    }

    @JvmStatic
    fun held(wisp: BaseCastingWisp): ItemStack = wisp.getExistingData(carried).orElse(ItemStack.EMPTY)

    @JvmStatic
    fun setHeld(wisp: BaseCastingWisp, stack: ItemStack) {
        if (stack.isEmpty) wisp.removeData(carried) else wisp.setData(carried, stack.copy())
    }

    private fun ownedWisp(args: List<Iota>, env: CastingEnvironment, argc: Int): BaseCastingWisp {
        val entity = args.getEntity(env.world, 0, argc)
        env.assertEntityInRange(entity)
        val wisp = entity as? BaseCastingWisp ?: throw MishapBadEntity.of(entity, "lapisworks.casting_wisp")
        if (!canAccess(wisp, env)) throw MishapOthersWisp(wisp.caster)
        return wisp
    }

    private fun canAccess(wisp: BaseCastingWisp, env: CastingEnvironment): Boolean =
        wisp.isAlive && wisp.caster != null && wisp.caster === env.castingEntity && env.isEntityInRange(wisp)

    private object GiveItem : SpellAction {
        override val argc = 2

        override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
            val wisp = ownedWisp(args, env, argc)
            val target = args.getEntity(env.world, 1, argc)
            env.assertEntityInRange(target)
            val item = target as? ItemEntity ?: throw MishapBadEntity.of(target, "item")
            val effect = object : RenderedSpell {
                override fun cast(env: CastingEnvironment) {
                    if (!canAccess(wisp, env) || !item.isAlive || item.item.isEmpty || !env.isEntityInRange(item)) return
                    val previous = held(wisp).copy()
                    setHeld(wisp, item.item)
                    if (previous.isEmpty) item.discard() else item.item = previous
                }
            }
            return SpellAction.Result(effect, COST, listOf(
                ParticleSpray.burst(env.mishapSprayPos(), 2.0, 10),
                ParticleSpray.burst(wisp.position(), 2.0, 10),
                ParticleSpray.burst(item.position(), 2.0, 10)))
        }
    }

    private object DropItem : SpellAction {
        override val argc = 1

        override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
            val wisp = ownedWisp(args, env, argc)
            val effect = object : RenderedSpell {
                override fun cast(env: CastingEnvironment) {
                    if (!canAccess(wisp, env)) return
                    val stack = held(wisp)
                    if (stack.isEmpty) return
                    val drop = ItemEntity(env.world, wisp.x, wisp.y, wisp.z, stack.copy())
                    drop.setDefaultPickUpDelay()
                    if (env.world.addFreshEntity(drop)) setHeld(wisp, ItemStack.EMPTY)
                }
            }
            return SpellAction.Result(effect, COST, listOf(
                ParticleSpray.burst(env.mishapSprayPos(), 2.0, 10),
                ParticleSpray.burst(wisp.position(), 2.0, 10)))
        }
    }
}

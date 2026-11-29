package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.ActionRegistryEntry
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import at.petrak.hexcasting.api.utils.TreeList
import com.luxof.lapisworks.items.FocusNecklace
import com.luxof.lapisworks.items.Collar
import com.luxof.lapisworks.items.WornNecklaces
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.registries.DeferredRegister

object NecklaceActions {
    private val actions = DeferredRegister.create(HexRegistries.ACTION, Lapisworks.MOD_ID)
    private fun register(id: String, drawing: String, action: Action) {
        actions.register(id) { -> ActionRegistryEntry(HexPattern.fromAngleString(drawing, HexDir.NORTH_WEST), action) }
    }

    init {
        register("read_necklace", "waaqqqqqeww", Read)
        register("write_necklace", "wadeeeeeqww", Write)
        register("readable_necklace", "wwaaqqqqqew", Check(false))
        register("writeable_necklace", "wwadeeeeeqw", Check(true))
    }

    fun register(bus: IEventBus) = actions.register(bus)

    @JvmStatic
    fun hasOwnNecklace(env: CastingEnvironment): Boolean = find(env, ::ownNecklace) != null

    @JvmStatic
    fun hasIotaNecklace(env: CastingEnvironment): Boolean = find(env) { holder(it) != null } != null

    private fun find(env: CastingEnvironment, matches: (ItemStack) -> Boolean): WornNecklaces.Slot? {
        val entity = env.castingEntity ?: return null
        return WornNecklaces.find(entity, matches)
    }

    private fun holder(stack: ItemStack) = HexAPI.instance().findIotaHolder(stack)
    private fun read(stack: ItemStack): Iota? = holder(stack)?.let { it.readIota() ?: it.emptyIota() }
    private fun ownNecklace(stack: ItemStack) = stack.item is FocusNecklace || Collar.hasFocus(stack)

    private object Read : ConstMediaAction {
        override val argc = 0
        override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
            val slot = find(env) { read(it) != null } ?: throw NecklaceMishap("iota.read")
            return listOf(read(slot.stack()) ?: throw NecklaceMishap("iota.read"))
        }
    }

    private object Write : SpellAction {
        override val argc = 1
        override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
            val datum = args[0]
            val slot = find(env) { holder(it)?.writeIota(datum, true) == true } ?: throw NecklaceMishap("iota.write")
            val player = env.castingEntity as? ServerPlayer ?: throw NecklaceMishap("iota.write")
            MishapOthersName.getTrueNameMishapFromDatum(env.world, datum, player)?.let { throw it }
            return SpellAction.Result(object : RenderedSpell {
                override fun cast(env: CastingEnvironment) {
                    val copy = slot.stack().copy()
                    if (holder(copy)?.writeIota(datum, false) == true) slot.replaceIfCurrent(copy)
                }
            }, 0, emptyList())
        }
    }

    private class Check(private val write: Boolean) : ConstMediaAction {
        override val argc = 0
        override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
            val accepted = find(env) { stack ->
                ownNecklace(stack) && if (write) holder(stack)?.writeable() == true else read(stack) != null
            }
            return listOf(BooleanIota(accepted != null))
        }
    }

    private class NecklaceMishap(private val operation: String) : Mishap() {
        override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.BROWN)
        override fun errorMessage(env: CastingEnvironment, errorCtx: Context) =
            Component.translatable("mishap.lapisworks.necklace", Component.translatable("hexcasting.mishap.bad_item.$operation"))

        override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack
    }
}

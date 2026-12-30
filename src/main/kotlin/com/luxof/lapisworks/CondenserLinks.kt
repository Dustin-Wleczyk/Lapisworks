package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.misc.MediaConstants
import com.luxof.lapisworks.blocks.MediaCondenserEntity
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.Vec3

internal class LinkCondensers(private val link: Boolean) : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val firstPos = args.getBlockPos(0, argc)
        val secondPos = args.getBlockPos(1, argc)
        val first = env.condenser(firstPos, edit = true)
        val second = env.condenser(secondPos, edit = true)
        if (first === second || !valid(first, second))
            throw MishapBadBlock.of(secondPos, if (link) "condenser_link_available" else "condenser_link_present")

        val amel = if (link) (Vec3.atCenterOf(firstPos).distanceTo(Vec3.atCenterOf(secondPos)) / 32).toInt().coerceAtLeast(1) else 0
        val vault = Vault(env)
        if (amel > 0 && vault.drain(amel, true, false, ::isAmel) != amel)
            throw MishapBadOffhandItem(ItemStack.EMPTY, Component.translatable("mishaps.lapisworks.descs.condensers_need_amel", amel))

        val spell = object : RenderedSpell {
            override fun cast(current: CastingEnvironment) {
                if (MediaCondenserEntity.loaded(current.world, firstPos) !== first ||
                    MediaCondenserEntity.loaded(current.world, secondPos) !== second ||
                    !current.hasEditPermissionsAt(firstPos) || !current.hasEditPermissionsAt(secondPos) || !valid(first, second))
                    return
                if (amel > 0) {
                    if (vault.drain(amel, true, false, ::isAmel) != amel) return
                    vault.drain(amel, false, false, ::isAmel)
                }
                first.setLink(secondPos, link)
                second.setLink(firstPos, link)
            }
        }
        return SpellAction.Result(spell, 3 * MediaConstants.CRYSTAL_UNIT, listOf(
            ParticleSpray.burst(Vec3.atCenterOf(firstPos), 5.0, 30),
            ParticleSpray.burst(Vec3.atCenterOf(secondPos), 5.0, 30),
        ))
    }

    private fun valid(first: MediaCondenserEntity, second: MediaCondenserEntity): Boolean =
        if (link) !first.isLinkedTo(second) && first.canLinkTo(second.blockPos) && second.canLinkTo(first.blockPos)
        else first.isLinkedTo(second)

    private fun isAmel(stack: ItemStack) = stack.`is`(Lapisworks.amelTag)
}

internal object CondenserLinks : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val condenser = env.condenser(args.getBlockPos(0, argc), edit = false)
        return listOf(ListIota(condenser.linkPositions().map { Vec3Iota(Vec3.atCenterOf(it)) }))
    }
}

internal fun CastingEnvironment.condenser(pos: BlockPos, edit: Boolean): MediaCondenserEntity {
    assertVecInRange(Vec3.atCenterOf(pos))
    if (edit && !hasEditPermissionsAt(pos)) throw MishapBadBlock.of(pos, "editable_media_condenser")
    return MediaCondenserEntity.loaded(world, pos) ?: throw MishapBadBlock.of(pos, "media_condenser")
}

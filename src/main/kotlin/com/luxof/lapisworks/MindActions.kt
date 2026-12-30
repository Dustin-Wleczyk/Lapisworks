package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.asActionResult
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.getIntBetween
import at.petrak.hexcasting.api.casting.getList
import at.petrak.hexcasting.api.casting.getPattern
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.iota.PatternIota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadBlock
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.api.casting.mishaps.MishapBadEntity
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.casting.mishaps.MishapUnenlightened
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.forge.casting.SpellPermissions
import at.petrak.hexcasting.forge.casting.BrainsweepData
import com.luxof.lapisworks.blocks.SimpleMindEntity
import com.luxof.lapisworks.blocks.LiveJukeboxEntity
import com.luxof.lapisworks.blocks.SimpleImpetusEntity
import com.luxof.lapisworks.interop.hexal.Lapisal
import com.luxof.lapisworks.interop.hierophantics.Chariot
import com.luxof.lapisworks.network.UnflayVillagerPayload
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.TagKey
import net.minecraft.world.item.ItemStack
import net.minecraft.world.entity.npc.villager.Villager
import net.minecraft.world.entity.npc.villager.VillagerProfession
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.Vec3
import net.neoforged.fml.ModList
import net.neoforged.neoforge.network.PacketDistributor
import kotlin.math.floor

internal object CheckMind : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val pos = args.getBlockPos(0, argc)
        env.assertVecInRange(Vec3.atCenterOf(pos))
        val mind = env.simpleMind(pos)
        return (floor(mind.completion * 100.0) / 100.0).asActionResult
    }
}

internal object AbsorbMind : SpellAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRangeForEditing(pos)
        val mind = env.simpleMind(pos)
        val held = env.getHeldItemToOperateOn { HexAPI.instance().findMediaHolder(it)?.canRecharge() == true }
            ?: throw MishapBadOffhandItem.of(null, "rechargeable")
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (env.world.getBlockEntity(pos) !== mind || !env.canEditBlockAt(pos) ||
                    env.primaryStacks.none { it.stack() === held.stack() }) return
                val holder = HexAPI.instance().findMediaHolder(held.stack()) ?: return
                if (!holder.canRecharge()) return
                val media = (MediaConstants.CRYSTAL_UNIT * mind.completion / 100.0).toLong()
                holder.insertMedia(media, false)
                mind.setCompletion(env.world, 0.0)
            }
        }
        return SpellAction.Result(effect, 0L, listOf(ParticleSpray.burst(Vec3.atCenterOf(pos), 2.0, 15)))
    }
}

internal object InfuseMind : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        if (args[0] is EntityIota) return unflayVillager(args, env)
        val target = args.getBlockPos(0, argc)
        val source = args.getBlockPos(1, argc)
        env.assertPosInRangeForEditing(target)
        env.assertPosInRangeForEditing(source)
        val input = env.world.getBlockState(target)
        if (ModList.get().isLoaded("hierophantics") && input.`is`(Chariot.FLAY_BED)) {
            return Chariot.embed(env, target, source)
        }
        val recipe = env.world.recipeAccess().recipeMap().byType(Lapisworks.mindInfusionType.get())
            .firstOrNull { holder -> holder.value().inputs.any { input.`is`(it) } }?.value()
        if (recipe == null) {
            if (ModList.get().isLoaded("hexal") && (input.`is`(Blocks.AIR) || Lapisal.isSlipway(input))) {
                val mind = env.simpleMind(source)
                if (mind.completion < 100.0) throw MishapBadBlock.of(source, "full_simple_mind")
                return if (input.`is`(Blocks.AIR)) Lapisal.makeWisp(target, mind)
                    else Lapisal.openSlipway(env, target, mind)
            }
            throw MishapBadBlock.of(target, "simple_mind_target")
        }
        if (recipe.needsEnlightenment && !env.isEnlightened) throw MishapUnenlightened()
        if (!canPlace(env, target, recipe)) throw MishapBadBlock.of(target, "simple_mind_target")
        val owner = env.castingEntity as? ServerPlayer
        if (recipe.output.value() == Lapisworks.SIMPLE_IMPETUS.get() && owner == null) throw MishapBadCaster()
        val mind = env.simpleMind(source)
        if (mind.completion < 100.0) throw MishapBadBlock.of(source, "full_simple_mind")
        val reagent = recipe.reagents.singleOrNull()
        val vault = Vault(env)
        if (reagent != null && !drain(vault, reagent, true))
            throw MissingReagent(Component.literal(reagent.tag.toString()), reagent.count)
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (env.world.getBlockState(target) != input || env.world.getBlockEntity(source) !== mind ||
                    mind.completion < 100.0 || !env.canEditBlockAt(target) || !env.canEditBlockAt(source) ||
                    !canPlace(env, target, recipe) || (reagent != null && !drain(vault, reagent, true))) return
                if (env.world.setBlock(target, recipe.output.value().withPropertiesOf(input), Block.UPDATE_ALL)) {
                    if (reagent != null) drain(vault, reagent, false)
                    val impetus = env.world.getBlockEntity(target) as? SimpleImpetusEntity
                    if (owner != null && impetus != null) impetus.bind(owner)
                    mind.setCompletion(env.world, 0.0)
                }
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(Vec3.atCenterOf(target), 2.0, 15)))
    }

    private fun canPlace(env: CastingEnvironment, pos: BlockPos, recipe: SimpleMindInfusion) =
        SpellPermissions.isPlacingAllowed(env.world, pos, ItemStack(recipe.output.value()), env.castingEntity as? ServerPlayer)

    private fun drain(vault: Vault, reagent: MindReagent, simulate: Boolean): Boolean {
        val tag = TagKey.create(Registries.ITEM, reagent.tag)
        return vault.drain(reagent.count, simulate, tag == Lapisworks.amelTag) { it.`is`(tag) } == reagent.count
    }

    private fun unflayVillager(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        if (!env.isEnlightened) throw MishapUnenlightened()
        val target = args.getEntity(env.world, 0, argc)
        env.assertEntityInRange(target)
        env.assertPosInRangeForEditing(target.blockPosition())
        val villager = (target as? Villager)?.takeIf { it.isAlive && BrainsweepData.isBrainswept(it) }
            ?: throw MishapBadEntity.of(target, "lapisworks.brainswept_villager")
        val source = args.getBlockPos(1, argc)
        env.assertPosInRangeForEditing(source)
        val mind = env.simpleMind(source)
        if (mind.completion < 100.0) throw MishapBadBlock.of(source, "full_simple_mind")
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                val world = env.world
                if (world.getBlockEntity(source) !== mind || mind.completion < 100.0 || !env.canEditBlockAt(source) ||
                    !villager.isAlive || !env.isEntityInRange(villager) || !env.canEditBlockAt(villager.blockPosition()) ||
                    !BrainsweepData.isBrainswept(villager)) return
                villager.persistentData.remove(BrainsweepData.TAG_BRAINSWEPT)
                villager.villagerXp = 0
                villager.villagerData = villager.villagerData.withType(Lapisworks.JACK)
                    .withLevel(1).withProfession(world.registryAccess(), VillagerProfession.NONE)
                villager.refreshBrain(world)
                mind.setCompletion(world, 0.0)
                PacketDistributor.sendToPlayersTrackingEntity(villager, UnflayVillagerPayload(villager.id))
            }
        }
        return SpellAction.Result(effect, MediaConstants.CRYSTAL_UNIT, listOf(ParticleSpray.burst(villager.position(), 2.0, 15)))
    }

}

internal object TeachSong : SpellAction {
    override val argc = 3

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRangeForEditing(pos)
        val target = env.world.getBlockEntity(pos) as? LiveJukeboxEntity
            ?: throw MishapBadBlock.of(pos, "live_jukebox")
        val notes = args.getList(1, argc).map {
            try {
                listOf(it).getIntBetween(0, 0, 24)
            } catch (_: MishapInvalidIota) {
                throw MishapInvalidIota.of(args[1], 1, "lapisworks.jukebox_notes")
            }
        }
        val rate = args.getIntBetween(2, 0, 20, argc)
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (env.world.getBlockEntity(pos) === target && env.canEditBlockAt(pos)) target.teach(notes, rate)
            }
        }
        return SpellAction.Result(effect, MediaConstants.SHARD_UNIT, listOf(ParticleSpray.burst(Vec3.atCenterOf(pos), 2.0, 15)))
    }
}

internal object TeachImpetus : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val pos = args.getBlockPos(0, argc)
        env.assertPosInRangeForEditing(pos)
        val impetus = env.simpleImpetus(pos)
        val pattern = args.getPattern(1, argc)
        val effect = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                if (env.world.getBlockEntity(pos) === impetus && env.canEditBlockAt(pos)) impetus.teach(pattern)
            }
        }
        return SpellAction.Result(effect, 2 * MediaConstants.DUST_UNIT, listOf(ParticleSpray.burst(Vec3.atCenterOf(pos), 2.0, 15)))
    }
}

internal object ReadSong : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val pos = args.getBlockPos(0, argc)
        env.assertVecInRange(Vec3.atCenterOf(pos))
        val target = env.world.getBlockEntity(pos) as? LiveJukeboxEntity
            ?: throw MishapBadBlock.of(pos, "live_jukebox")
        val notes = ListIota(target.melody.map { DoubleIota(it.toDouble()) })
        return listOf(notes, DoubleIota(target.tempo.toDouble()))
    }
}

internal object AskImpetus : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val pos = args.getBlockPos(0, argc)
        env.assertVecInRange(Vec3.atCenterOf(pos))
        return listOf(env.simpleImpetus(pos).taught?.let(::PatternIota) ?: NullIota())
    }
}

internal object ImpetusNoOp : ConstMediaAction {
    override val argc = 0
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> = emptyList()
}

private fun CastingEnvironment.simpleMind(pos: BlockPos): SimpleMindEntity =
    world.getBlockEntity(pos) as? SimpleMindEntity ?: throw MishapBadBlock.of(pos, "simple_mind")

private fun CastingEnvironment.simpleImpetus(pos: BlockPos): SimpleImpetusEntity =
    world.getBlockEntity(pos) as? SimpleImpetusEntity ?: throw MishapBadBlock.of(pos, "simple_impetus")

package com.luxof.lapisworks

import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.ActionRegistryEntry
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.common.casting.actions.types.OpBlockEquality
import at.petrak.hexcasting.common.lib.HexBlocks
import at.petrak.hexcasting.common.items.ItemStaff
import com.luxof.lapisworks.blocks.TuneableAmethyst
import com.luxof.lapisworks.ritual.ChalkRituals
import com.luxof.lapisworks.ritual.ChangeRitualCaster
import com.luxof.lapisworks.ritual.ReadRitualFrequency
import com.luxof.lapisworks.ritual.TuneRitual
import com.luxof.lapisworks.blocks.Ritus
import com.luxof.lapisworks.blocks.RitusEntity
import com.luxof.lapisworks.blocks.GrandChalkCenter
import com.luxof.lapisworks.blocks.GrandChalkEntity
import com.luxof.lapisworks.blocks.GrandChalkPart
import com.luxof.lapisworks.blocks.ChalkEditMenu
import com.luxof.lapisworks.blocks.ChalkEditPayload
import com.luxof.lapisworks.blocks.ChalkBlock
import com.luxof.lapisworks.blocks.ChalkWithPattern
import com.luxof.lapisworks.blocks.ChalkWithPatternEntity
import com.luxof.lapisworks.items.ChalkItem
import com.luxof.lapisworks.items.AmethystStamp
import com.luxof.lapisworks.blocks.TuneableAmethystEntity
import net.minecraft.world.level.material.MapColor
import com.luxof.lapisworks.blocks.CondenserBase
import com.luxof.lapisworks.blocks.CondenserCharge
import com.luxof.lapisworks.blocks.MediaCondenser
import com.luxof.lapisworks.blocks.MediaCondenserEntity
import com.luxof.lapisworks.blocks.MediaCondenserItem
import com.luxof.lapisworks.blocks.ConjuredColorable
import com.luxof.lapisworks.blocks.EnchantedBrewery
import com.luxof.lapisworks.blocks.EnchantedBreweryEntity
import com.luxof.lapisworks.blocks.EnchantedBreweryMenu
import com.luxof.lapisworks.blocks.JumpSlate
import com.luxof.lapisworks.blocks.LiveJukebox
import com.luxof.lapisworks.blocks.LiveJukeboxEntity
import com.luxof.lapisworks.blocks.SimpleMindBlock
import com.luxof.lapisworks.blocks.SimpleMindEntity
import com.luxof.lapisworks.blocks.SimpleImpetus
import com.luxof.lapisworks.blocks.SimpleImpetusEntity
import com.luxof.lapisworks.items.GeodeDowser
import com.luxof.lapisworks.items.FocusNecklace
import com.luxof.lapisworks.items.Collar
import com.luxof.lapisworks.items.CollarEffects
import com.luxof.lapisworks.interop.hierophantics.Chariot
import com.luxof.lapisworks.interop.hexal.Lapisal
import com.luxof.lapisworks.interop.hexical.Lapixical
import com.luxof.lapisworks.recipes.CollarCombinationRecipe
import com.luxof.lapisworks.items.AmelStaff
import com.luxof.lapisworks.items.AmelDiamondSword
import com.luxof.lapisworks.items.AmelGoldSword
import com.luxof.lapisworks.items.AmelIronSword
import com.luxof.lapisworks.items.WizardDiaries
import com.luxof.lapisworks.network.UnflayVillagerPayload
import com.luxof.lapisworks.network.OpenCastingRing
import com.mojang.serialization.Codec
import net.minecraft.core.component.DataComponentType
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.tags.TagKey
import net.minecraft.world.item.Item
import net.minecraft.world.item.Rarity
import net.minecraft.world.item.enchantment.ItemEnchantments
import net.minecraft.world.item.crafting.RecipeSerializer
import net.minecraft.world.item.crafting.RecipeType
import net.minecraft.world.flag.FeatureFlags
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.entity.ai.village.poi.PoiType
import net.minecraft.world.entity.npc.villager.VillagerType
import net.minecraft.world.level.block.SoundType
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.material.PushReaction
import net.minecraft.world.level.block.entity.BlockEntityType
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModContainer
import net.neoforged.fml.ModList
import net.neoforged.fml.common.Mod
import net.neoforged.fml.config.ModConfig
import net.neoforged.neoforge.common.ModConfigSpec
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.OnDatapackSyncEvent
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

@Mod(Lapisworks.MOD_ID)
class Lapisworks(bus: IEventBus, container: ModContainer) {
    init {
        container.registerConfig(ModConfig.Type.SYNCED, config)
        components.register(bus)
        sounds.register(bus)
        blocks.register(bus)
        blockEntities.register(bus)
        menus.register(bus)
        pointsOfInterest.register(bus)
        villagerTypes.register(bus)
        bus.addListener(UnflayVillagerPayload::register)
        bus.addListener(ChalkEditPayload::register)
        bus.addListener(OpenCastingRing::register)
        OpenCastingRing.registerEquipmentListener()
        items.register(bus)
        recipeTypes.register(bus)
        serializers.register(bus)
        NeoForge.EVENT_BUS.addListener { event: OnDatapackSyncEvent ->
            event.sendRecipes(recipeType.get(), moldingType.get(), mindInfusionType.get())
        }
        actions.register(bus)
        Pull.register(bus)
        GreatBodyEnchantments.register(bus)
        NecklaceActions.register(bus)
        LoopActions.register(bus)
        ShapeActions.register(bus)
        SimpleMindEntity.registerDonorRecovery()
        WizardDiaries.registerGuideProgress()
        EnchantedSentinels.register(bus)
        NeoForge.EVENT_BUS.addListener(ChalkRituals::importOriginalManagers)
        NeoForge.EVENT_BUS.addListener(ChalkRituals::tick)
        NeoForge.EVENT_BUS.addListener(AmelIronSword::onGuardDamage)
        NeoForge.EVENT_BUS.addListener(CollarEffects::hideInvisibilityParticles)
        NeoForge.EVENT_BUS.addListener(CollarEffects::ringBell)
        if (ModList.get().isLoaded("hierophantics")) Chariot.register(bus)
        if (ModList.get().isLoaded("hexal")) Lapisal.register(bus)
        if (ModList.get().isLoaded("hexical")) Lapixical.register(bus)
    }

    companion object {
        const val MOD_ID = "lapisworks"
        private const val IMBUEMENT = "amel_imbuement"

        internal fun id(path: String) = Identifier.fromNamespaceAndPath(MOD_ID, path)

        private val builder = ModConfigSpec.Builder()
        internal val imbueUsesShards = builder.define(
            "allow_reclaim_amethyst_but_imbue_lapis_takes_items_instead_of_raw_media", true)
        internal val overenchantMultiplier = builder.defineInRange("overenchantMultiplier", 3, 0, 255)
        internal val overenchantLimits = builder.defineListAllowEmpty(
            "overenchantLimits", AmelEnchantedBooks.defaultLimits, { "minecraft:mending=1" },
            { it is String && AmelEnchantedBooks.parseLimit(it) != null }
        )
        internal val maxFusedAmalgamations = builder.defineInRange("max_fused_amalgamations", 4, 0, Int.MAX_VALUE)
        @JvmField val MAX_SIMPLE_AMALGAM_RANGE = builder.defineInRange("max_simple_amalgam_range", 48.0, 0.0, Double.MAX_VALUE)
        @JvmField val MAX_COMPLEX_AMALGAM_RANGE = builder.defineInRange("max_complex_amalgam_range", 96.0, 0.0, Double.MAX_VALUE)
        @JvmField val SIMPLE_AMALGAM_ERR_MULTIPLIER = builder.defineInRange("simple_amalgam_err_multiplier", 0.125, 0.0, Double.MAX_VALUE)
        @JvmField val COMPLEX_AMALGAM_ERR_MULTIPLIER = builder.defineInRange("complex_amalgam_err_multiplier", 0.25, 0.0, Double.MAX_VALUE)
        private val config = builder.build()

        private val actions = DeferredRegister.create(HexRegistries.ACTION, MOD_ID)
        private val blocks = DeferredRegister.createBlocks(MOD_ID)
        private val blockEntities = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID)
        private val menus = DeferredRegister.create(Registries.MENU, MOD_ID)
        private val pointsOfInterest = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, MOD_ID)
        private val villagerTypes = DeferredRegister.create(Registries.VILLAGER_TYPE, MOD_ID)
        private val items = DeferredRegister.createItems(MOD_ID)
        private val components = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MOD_ID)
        private val sounds = DeferredRegister.create(Registries.SOUND_EVENT, MOD_ID)
        private val recipeTypes = DeferredRegister.create(Registries.RECIPE_TYPE, MOD_ID)
        private val serializers = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MOD_ID)

        internal val amelTag = TagKey.create(Registries.ITEM, id("amel"))
        @JvmStatic fun getAmelItemTag() = amelTag
        @JvmField val AMEL_IRON_SWORD = items.registerItem("amel_constructs/iron_sword", ::AmelIronSword)
        @JvmField val AMEL_GOLD_SWORD = items.registerItem("amel_constructs/gold_sword", ::AmelGoldSword)
        @JvmField val AMEL_DIAMOND_SWORD = items.registerItem("amel_constructs/diamond_sword", ::AmelDiamondSword)
        @JvmField val TOTEM_NECKLACE = items.registerItem("totem_necklace") { props -> Item(props.durability(3)) }
        @JvmField val FOCUS_NECKLACE = items.registerItem("amel_constructs/focus_necklace/1", ::FocusNecklace)
        @JvmField val FOCUS_AMULET = items.registerItem("amel_constructs/focus_necklace/2", ::FocusNecklace)
        @JvmField val COLLAR = items.registerItem("collar", ::Collar)
        @JvmField val COLLAR_BELL_SOUND = sounds.register("collar_bell", Supplier {
            SoundEvent.createVariableRangeEvent(id("collar_bell"))
        })
        @JvmField val COLLAR_ADDITIONS = components.register("collar_additions", Supplier {
            DataComponentType.builder<List<Identifier>>().persistent(Identifier.CODEC.listOf())
                .networkSynchronized(Identifier.STREAM_CODEC.apply(ByteBufCodecs.list())).build()
        })
        @JvmField val COLLAR_COMBINATION = serializers.register("collar_combination", Supplier {
            CollarCombinationRecipe.SERIALIZER
        })
        @JvmField val SUPER_ENCHANTED_BOOK = items.registerItem("super_enchbook", ::Item) { props ->
            props.stacksTo(1).component(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY)
                .rarity(Rarity.UNCOMMON)
        }
        @JvmField val JACK = villagerTypes.register("jack", Supplier { VillagerType() })
        @JvmField val MIND = blocks.registerBlock("mind", ::SimpleMindBlock, Supplier {
            BlockBehaviour.Properties.of().sound(SoundType.DEEPSLATE_TILES).instabreak().noOcclusion()
        })
        @JvmField val MIND_ITEM = items.registerSimpleBlockItem(MIND)
        @JvmField val MIND_ENTITY = blockEntities.register("mind", Supplier {
            BlockEntityType(::SimpleMindEntity, MIND.get())
        })
        @JvmField val CHALK = blocks.registerBlock("chalk", ::ChalkBlock, Supplier {
            BlockBehaviour.Properties.of().instabreak().noCollision().noOcclusion().noLootTable()
                .mapColor(MapColor.COLOR_PINK).pushReaction(PushReaction.POPPED).sound(SoundType.SAND)
        })
        @JvmField val CHALK_ITEM = items.registerItem("chalk") { ChalkItem(CHALK.get(), it.durability(1024)) }
        @JvmField val PATTERNED_CHALK = blocks.registerBlock("chalk_with_pattern", ::ChalkWithPattern, Supplier {
            BlockBehaviour.Properties.ofFullCopy(CHALK.get())
        })
        @JvmField val CHALK_MENU = menus.register("chalk_with_pattern", Supplier {
            IMenuTypeExtension.create(::ChalkEditMenu)
        })
        @JvmField val PATTERNED_CHALK_ENTITY = blockEntities.register("chalk_with_pattern", Supplier {
            BlockEntityType(::ChalkWithPatternEntity, PATTERNED_CHALK.get())
        })
        @JvmField val AMETHYST_STAMP = items.registerItem("amethyst_stamp") { AmethystStamp(it.stacksTo(1)) }
        @JvmField val GRAND_CHALK_PART = blocks.registerBlock("big_chalk/part", { GrandChalkPart(it) }, Supplier {
            BlockBehaviour.Properties.ofFullCopy(CHALK.get())
        })
        @JvmField val GRAND_CHALK_CENTER = blocks.registerBlock("big_chalk/center", ::GrandChalkCenter, Supplier {
            BlockBehaviour.Properties.ofFullCopy(CHALK.get())
        })
        @JvmField val GRAND_CHALK_ENTITY = blockEntities.register("big_chalk/center", Supplier {
            BlockEntityType(::GrandChalkEntity, GRAND_CHALK_CENTER.get())
        })
        @JvmField val RITUS = blocks.registerBlock("ritus", ::Ritus, Supplier {
            BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_TILES).strength(2f, 4f).mapColor(MapColor.COLOR_PURPLE)
        })
        @JvmField val RITUS_ITEM = items.registerSimpleBlockItem(RITUS)
        @JvmField val RITUS_ENTITY = blockEntities.register("ritus", Supplier {
            BlockEntityType(::RitusEntity, RITUS.get())
        })
        @JvmField val TUNEABLE_AMETHYST = blocks.registerBlock("tuneable_amethyst", ::TuneableAmethyst, Supplier {
            BlockBehaviour.Properties.of().noOcclusion().strength(1.5f).mapColor(MapColor.COLOR_PINK)
                .pushReaction(PushReaction.POPPED).sound(SoundType.AMETHYST_CLUSTER)
        })
        @JvmField val TUNEABLE_ITEM = items.registerSimpleBlockItem(TUNEABLE_AMETHYST)
        @JvmField val TUNEABLE_POI = pointsOfInterest.register("tuneable_amethyst", Supplier {
            PoiType(TUNEABLE_AMETHYST.get().stateDefinition.possibleStates.toSet(), 0, 1)
        })
        @JvmField val TUNEABLE_ENTITY = blockEntities.register("tuneable_amethyst", Supplier {
            BlockEntityType(::TuneableAmethystEntity, TUNEABLE_AMETHYST.get())
        })
        @JvmField val CONDENSER_BASE = blocks.registerBlock("uncrafted_condenser", ::CondenserBase, Supplier {
            BlockBehaviour.Properties.ofFullCopy(HexBlocks.SLATE_BLOCK.get()).noOcclusion()
        })
        @JvmField val CONDENSER_BASE_ITEM = items.registerSimpleBlockItem(CONDENSER_BASE)
        @JvmField val MEDIA_CONDENSER = blocks.registerBlock("media_condenser_unit", ::MediaCondenser, Supplier {
            BlockBehaviour.Properties.ofFullCopy(HexBlocks.SLATE_BLOCK.get()).noOcclusion().noLootTable()
                .pushReaction(PushReaction.IMMOVEABLE)
        })
        @JvmField val MEDIA_CONDENSER_ITEM = items.registerItem("media_condenser_unit") {
            MediaCondenserItem(MEDIA_CONDENSER.get(), it.stacksTo(1))
        }
        internal val mediaCondenserEntity = blockEntities.register("media_condenser_unit", Supplier {
            BlockEntityType(::MediaCondenserEntity, MEDIA_CONDENSER.get())
        })
        @JvmField val CONDENSER_CHARGE = components.register("condenser_charge", Supplier {
            DataComponentType.builder<CondenserCharge>().persistent(CondenserCharge.CODEC)
                .networkSynchronized(CondenserCharge.STREAM).build()
        })
        @JvmField val LIVE_JUKEBOX = blocks.registerBlock("amel_constructs/live_jukebox", ::LiveJukebox, Supplier {
            BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(2.0f, 6.0f).requiresCorrectToolForDrops()
        })
        @JvmField val LIVE_JUKEBOX_ITEM = items.registerSimpleBlockItem(LIVE_JUKEBOX)
        internal val liveJukeboxEntity = blockEntities.register("amel_constructs/live_jukebox", Supplier {
            BlockEntityType(::LiveJukeboxEntity, LIVE_JUKEBOX.get())
        })
        private const val BREWERY_ID = "amel_constructs/enchbrewer"
        @JvmField val ENCHANTED_BREWERY = blocks.registerBlock(BREWERY_ID, ::EnchantedBrewery, Supplier {
            BlockBehaviour.Properties.ofFullCopy(Blocks.BREWING_STAND).strength(0.5f).noOcclusion()
                .requiresCorrectToolForDrops().lightLevel { 1 }
        })
        @JvmField val ENCHANTED_BREWERY_ITEM = items.registerSimpleBlockItem(ENCHANTED_BREWERY)
        @JvmField val ENCHANTED_BREWERY_ENTITY = blockEntities.register(BREWERY_ID, Supplier {
            BlockEntityType(::EnchantedBreweryEntity, ENCHANTED_BREWERY.get())
        })
        @JvmField val ENCHANTED_BREWERY_MENU = menus.register("ench_brewer", Supplier {
            MenuType(::EnchantedBreweryMenu, FeatureFlags.DEFAULT_FLAGS)
        })
        @JvmField val SIMPLE_IMPETUS = blocks.registerBlock("amel_constructs/simple_impetus", ::SimpleImpetus, Supplier {
            BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_TILES).strength(4.0f, 4.0f).pushReaction(PushReaction.IMMOVEABLE)
                .lightLevel { if (it.getValue(at.petrak.hexcasting.api.block.circle.BlockCircleComponent.ENERGIZED)) 15 else 0 }
        })
        @JvmField val SIMPLE_IMPETUS_ITEM = items.registerSimpleBlockItem(SIMPLE_IMPETUS)
        internal val simpleImpetusEntity = blockEntities.register("amel_constructs/simple_impetus", Supplier {
            BlockEntityType(::SimpleImpetusEntity, SIMPLE_IMPETUS.get())
        })
        internal val simpleImpetusPoi = pointsOfInterest.register("simple_impetus_poi", Supplier {
            PoiType(SIMPLE_IMPETUS.get().stateDefinition.possibleStates.toSet(), 1, 1)
        })
        @JvmField val CONJURED_COLOR = blocks.registerBlock("conjureable", ::ConjuredColorable, Supplier {
            BlockBehaviour.Properties.of().sound(SoundType.AMETHYST).lightLevel { 2 }.instabreak().noLootTable()
                .isValidSpawn { _, _, _, _ -> false }.isSuffocating { _, _, _ -> false }
                .isViewBlocking { _, _, _, _ -> true }
        })
        private fun registerJumpSlate(variant: String, rebound: Boolean = false) =
            blocks.registerBlock("amel_constructs/jumpslate/$variant", { JumpSlate(it, rebound) }, Supplier {
                BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_TILES).strength(4f, 4f)
            })
        @JvmField val JUMP_SLATE = items.registerSimpleBlockItem(registerJumpSlate("am1"))
        @JvmField val REBOUND_SLATE = items.registerSimpleBlockItem(registerJumpSlate("rebound_1", true))
        @JvmField val REBOUND_SLATE_ALT = items.registerSimpleBlockItem(registerJumpSlate("rebound_2", true))
        init {
            for (variant in listOf("am2", "ameth", "lapis")) items.registerSimpleBlockItem(registerJumpSlate(variant))
        }
        @JvmField val AMEL = items.registerSimpleItem("amel")
        @JvmField val AMEL2 = items.registerSimpleItem("amel2")
        @JvmField val AMEL3 = items.registerSimpleItem("amel3")
        @JvmField val AMEL4 = items.registerSimpleItem("amel4")
        @JvmField val WIZARD_DIARIES = items.registerItem("wizard_diaries") { WizardDiaries(it.stacksTo(1)) }
        @JvmField val AMEL_JAR = items.registerItem("amel_jar") { AmelJar(it.stacksTo(1)) }
        @JvmField val ENERGY_CONTAINER = items.registerItem("energy_container") {
            AmelJar(it.stacksTo(1), AmelJar.ENERGY_CONTAINER_CAPACITY)
        }
        @JvmField val GEODE_DOWSER = items.registerItem("amel_constructs/geode_dowser") { GeodeDowser(it.stacksTo(1)) }
        @JvmField val AMEL_STAFF = items.registerItem("staves/amel_staff") { AmelStaff(it, false) }
        @JvmField val AMEL_RING = items.registerItem("staves/amel_ring") { ItemStaff(it.stacksTo(1)) }
        @JvmField val AMEL_RING_ALT = items.registerItem("staves/amel_ring2") { ItemStaff(it.stacksTo(1)) }
        private val staffWoods = listOf("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "crimson",
            "warped", "mangrove", "cherry", "bamboo", "edified", "mindsplice")
        init {
            for (wood in staffWoods) items.registerItem("staves/incomplete/$wood") { AmelStaff(it, true) }
        }
        @JvmField val INFUSED_AMEL = components.register("infused_amel") { ->
            DataComponentType.builder<Int>().persistent(Codec.intRange(0, Int.MAX_VALUE))
                .networkSynchronized(ByteBufCodecs.VAR_INT).build()
        }
        @JvmField val AMEL_AMOUNT = components.register("amel_amount") { ->
            DataComponentType.builder<Int>().persistent(Codec.intRange(0, AmelJar.ENERGY_CONTAINER_CAPACITY))
                .networkSynchronized(ByteBufCodecs.VAR_INT).build()
        }

        internal val recipeType = recipeTypes.register(IMBUEMENT) { ->
            RecipeType.simple<ImbuementRecipe>(id(IMBUEMENT))
        }
        internal val serializer = serializers.register(IMBUEMENT) { ->
            RecipeSerializer(ImbuementRecipe.CODEC, ImbuementRecipe.STREAM_CODEC)
        }

        internal val moldingType = recipeTypes.register("mold_amel") { ->
            RecipeType.simple<AmelMolding>(id("mold_amel"))
        }
        internal val moldingSerializer = serializers.register("mold_amel") { ->
            RecipeSerializer(AmelMolding.CODEC, AmelMolding.STREAM_CODEC)
        }

        internal val mindInfusionType = recipeTypes.register("simple_mind_infusion") { ->
            RecipeType.simple<SimpleMindInfusion>(id("simple_mind_infusion"))
        }
        internal val mindInfusionSerializer = serializers.register("simple_mind_infusion") { ->
            RecipeSerializer(SimpleMindInfusion.CODEC, SimpleMindInfusion.STREAM_CODEC)
        }

        init {
            actions.register("check_mind") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aawqqwqqq", HexDir.WEST), CheckMind)
            }
            actions.register("absorb_mind") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aawqqwqqqaede", HexDir.WEST), AbsorbMind)
            }
            actions.register("teach_song") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aawwawqwwdd", HexDir.WEST), TeachSong)
            }
            actions.register("song_purification") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aqawwd", HexDir.WEST), ReadSong)
            }
            actions.register("thought_sieve") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qadaadadqaqdadqaq", HexDir.WEST), ThoughtSieve)
            }
            actions.register("fireyfists") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wwewdawdewqewedadad", HexDir.EAST),
                    GreatBodyEnchantment(GreatBodyEnchant.FIERY_FISTS))
            }
            actions.register("lightningbending") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wewdawdewqewdqqeedqe", HexDir.EAST),
                    GreatBodyEnchantment(GreatBodyEnchant.LIGHTNING))
            }
            actions.register("falldmgres") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqwwqqqadwewdeq", HexDir.SOUTH_WEST),
                    GreatBodyEnchantment(GreatBodyEnchant.FALL))
            }
            actions.register("longbreath") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wewdwewewewewdwew", HexDir.SOUTH_EAST),
                    GreatBodyEnchantment(GreatBodyEnchant.LONG_BREATH))
            }
            actions.register("fireresist") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wwqwqwadwawdawqwaeqqaqqe", HexDir.EAST),
                    GreatBodyEnchantment(GreatBodyEnchant.FIRE_RESISTANCE))
            }
            actions.register("checkenchant") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aqawwqqwqqw", HexDir.SOUTH_EAST), InspectGreatBodyEnchantment)
            }
            actions.register("disenchant") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wedewqawwqqwqqw", HexDir.SOUTH_EAST), RemoveGreatBodyEnchantment)
            }
            actions.register("get_datum") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("ewe", HexDir.NORTH_EAST), ThothManipulations.GET_DATUM)
            }
            actions.register("set_datum") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qwq", HexDir.SOUTH_EAST), ThothManipulations.SET_DATUM)
            }
            actions.register("get_thoth_hex") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("eeaee", HexDir.NORTH_EAST), ThothManipulations.GET_CODE)
            }
            actions.register("set_thoth_hex") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqdqq", HexDir.SOUTH_EAST), ThothManipulations.SET_CODE)
            }
            actions.register("moar_health") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wqadaqwwawwwqwwawdwawwqwwwwa", HexDir.NORTH_EAST),
                    EnchantBody(BodilyEnhancement.HEART))
            }
            actions.register("moar_attack") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qaqwweaeaqwww", HexDir.EAST),
                    EnchantBody(BodilyEnhancement.ATTACK))
            }
            actions.register("moar_speed") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("ddqwaqeqa", HexDir.WEST),
                    EnchantBody(BodilyEnhancement.FEET))
            }
            actions.register("gib_reach") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("edewwqewdwwewdaw", HexDir.SOUTH_WEST), EnchantArms)
            }
            actions.register("check_attr") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wwwaqeeqawww", HexDir.NORTH_EAST), ReadBodilyEnhancement)
            }
            actions.register("stop_be_me") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("adaqqqwqqq", HexDir.EAST), ChangeRitualCaster(false))
            }
            actions.register("be_me") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqqqqwqqq", HexDir.EAST), ChangeRitualCaster(true))
            }
            actions.register("get_ritual_tuning") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wawqwawawweaqaaweaqaaweqqqqqa", HexDir.EAST), ReadRitualFrequency)
            }
            actions.register("tune_ritual") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wdwewdwdwwqdeddwqdeddwqeeeeewdqdqdqdqdqde", HexDir.NORTH_WEST), TuneRitual)
            }
            actions.register("get_amethyst_tuning") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("edewwqdqawwwaqewddwaqqwdqqwqqwqq", HexDir.NORTH_WEST), GetAmethystTuning)
            }
            actions.register("tune_amethyst") { ->
                ActionRegistryEntry(HexPattern.fromAngleString(
                    "ewwwwqdqwawwwwwwawqeadwwdwdwwdaawwqqwwewqwqqwqwwwddwqwe", HexDir.SOUTH_EAST), TuneAmethyst)
            }
            actions.register("deposit") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qaqqdwdwd", HexDir.NORTH_EAST), CondenserTransfer(true))
            }
            actions.register("withdraw") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qaqwwdwdw", HexDir.NORTH_EAST), CondenserTransfer(false))
            }
            actions.register("get_mdia") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wddwqwddweqeee", HexDir.NORTH_WEST), ReadCondenserMedia)
            }
            actions.register("phiangle") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wadqaqdawewadqaqdaw", HexDir.NORTH_EAST), LinkCondensers(true))
            }
            actions.register("dephiangle") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wwqaqwwdwawwedeww", HexDir.SOUTH_WEST), LinkCondensers(false))
            }
            actions.register("get_linkable_links") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qaqdaweqaqewaqwawaw", HexDir.NORTH_EAST), CondenserLinks)
            }
            actions.register("banish_my_enchsent") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wdwewdwdwqwawwwawewawwwaw", HexDir.NORTH_EAST), BanishMyEnchantedSentinel)
            }
            actions.register("banish_other_enchsent") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("eeeeedwqwawwwawewawwwaw", HexDir.NORTH_EAST), BanishEnchantedSentinels)
            }
            actions.register("find_my_enchsent") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wdwwwdwqwdwwwdweeqqqq", HexDir.NORTH_WEST), FindEnchantedSentinel)
            }
            actions.register("teach_simp") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("deaqqeawqqwwqqq", HexDir.SOUTH_EAST), TeachImpetus)
            }
            actions.register("ask_simp") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("eeeqwdeaqqeawqqwwqqq", HexDir.NORTH_EAST), AskImpetus)
            }
            actions.register("archon_of_meaninglessness") { ->
                ActionRegistryEntry(HexPattern.fromAngleString(
                    "eedqaqddadwddwaeaeadaeqaddwedwqdadedaqqwwqqewwwaeaedqqwwwqwawaedwqqdwwaqweeeqeeewawdwqe",
                    HexDir.WEST), ImpetusNoOp)
            }
            for ((family, action) in listOf(DiaryDrawings.INFUSION to InfuseMind,
                DiaryDrawings.HASTEN_NATURE to HastenNature, DiaryDrawings.QUENCHED_INDIGO to QuenchedIndigo,
                DiaryDrawings.ENCHANTED_SENTINEL to CreateEnchantedSentinel)) {
                for ((index, drawing) in family.drawings.withIndex()) {
                    actions.register("${family.actionPrefix}$index") { -> ActionRegistryEntry(drawing, action) }
                }
            }
            actions.register("swap_amel") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wqwawwqwaqeq", HexDir.EAST), MoldAmel)
            }
            actions.register("imbue_lap") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qadwawdaqqeae", HexDir.NORTH_EAST), ImbueLapis)
            }
            actions.register("reclaim_ameth") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("awwqqqwwa", HexDir.SOUTH_EAST), ReclaimAmethyst)
            }
            actions.register("imbue_amel") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wqwwawwqwwaqwewaawewa", HexDir.NORTH_EAST), ImbueAmel)
            }
            actions.register("disimbue_amel") { ->
                ActionRegistryEntry(
                    HexPattern.fromAngleString("wwaqqddqqawwewwaqqddqqaww", HexDir.SOUTH_WEST), DisenchantImbued)
            }
            actions.register("hadamard") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("awddwde", HexDir.WEST), Hadamard)
            }
            actions.register("robbie_exalt") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qaeaqaweaqa", HexDir.NORTH_WEST), InsertIota)
            }
            actions.register("thewhattropy") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("eqqqq", HexDir.NORTH_WEST), ChooseIota)
            }
            actions.register("min") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("waqqwqddqwqqaw", HexDir.WEST), MinMax(true))
            }
            actions.register("max") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wdeeweaaeweedw", HexDir.WEST), MinMax(false))
            }
            actions.register("empty_prfn") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qwawqwaqwweqqqq", HexDir.NORTH_WEST), EmptyPurification)
            }
            actions.register("empty_dstl") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("dwewdwedwwwadwewdwedw", HexDir.NORTH_WEST), EmptyDistillation)
            }
            actions.register("visible_dstl") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("edeewadwewdwe", HexDir.SOUTH_EAST), VisibleDistillation)
            }
            actions.register("equiv_block") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqqqqeqeeeee", HexDir.NORTH_WEST), OpBlockEquality(false))
            }
            actions.register("equal_block") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qwawqwadadwewdwe", HexDir.NORTH_WEST), OpBlockEquality(true))
            }
            actions.register("is_conjureable") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqaaeqqqq", HexDir.NORTH_EAST), IsConjureable)
            }
            actions.register("read_spechand") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aqqqqa", HexDir.EAST), ReadSpecificHand)
            }
            actions.register("readable_spechand") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqqqadww", HexDir.NORTH_WEST), CheckSpecificHand(false))
            }
            actions.register("write_spechand") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("deeeed", HexDir.EAST), WriteSpecificHand)
            }
            actions.register("writable_spechand") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("eeeedaww", HexDir.SOUTH_WEST), CheckSpecificHand(true))
            }
            actions.register("conjure_color") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqaa", HexDir.NORTH_EAST), ConjureColor)
            }
            actions.register("erase_color") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("qqqaq", HexDir.NORTH_EAST), EraseColor)
            }
            actions.register("pull") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("awwqqqwwaqww", HexDir.NORTH_WEST), Pull)
            }
            actions.register("for_n_in_range") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("aqadadad", HexDir.NORTH_WEST), LoopActions.Range)
            }
            actions.register("execute_many_times") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("dedadada", HexDir.SOUTH_WEST), LoopActions.Repeat)
            }
            actions.register("the_cooler_halt") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wawqwdwewew", HexDir.SOUTH_WEST), LoopActions.Halt)
            }
            actions.register("cubic_exalt") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wqwawqwqqwqwq", HexDir.NORTH_WEST), ShapeActions.Cuboid)
            }
            actions.register("spherical_dstl") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wqwqwqwqwqwaeaqaaeaqaa", HexDir.NORTH_WEST), ShapeActions.Sphere(true))
            }
            actions.register("spherical_dstl_filled") { ->
                ActionRegistryEntry(HexPattern.fromAngleString("wqwqwqwqwqwaewawqwawaww", HexDir.NORTH_WEST), ShapeActions.Sphere(false))
            }







        }
    }
}

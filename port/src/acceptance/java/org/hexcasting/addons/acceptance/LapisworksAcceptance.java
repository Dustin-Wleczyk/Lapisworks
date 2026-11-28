package org.hexcasting.addons.acceptance;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.api.HexRegistries;
import at.petrak.hexcasting.api.casting.ActionRegistryEntry;
import at.petrak.hexcasting.api.casting.eval.env.StaffCastEnv;
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage;
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM;
import at.petrak.hexcasting.api.casting.iota.DoubleIota;
import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.casting.iota.PatternIota;
import at.petrak.hexcasting.api.casting.math.HexDir;
import at.petrak.hexcasting.api.casting.math.HexPattern;
import at.petrak.hexcasting.api.misc.MediaConstants;
import at.petrak.hexcasting.api.utils.TreeList;
import at.petrak.hexcasting.common.items.magic.ItemMediaHolder;
import at.petrak.hexcasting.common.lib.HexItems;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.items.GeodeDowser;
import com.klikli_dev.modonomicon.data.BookDataManager;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod("lapisworks_acceptance")
public final class LapisworksAcceptance {
    private static final Logger LOG = LoggerFactory.getLogger(LapisworksAcceptance.class);
    private static final BlockPos STORAGE = new BlockPos(6, 82, 6);
    private static final long FUND = 30_000_000;
    private static final boolean DOWSER = Boolean.getBoolean("lapisworks.dowser");
    private static final boolean IMBUEMENT_GUIDES = Boolean.getBoolean("lapisworks.imbuement_guides");
    private static final boolean DISENCHANT = Boolean.getBoolean("lapisworks.disenchant");
    private static final BlockPos SEARCH = new BlockPos(3, 140, 6);
    private ServerPlayer player;

    public LapisworksAcceptance() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var level = event.getServer().overworld();
            level.setChunkForced(0, 0, true);
            level.getChunk(0, 0);
            if (DOWSER) {
                level.setChunkForced(-1, 0, true);
                level.getChunk(-1, 0);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (event.getServer().getTickCount() != (DOWSER ? 65 : 25)) return;
            try {
                run(event.getServer().overworld());
            } catch (Throwable failure) {
                LOG.error("LAPISWORKS ACCEPTANCE FAIL", failure);
            } finally {
                event.getServer().halt(false);
            }
        });
    }

    private static void check(boolean success, String reason) {
        if (!success) throw new AssertionError(reason);
    }

    @SuppressWarnings("unchecked")
    private boolean cast(String action, Iota... args) {
        var registry = (Registry<ActionRegistryEntry>) BuiltInRegistries.REGISTRY.getValue(HexRegistries.ACTION.identifier());
        var entry = registry.getValue(Identifier.parse("lapisworks:" + action));
        var image = new CastingImage(TreeList.from(List.of(args)), 0, TreeList.empty(), false, false, 0, Map.of());
        var vm = new CastingVM(image, new StaffCastEnv(player, InteractionHand.MAIN_HAND));
        return vm.queueExecuteAndWrapIota(new PatternIota(entry.prototype()), player.level()).getResolutionType().getSuccess();
    }

    private long media() {
        return HexAPI.instance().findMediaHolder(player.getInventory().getItem(10)).withdrawMedia(-1, true);
    }

    private static int stored(ItemStack jar) {
        return jar.getOrDefault(Lapisworks.AMEL_AMOUNT.get(), 0);
    }

    private void offhand(ItemStack item) {
        player.setItemInHand(InteractionHand.OFF_HAND, item);
    }

    private void run(ServerLevel world) throws Exception {
        var dir = FMLPaths.GAMEDIR.get();
        boolean restoring = Files.exists(dir.resolve("captured.txt"));
        player = new ServerPlayer(world.getServer(), world, new GameProfile(new UUID(491, 918), "LapisProbe"),
                ClientInformation.createDefault());
        player.connection = FakePlayerFactory.getMinecraft(world).connection;
        player.connection.markClientLoaded();
        player.setNoGravity(true);
        player.setPos(5.5, 82, 6.5);
        world.addNewPlayer(player);
        player.getInventory().setItem(10, ItemMediaHolder.withMedia(new ItemStack(HexItems.BATTERY.get()), FUND, FUND));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HexItems.STAFF_OAK.get()));
        if (restoring) restore(world);
        else {
            capture(world);
            Files.writeString(dir.resolve("captured.txt"), "real bottle imbuement and loaded Amel Jar");
        }
        if (DOWSER) testDowser(world, restoring);
        if (IMBUEMENT_GUIDES) verifyImbuementGuides(world);
        if (DISENCHANT) testDisenchant(world, restoring);
        Files.writeString(dir.resolve("acceptance-result.txt"), "PASS " + Files.readString(dir.resolve("expected-token.txt")));
        LOG.info(restoring ? "LAPISWORKS RESTART PASS" : "LAPISWORKS CAPTURE PASS");
    }

    private void capture(ServerLevel world) {
        var inventory = player.getInventory();
        var lapis = new ItemStack(Items.LAPIS_LAZULI, 12);
        offhand(lapis);
        check(!cast("imbue_lap") && player.getOffhandItem().is(Items.LAPIS_LAZULI) && lapis.getCount() == 12,
                "missing shard denial leaves all lapis in place");

        inventory.setItem(11, new ItemStack(Items.AMETHYST_SHARD, 13));
        check(!cast("imbue_lap") && inventory.getItem(11).getCount() == 13 && lapis.getCount() == 12,
                "preflight and payment both use the original hands and hotbar for shard items");
        inventory.setItem(1, inventory.removeItem(11, 13));
        long before = media();
        check(cast("imbue_lap") && player.getOffhandItem().is(Lapisworks.AMEL.get())
                && player.getOffhandItem().getCount() == 12 && inventory.getItem(1).getCount() == 1
                && media() == before - 12 * MediaConstants.SHARD_UNIT, "native cast converts twelve lapis and charges the actual shard stacks and media");

        var amel = player.getOffhandItem();
        inventory.setItem(12, amel);
        var bottle = new ItemStack(Items.GLASS_BOTTLE);
        offhand(bottle);
        check(!cast("imbue_amel", new DoubleIota(5)) && bottle.getCount() == 1 && amel.getCount() == 12,
                "bottle recipe declines Amel outside hands and hotbar");
        inventory.setItem(12, ItemStack.EMPTY);
        inventory.setItem(1, amel);
        before = media();
        check(cast("imbue_amel", new DoubleIota(5)) && player.getOffhandItem().is(Lapisworks.AMEL_JAR.get())
                && amel.getCount() == 7 && media() == before - 10 * MediaConstants.DUST_UNIT,
                "spell matches the native recipe, consumes five hotbar Amel and places the single jar in hand");

        var jar = player.getOffhandItem();
        var staff = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, jar);
        inventory.setItem(1, ItemStack.EMPTY);
        offhand(amel);
        check(jar.use(world, player, InteractionHand.MAIN_HAND).consumesAction()
                && player.getOffhandItem().isEmpty() && stored(jar) == 7,
                "native jar interaction deposits actual offhand Amel");
        player.setShiftKeyDown(true);
        check(jar.use(world, player, InteractionHand.MAIN_HAND).consumesAction()
                && player.getOffhandItem().is(Lapisworks.AMEL.get()) && player.getOffhandItem().getCount() == 7
                && stored(jar) == 0, "sneaking interaction withdraws the original Amel stack");
        player.setShiftKeyDown(false);
        check(jar.use(world, player, InteractionHand.MAIN_HAND).consumesAction(), "deposit again to fund another actual recipe");

        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        inventory.setItem(1, jar);
        offhand(new ItemStack(Items.GLASS_BOTTLE, 2));
        before = media();
        check(cast("imbue_amel", new DoubleIota(5)) && stored(jar) == 2 && player.getOffhandItem().is(Items.GLASS_BOTTLE)
                && player.getOffhandItem().getCount() == 1 && media() == before - 10 * MediaConstants.DUST_UNIT,
                "hotbar jar funds the recipe and the unmatched bottle stays in hand");
        var result = world.getEntitiesOfClass(ItemEntity.class, new AABB(STORAGE).inflate(6),
                item -> item.getItem().is(Lapisworks.AMEL_JAR.get()));
        check(result.size() == 1 && result.getFirst().getItem().getCount() == 1,
                "the extra distinct jar is dropped exactly once");

        world.setBlockAndUpdate(STORAGE, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) world.getBlockEntity(STORAGE);
        chest.setItem(0, jar.copy());
        chest.setItem(1, result.getFirst().getItem().copy());
    }

    private void restore(ServerLevel world) {
        var chest = (ChestBlockEntity) world.getBlockEntity(STORAGE);
        var jar = chest.getItem(0).copy();
        check(jar.is(Lapisworks.AMEL_JAR.get()) && stored(jar) == 2
                && chest.getItem(1).is(Lapisworks.AMEL_JAR.get()) && stored(chest.getItem(1)) == 0,
                "exact loaded and empty native jars survive disk serialization");
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
        try {
            ItemStack.STREAM_CODEC.encode(bytes, jar);
            check(stored(ItemStack.STREAM_CODEC.decode(bytes)) == 2, "native stack stream retains the jar count");
        } finally {
            bytes.release();
        }
        player.getInventory().setItem(1, jar);
        var loose = new ItemStack(Lapisworks.AMEL2.get(), 4);
        player.getInventory().setItem(2, loose);
        offhand(new ItemStack(Items.GLASS_BOTTLE));
        long before = media();
        check(cast("imbue_amel", new DoubleIota(5)) && player.getOffhandItem().is(Lapisworks.AMEL_JAR.get())
                && stored(jar) == 0 && loose.getCount() == 1 && media() == before - 10 * MediaConstants.DUST_UNIT,
                "restored native jar and a distinct tagged variant fund exact ordered deductions");
    }

    private void testDowser(ServerLevel world, boolean restoring) {
        var bookManager = BookDataManager.get();
        bookManager.tryBuildBooks(world);
        var book = bookManager.getBook(Identifier.parse("hexcasting:thehexbook"));
        var entry = book.getEntry(Identifier.parse("hexcasting:lapisworks/imbuement/lapisworks_imbuement/geode_dowser"));
        check(!book.hasBuildFailed() && entry != null && entry.getPages().size() == 2
                && world.getServer().getAdvancements().get(Identifier.parse("lapisworks:got_lapis")) != null,
                "the native Geode Dowser guide and its original advancement load");
        var chest = (ChestBlockEntity) world.getBlockEntity(STORAGE);
        var inventory = player.getInventory();
        ItemStack dowser;
        if (restoring) {
            dowser = chest.getItem(2).copy();
            check(dowser.is(Lapisworks.GEODE_DOWSER.get()), "the actual imbued item survives save and reopen");
        } else {
            inventory.setItem(1, new ItemStack(Lapisworks.AMEL.get(), 11));
            inventory.setItem(2, ItemStack.EMPTY);
            offhand(new ItemStack(Items.COMPASS, 2));
            long before = media();
            check(!cast("imbue_amel", new DoubleIota(9)) && inventory.getItem(1).getCount() == 11
                    && player.getOffhandItem().getCount() == 2 && media() == before, "a partial reagent request refuses cleanly");
            check(cast("imbue_amel", new DoubleIota(10)) && inventory.getItem(1).getCount() == 1
                    && player.getOffhandItem().is(Items.COMPASS) && player.getOffhandItem().getCount() == 1
                    && media() == before - 20 * MediaConstants.DUST_UNIT, "native imbuement converts one compass for exactly ten Amel");
            var result = world.getEntitiesOfClass(ItemEntity.class, new AABB(STORAGE).inflate(8),
                    item -> item.getItem().is(Lapisworks.GEODE_DOWSER.get()));
            check(result.size() == 1 && result.getFirst().getItem().getCount() == 1, "one actual dowser is dropped from a partial stack");
            dowser = result.getFirst().getItem().copy();
            chest.setItem(2, dowser.copy());
        }

        player.setPos(SEARCH.getX() + 0.5, SEARCH.getY(), SEARCH.getZ() + 0.5);
        var nearest = SEARCH.west(5);
        var farther = SEARCH.east(8);
        var outside = SEARCH.above(101);
        world.setBlockAndUpdate(nearest, Blocks.BUDDING_AMETHYST.defaultBlockState());
        world.setBlockAndUpdate(farther, Blocks.BUDDING_AMETHYST.defaultBlockState());
        world.setBlockAndUpdate(outside, Blocks.BUDDING_AMETHYST.defaultBlockState());
        check(nearest.equals(GeodeDowser.nearest(world, SEARCH)), "the search selects the closer block in an adjacent loaded chunk");
        check(GeodeDowser.colorFor(15 * 15) == DyeColor.BLUE && GeodeDowser.colorFor(16 * 16) == DyeColor.LIGHT_BLUE
                && GeodeDowser.colorFor(96 * 96) == DyeColor.BLACK, "colors respect the original distance boundaries");
        player.setItemInHand(InteractionHand.MAIN_HAND, dowser);
        long before = media();
        check(!dowser.use(world, player, InteractionHand.MAIN_HAND).consumesAction() && media() == before,
                "a phial alone is refused and no media is withdrawn");
        inventory.setItem(3, new ItemStack(HexItems.AMETHYST_DUST.get(), 2));
        check(dowser.use(world, player, InteractionHand.MAIN_HAND).consumesAction()
                && inventory.getItem(3).getCount() == 1 && media() == before, "successful search consumes one real dust");
        world.removeBlock(nearest, false);
        world.removeBlock(farther, false);
        check(GeodeDowser.nearest(world, SEARCH) == null, "an otherwise valid budding block beyond the search box is ignored");
        check(dowser.use(world, player, InteractionHand.MAIN_HAND).consumesAction() && inventory.getItem(3).isEmpty(),
                "a paid search with no nearby target still consumes its one dust");
        world.removeBlock(outside, false);
        System.out.println("LAPISWORKS GEODE DOWSER PASS");
    }

    private void testDisenchant(ServerLevel world, boolean restoring) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HexItems.STAFF_OAK.get()));
        var chest = (ChestBlockEntity) world.getBlockEntity(STORAGE);
        if (restoring) {
            check(chest.getItem(3).is(Items.COMPASS) && chest.getItem(4).is(Lapisworks.AMEL.get())
                    && chest.getItem(4).getCount() == 3, "both reversed outputs survive native chest serialization");
        }
        var registry = BuiltInRegistries.REGISTRY.getValue(HexRegistries.ACTION.identifier());
        var action = (ActionRegistryEntry) registry.getValue(Identifier.parse("lapisworks:disimbue_amel"));
        check(action.prototype().equals(HexPattern.fromAngleString("wwaqqddqqawwewwaqqddqqaww", HexDir.SOUTH_WEST)),
                "original Disenchant pattern drawing");

        offhand(new ItemStack(Items.COBBLESTONE));
        long before = media();
        check(!cast("disimbue_amel") && player.getOffhandItem().is(Items.COBBLESTONE) && media() == before,
                "unmatched input remains intact and costs no media");

        var inventory = player.getInventory();
        var battery = inventory.removeItemNoUpdate(10);
        var dowser = new ItemStack(Lapisworks.GEODE_DOWSER.get());
        offhand(dowser);
        check(!cast("disimbue_amel") && player.getOffhandItem() == dowser,
                "an unfunded cast retains the exact held item");
        inventory.setItem(10, battery);
        check(cast("disimbue_amel") && player.getOffhandItem().is(Items.COMPASS)
                && media() == before - MediaConstants.DUST_UNIT, "unique original imbuement reverses for one dust");
        chest.setItem(3, player.getOffhandItem().copy());

        before = media();
        offhand(new ItemStack(Items.GOLD_NUGGET, 2));
        check(cast("disimbue_amel") && player.getOffhandItem().is(Lapisworks.AMEL.get())
                && player.getOffhandItem().getCount() == 3 && media() == before - MediaConstants.DUST_UNIT,
                "ambiguous recipe output returns the lowest Amel cost once for the held stack");
        chest.setItem(4, player.getOffhandItem().copy());

        offhand(new ItemStack(Items.IRON_NUGGET));
        check(cast("disimbue_amel") && player.getOffhandItem().is(Lapisworks.AMEL.get())
                && player.getOffhandItem().getCount() == 4,
                "a tag is ambiguous even when it currently has one member");
    }

    private static void verifyImbuementGuides(ServerLevel world) {
        var manager = BookDataManager.get();
        manager.tryBuildBooks(world);
        var book = manager.getBook(Identifier.parse("hexcasting:thehexbook"));
        var prefix = "hexcasting:lapisworks/imbuement/lapisworks_imbuement/";
        var jar = book.getEntry(Identifier.parse(prefix + "jar"));
        var spell = book.getEntry(Identifier.parse(prefix + "imbue_amel"));
        check(!book.hasBuildFailed() && jar != null && jar.getPages().size() == 2
                && spell != null && spell.getPages().size() == (DISENCHANT ? 3 : 2)
                && spell.getPageNumberForId("lapisworks:imbue_amel") == 0
                && (!DISENCHANT || spell.getPageNumberForId("lapisworks:disimbue_amel") == 2),
                "the native Amel Storage and Imbue Amel guides load with their available pages");
        System.out.println("LAPISWORKS IMBUEMENT GUIDES PASS");
    }
}

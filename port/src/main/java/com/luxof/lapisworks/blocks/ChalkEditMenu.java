package com.luxof.lapisworks.blocks;

import at.petrak.hexcasting.api.casting.math.HexPattern;
import com.luxof.lapisworks.Lapisworks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class ChalkEditMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final List<HexPattern> openedPatterns;
    private final @Nullable ChalkWithPatternEntity openedChalk;
    private final int revision;

    public ChalkEditMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, buffer.readBlockPos(), ChalkEditPayload.PATTERNS.decode(buffer), null);
    }

    public ChalkEditMenu(int id, ChalkWithPatternEntity chalk) {
        this(id, chalk.getBlockPos(), chalk.getPatterns(), chalk);
    }

    private ChalkEditMenu(int id, BlockPos pos, List<HexPattern> openedPatterns, @Nullable ChalkWithPatternEntity chalk) {
        super(Lapisworks.CHALK_MENU.get(), id);
        this.pos = pos;
        this.openedPatterns = List.copyOf(openedPatterns);
        this.openedChalk = chalk;
        this.revision = chalk == null ? 0 : chalk.getRevision();
    }

    public List<HexPattern> openedPatterns() {
        return openedPatterns;
    }

    public boolean update(ServerPlayer player, List<HexPattern> patterns) {
        if (openedChalk == null || !stillValid(player) || openedChalk.getRevision() != revision
            || !player.mayBuild() || !player.level().mayInteract(player, pos) || !player.isWithinBlockInteractionRange(pos, 0.0)
            || patterns.size() > ChalkWithPatternEntity.MAXIMUM_PATTERNS
            || patterns.stream().anyMatch(glyph -> glyph.getSignature().sizeUpperBound() > 56)) {
            return false;
        }
        if (!openedPatterns.equals(patterns)) openedChalk.replacePatterns(patterns, player.getDirection());
        player.closeContainer();
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return openedChalk == null || player.level().getBlockEntity(pos) == openedChalk
            && stillValid(ContainerLevelAccess.create(player.level(), pos), player, Lapisworks.PATTERNED_CHALK.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        return ItemStack.EMPTY;
    }
}

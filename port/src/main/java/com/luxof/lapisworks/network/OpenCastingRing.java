package com.luxof.lapisworks.network;

import at.petrak.hexcasting.common.lib.HexAttributes;
import com.luxof.lapisworks.Lapisworks;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

public record OpenCastingRing(boolean reset) implements CustomPacketPayload {
    public static final Type<OpenCastingRing> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Lapisworks.MOD_ID, "open_casting_grid"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenCastingRing> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(OpenCastingRing::new, OpenCastingRing::reset).cast();

    private static final Map<ServerPlayer, WornRing> OPEN_RINGS = new WeakHashMap<>();

    @Override
    public Type<OpenCastingRing> type() {
        return TYPE;
    }

    public boolean apply(ServerPlayer player) {
        var equipped = wornRing(player);
        if (equipped == null || player.containerMenu != player.inventoryMenu || player.isShiftKeyDown() != reset) {
            return false;
        }
        var result = equipped.stack().getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
        if (!result.consumesAction()) return false;
        OPEN_RINGS.put(player, equipped);
        return true;
    }

    public static boolean canUseRing(@Nullable Player player) {
        return wornRing(player) != null;
    }

    public static boolean permitsDrawing(ServerPlayer player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return false;
        var opened = OPEN_RINGS.get(player);
        if (opened == null) return false;
        var equipped = wornRing(player);
        if (equipped == null || player.containerMenu != player.inventoryMenu
                || equipped.index() != opened.index() || equipped.stack() != opened.stack()) {
            OPEN_RINGS.remove(player);
            return false;
        }
        return true;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) message.apply(player);
        });
    }

    public static void registerEquipmentListener() {
        if (ModList.get().isLoaded("curios")) Provider.register();
    }

    private static @Nullable WornRing wornRing(@Nullable Player player) {
        if (player == null || !player.isAlive() || player.isSpectator()
                || player.getAttributeValue(HexAttributes.FEEBLE_MIND) > 0
                || !ModList.get().isLoaded("curios")) return null;
        return Provider.find(player);
    }

    private record WornRing(int index, ItemStack stack) {}

    private static final class Provider {
        private static @Nullable WornRing find(Player player) {
            var inventory = top.theillusivec4.curios.api.CuriosApi.getCuriosInventoryOrNull(player);
            if (inventory == null) return null;
            var handler = inventory.getCurios().get("ring");
            if (handler == null) return null;
            var stacks = handler.getStacks();
            for (int index = 0; index < stacks.getSlots(); index++) {
                var stack = stacks.getStackInSlot(index);
                if (stack.is(Lapisworks.AMEL_RING.get()) || stack.is(Lapisworks.AMEL_RING_ALT.get())) {
                    return new WornRing(index, stack);
                }
            }
            return null;
        }

        private static void register() {
            NeoForge.EVENT_BUS.addListener((top.theillusivec4.curios.api.event.CurioChangeEvent.Item event) -> {
                if (!(event.getEntity() instanceof ServerPlayer player)
                        || !event.getSlotContext().identifier().equals("ring")) return;
                var opened = OPEN_RINGS.get(player);
                if (opened != null && opened.index() == event.getSlotContext().index()) {
                    permitsDrawing(player, InteractionHand.MAIN_HAND);
                }
            });
        }
    }
}

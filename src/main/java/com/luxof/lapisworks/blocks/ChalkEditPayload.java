package com.luxof.lapisworks.blocks;

import at.petrak.hexcasting.api.casting.math.HexPattern;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ChalkEditPayload(int menu, List<HexPattern> patterns) implements CustomPacketPayload {
    public static final Type<ChalkEditPayload> TYPE = new Type<>(Identifier.parse("lapisworks:set_patterns_on_chalk"));
    public static final StreamCodec<RegistryFriendlyByteBuf, List<HexPattern>> PATTERNS =
        HexPattern.STREAM_CODEC.apply(ByteBufCodecs.list(ChalkWithPatternEntity.MAXIMUM_PATTERNS));
    private static final StreamCodec<RegistryFriendlyByteBuf, ChalkEditPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ChalkEditPayload::menu, PATTERNS, ChalkEditPayload::patterns, ChalkEditPayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, ChalkEditPayload::handle);
    }

    public void handle(IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player
            && player.containerMenu instanceof ChalkEditMenu editor && editor.containerId == menu) {
            if (!editor.update(player, patterns)) {
                player.sendSystemMessage(Component.translatable("gui.lapisworks.chalk.edit_refused"));
                player.closeContainer();
            }
        }
    }

    @Override
    public Type<ChalkEditPayload> type() {
        return TYPE;
    }
}

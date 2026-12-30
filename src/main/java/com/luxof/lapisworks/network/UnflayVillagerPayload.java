package com.luxof.lapisworks.network;

import at.petrak.hexcasting.forge.casting.BrainsweepData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record UnflayVillagerPayload(int entityId) implements CustomPacketPayload {
    public static final Type<UnflayVillagerPayload> TYPE = new Type<>(Identifier.parse("lapisworks:unflay_villager"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UnflayVillagerPayload> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(UnflayVillagerPayload::new, UnflayVillagerPayload::entityId).cast();

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, (message, context) -> {
            if (context.player().level().getEntity(message.entityId()) instanceof Villager villager) {
                villager.getPersistentData().remove(BrainsweepData.TAG_BRAINSWEPT);
            }
        });
    }

    @Override
    public Type<UnflayVillagerPayload> type() {
        return TYPE;
    }
}

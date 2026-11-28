package com.luxof.lapisworks.client;

import at.petrak.hexcasting.common.lib.HexSounds;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.network.OpenCastingRing;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

@EventBusSubscriber(modid = Lapisworks.MOD_ID, value = Dist.CLIENT)
public final class CastingRingKey {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Lapisworks.MOD_ID, "casting"));
    private static final KeyMapping CASTING_RING = new KeyMapping("key.keys.lapisworks.use_casting_ring",
            InputConstants.Type.KEYBOARD, InputConstants.KEY_G, CATEGORY);

    private CastingRingKey() {}

    @SubscribeEvent
    static void register(RegisterKeyMappingsEvent event) {
        if (ModList.get().isLoaded("curios")) event.register(CASTING_RING);
    }

    @SubscribeEvent
    static void reserveSharedCuriosInput(InputEvent.Key event) {
        if (event.getAction() == InputConstants.RELEASE) return;
        var client = Minecraft.getInstance();
        var pressed = InputConstants.getKey(event.getKeyEvent());
        if (client.gui.screen() != null || !CASTING_RING.isActiveAndMatches(pressed)
                || !OpenCastingRing.canUseRing(client.player)) return;

        // The default Curios inventory binding shares G with the ring. Give this input to the worn ring.
        for (var mapping : client.options.keyMappings) {
            if (mapping.getName().equals("key.curios.open.desc") && mapping.isActiveAndMatches(pressed)) {
                mapping.consumeClick();
                break;
            }
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!CASTING_RING.consumeClick()) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player != null && client.gui.screen() == null && OpenCastingRing.canUseRing(player)) {
            if (player.isShiftKeyDown()) player.playSound(HexSounds.STAFF_RESET.value(), 1, 1);
            ClientPacketDistributor.sendToServer(new OpenCastingRing(player.isShiftKeyDown()));
        }
    }
}

package com.luxof.lapisworks.client;

import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.blocks.EnchantedBreweryEntity;
import com.luxof.lapisworks.blocks.EnchantedBreweryMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Lapisworks.MOD_ID, value = Dist.CLIENT)
public final class EnchantedBreweryScreen extends AbstractContainerScreen<EnchantedBreweryMenu> {
    private static final Identifier ART = Identifier.parse("lapisworks:textures/gui/brewer/enchanted.png");

    public EnchantedBreweryScreen(EnchantedBreweryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Lapisworks.ENCHANTED_BREWERY_MENU.get(), EnchantedBreweryScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = (imageWidth - font.width(title)) / 2;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float alpha) {
        super.extractBackground(graphics, mouseX, mouseY, alpha);
        graphics.blit(RenderPipelines.GUI_TEXTURED, ART, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        if (menu.remaining() > 0 || menu.fuel() > 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, ART, leftPos + 102, topPos + 30, 176, 10, 18, 18, 256, 256);
        }
        rod(graphics, 79, 176, menu.remaining(), EnchantedBreweryEntity.BREW_TICKS);
        rod(graphics, 92, 179, menu.fuel(), EnchantedBreweryEntity.FUEL_USES);
    }

    private void rod(GuiGraphicsExtractor graphics, int x, int u, int current, int maximum) {
        int fill = 10 * current / maximum;
        if (fill > 0) {
            int offset = 10 - fill;
            graphics.blit(RenderPipelines.GUI_TEXTURED, ART, leftPos + x, topPos + 34 + offset, u, offset, 3, fill, 256, 256);
        }
    }
}

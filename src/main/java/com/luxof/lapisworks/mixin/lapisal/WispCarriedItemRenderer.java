package com.luxof.lapisworks.mixin.lapisal;

import com.luxof.lapisworks.interop.hexal.LapisalWispItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ram.talia.hexal.common.entities.BaseCastingWisp;

@Mixin(EntityRenderer.class)
public abstract class WispCarriedItemRenderer {
    @Unique private static final ContextKey<CarriedItem> lapisworks$held =
            new ContextKey<>(Identifier.parse("lapisworks:wisp_held_item"));

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void lapisworks$extractHeldItem(Entity entity, EntityRenderState state, float partialTick, CallbackInfo info) {
        state.setRenderData(lapisworks$held, null);
        if (!(entity instanceof BaseCastingWisp wisp)) return;
        var held = LapisalWispItems.held(wisp);
        if (held.isEmpty()) return;
        var model = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(model, held, ItemDisplayContext.HEAD,
                wisp.level(), null, wisp.getId());
        state.setRenderData(lapisworks$held, new CarriedItem(model, wisp.getYRot(partialTick)));
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void lapisworks$renderHeldItem(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                          CameraRenderState camera, CallbackInfo info) {
        var carried = state.getRenderData(lapisworks$held);
        if (carried == null) return;
        pose.pushPose();
        pose.scale(0.5f, 0.5f, 0.5f);
        pose.translate(0f, -1.3f, -0.4f);
        pose.rotate(Axis.YP.rotationDegrees(carried.yaw()));
        carried.model().submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }

    public record CarriedItem(ItemStackRenderState model, float yaw) {}
}

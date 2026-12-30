package com.luxof.lapisworks.interop.hexal

import com.luxof.lapisworks.Lapisworks
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.math.Axis
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.feature.ModelFeatureRenderer
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.state.level.CameraRenderState
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.util.LightCoordsUtil
import net.minecraft.util.RandomSource
import net.minecraft.world.phys.Vec3
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.ModList
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.client.event.EntityRenderersEvent

@EventBusSubscriber(modid = Lapisworks.MOD_ID, value = [Dist.CLIENT])
internal object LapisalRenderers {
    @SubscribeEvent
    @JvmStatic
    fun registerRenderers(event: EntityRenderersEvent.RegisterRenderers) {
        if (ModList.get().isLoaded("hexal")) event.registerBlockEntityRenderer(Lapisal.riftEntity.get()) { EnchantedSlipwayRenderer() }
    }
}

internal class EnchantedSlipwayRenderer : BlockEntityRenderer<EnchantedSlipwayEntity, EnchantedSlipwayRenderer.State> {
    class State : BlockEntityRenderState() {
        var frame = 0
        var rotation = 0f
        var jitter = Vec3.ZERO
    }

    override fun createRenderState() = State()

    override fun extractRenderState(entity: EnchantedSlipwayEntity, state: State, partialTicks: Float,
                                    camera: Vec3, overlay: ModelFeatureRenderer.CrumblingOverlay?) {
        super.extractRenderState(entity, state, partialTicks, camera, overlay)
        val tick = entity.level?.gameTime ?: 0L
        state.frame = Math.floorMod(tick * 3 + (partialTicks * 3).toLong(), FRAME_COUNT)
        state.rotation = entity.degrees.toFloat()
        val random = RandomSource.create(entity.blockPos.asLong() xor (tick * 3 + state.frame))
        state.jitter = Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5).scale(0.06)
    }

    override fun shouldRenderOffScreen() = true

    override fun submit(state: State, stack: PoseStack, collector: SubmitNodeCollector, camera: CameraRenderState) {
        stack.pushPose()
        val jitter = state.jitter
        stack.translate(0.5 + jitter.x, 0.5 + jitter.y, 0.5 + jitter.z)
        stack.rotate(camera.orientation)
        stack.rotate(Axis.ZP.rotationDegrees(state.rotation))
        stack.scale(10f, 10f, 10f)
        val left = state.frame / FRAME_COUNT.toFloat()
        val right = (state.frame + 1) / FRAME_COUNT.toFloat()
        collector.submitCustomGeometry(stack, TYPE) { pose, vertices ->
            vertex(vertices, pose, -0.5f, -0.5f, left, 1f)
            vertex(vertices, pose, 0.5f, -0.5f, right, 1f)
            vertex(vertices, pose, 0.5f, 0.5f, right, 0f)
            vertex(vertices, pose, -0.5f, 0.5f, left, 0f)
        }
        stack.popPose()
    }

    private fun vertex(vertices: VertexConsumer, pose: PoseStack.Pose, x: Float, y: Float, u: Float, v: Float) {
        vertices.addVertex(pose, x, y, 0f).setColor(-1).setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
            .setNormal(pose, 0f, 0f, 1f)
    }

    companion object {
        private const val FRAME_COUNT = 32
        private val TYPE = RenderTypes.entityCutout(Lapisworks.id("textures/block/amel_constructs/animated_enchslipway2.png"))
    }
}

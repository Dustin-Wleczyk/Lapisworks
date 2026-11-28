package com.luxof.lapisworks.client;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.client.render.GuiPatternMesh;
import at.petrak.hexcasting.client.render.PatternColors;
import at.petrak.hexcasting.client.render.PatternMesh;
import at.petrak.hexcasting.client.render.PatternRenderer;
import at.petrak.hexcasting.client.render.WorldlyPatternRenderHelpers;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.blocks.ChalkBlock;
import com.luxof.lapisworks.blocks.ChalkWithPatternEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = Lapisworks.MOD_ID, value = Dist.CLIENT)
public final class ChalkPatternRenderer implements BlockEntityRenderer<ChalkWithPatternEntity, ChalkPatternRenderer.State> {
    private static final PatternColors COLORS = new PatternColors(0xFF533888, 0xFF6E4EA9);
    private static final PatternColors POWERED_COLORS = new PatternColors(0xFF8B69CA, 0xFFCD9EF0);

    public ChalkPatternRenderer(BlockEntityRendererProvider.Context context) {}

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Lapisworks.PATTERNED_CHALK_ENTITY.get(), ChalkPatternRenderer::new);
    }

    public static final class State extends BlockEntityRenderState {
        List<PatternMesh.Vertex> glyph = List.of();
        Direction outward = Direction.UP;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ChalkWithPatternEntity chalk, State state, float partial, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(chalk, state, partial, camera, breaking);
        var patterns = chalk.getPatterns();
        if (patterns.isEmpty() || chalk.getLevel() == null) {
            state.glyph = List.of();
            return;
        }
        state.outward = chalk.getBlockState().getValue(ChalkBlock.ATTACHED).getOpposite();
        var pose = new PoseStack();
        pose.translate(0.5, 0.5, 0.5);
        switch (state.outward) {
            case UP -> pose.rotateDegrees(Axis.XP, 90);
            case DOWN -> pose.rotateDegrees(Axis.XP, -90);
            case SOUTH -> pose.rotateDegrees(Axis.YP, 180);
            case WEST -> pose.rotateDegrees(Axis.YP, 90);
            case EAST -> pose.rotateDegrees(Axis.YP, -90);
            case NORTH -> {}
        }
        if (state.outward.getAxis().isVertical()) {
            pose.rotateDegrees(Axis.ZP, -90 * chalk.getFacing().get2DDataValue());
        }
        pose.translate(-0.5, -0.5, -0.498);
        pose.scale(1, 1, -1);
        var mesh = new PatternMesh();
        var index = (int) (chalk.getLevel().getGameTime() / 100 % patterns.size());
        PatternRenderer.renderPattern(patterns.get(index), pose, WorldlyPatternRenderHelpers.WORLDLY_SETTINGS,
            chalk.getBlockState().getValue(ChalkBlock.POWERED) ? POWERED_COLORS : COLORS, chalk.getBlockPos().hashCode(), 512, mesh, GuiPatternMesh.controlDown());
        state.glyph = mesh.snapshot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var glyph = state.glyph;
        if (glyph.isEmpty()) return;
        var normal = state.outward.getUnitVec3i();
        int light = state.lightCoords;
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(HexAPI.modLoc("textures/entity/white.png")),
            (matrix, buffer) -> {
                var point = new Vector3f();
                var direction = matrix.transformNormal(normal.getX(), normal.getY(), normal.getZ(), new Vector3f());
                for (int triangle = 0; triangle < glyph.size(); triangle += 3) {
                    for (int vertex = 0; vertex < 4; vertex++) {
                        var v = glyph.get(triangle + Math.min(vertex, 2));
                        matrix.pose().transformPosition(v.x(), v.y(), v.z(), point);
                        buffer.addVertex(point.x, point.y, point.z).setColor(v.color()).setUv(0, 0)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                            .setNormal(direction.x, direction.y, direction.z);
                    }
                }
            });
    }
}

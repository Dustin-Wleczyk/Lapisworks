package com.luxof.lapisworks.client;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.client.render.GuiPatternMesh;
import at.petrak.hexcasting.client.render.PatternColors;
import at.petrak.hexcasting.client.render.PatternMesh;
import at.petrak.hexcasting.client.render.PatternRenderer;
import at.petrak.hexcasting.client.render.WorldlyPatternRenderHelpers;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.blocks.ChalkBlock;
import com.luxof.lapisworks.blocks.GrandChalkCenter;
import com.luxof.lapisworks.blocks.GrandChalkEntity;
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
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = Lapisworks.MOD_ID, value = Dist.CLIENT)
public final class GrandChalkRenderer implements BlockEntityRenderer<GrandChalkEntity, GrandChalkRenderer.State> {
    private static final Identifier PLATE = Identifier.parse("lapisworks:textures/block/chalk_big.png");
    private static final Identifier ALTERNATE = Identifier.parse("lapisworks:textures/block/chalk_big_alt.png");
    private static final PatternColors QUIET_GLYPH = new PatternColors(0xFFFCFAD2, 0xFF8B69CA);
    private static final PatternColors ACTIVE_GLYPH = new PatternColors(0xFFFCFAD2, 0xFFCD9EF0);
    private static final List<Layer> LAYERS = List.of(new Layer(0, 0, 0), new Layer(1, 0.5f, 1),
        new Layer(2, 1, -1), new Layer(5, 1, -1), new Layer(3, 1.5f, 1), new Layer(4, 2, -1));

    public GrandChalkRenderer(BlockEntityRendererProvider.Context context) {}

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Lapisworks.GRAND_CHALK_ENTITY.get(), GrandChalkRenderer::new);
    }

    public static final class State extends BlockEntityRenderState {
        List<PatternMesh.Vertex> glyph = List.of();
        Direction outward = Direction.UP;
        Direction facing = Direction.NORTH;
        boolean alternate;
        boolean active;
        int inscription;
        float elapsed;
    }

    @Override public State createRenderState() {
        return new State();
    }

    @Override public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public void extractRenderState(GrandChalkEntity chalk, State state, float partial, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(chalk, state, partial, camera, breaking);
        var block = chalk.getBlockState();
        state.outward = block.getValue(ChalkBlock.ATTACHED).getOpposite();
        state.facing = block.getValue(GrandChalkCenter.FACING);
        state.alternate = block.getValue(GrandChalkCenter.ALTERNATE);
        state.active = chalk.getActive();
        state.elapsed = chalk.getElapsed() + partial;
        state.inscription = Math.floorMod(chalk.getBlockPos().hashCode(), 3);
        var mesh = new PatternMesh();
        if (chalk.getPattern() != null) {
            PatternRenderer.renderPattern(chalk.getPattern(), new PoseStack(), WorldlyPatternRenderHelpers.WORLDLY_SETTINGS,
                state.active ? ACTIVE_GLYPH : QUIET_GLYPH, chalk.getBlockPos().hashCode(), 512, mesh, GuiPatternMesh.controlDown());
        }
        state.glyph = mesh.snapshot();
    }

    private static void align(PoseStack pose, State state) {
        switch (state.outward) {
            case UP -> pose.rotateDegrees(Axis.XP, 90);
            case DOWN -> pose.rotateDegrees(Axis.XP, -90);
            case SOUTH -> pose.rotateDegrees(Axis.YP, 180);
            case WEST -> pose.rotateDegrees(Axis.YP, 90);
            case EAST -> pose.rotateDegrees(Axis.YP, -90);
            case NORTH -> {}
        }
        if (state.outward.getAxis().isVertical()) pose.rotateDegrees(Axis.ZP, -90 * state.facing.get2DDataValue());
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        align(pose, state);
        pose.translate(0, 0, -0.502);
        float lift = state.active ? Math.max(0, (float) Math.sin(Math.PI * state.elapsed / 140)) * 0.35f : 0;
        float spin = state.active ? state.elapsed * 3 : 0;
        int light = state.active ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
        var texture = state.alternate ? ALTERNATE : PLATE;
        for (int index = 0; index < LAYERS.size(); index++) {
            var layer = LAYERS.get(index);
            int sprite = layer.sprite == 5 ? 5 + state.inscription : layer.sprite;
            pose.pushPose();
            pose.translate(0, 0, -index * 0.002 - layer.lift * lift);
            pose.rotateDegrees(Axis.ZP, spin * layer.spin);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (matrix, consumer) -> {
                var point = new Vector3f();
                var normal = matrix.transformNormal(0, 0, -1, new Vector3f());
                float u = (sprite % 5) / 5f;
                float v = (sprite / 5) / 2f;
                float[][] vertices = {{-1.5f, -1.5f, u, v}, {-1.5f, 1.5f, u, v + 0.5f},
                    {1.5f, 1.5f, u + 0.2f, v + 0.5f}, {1.5f, -1.5f, u + 0.2f, v}};
                for (var vertex : vertices) {
                    matrix.pose().transformPosition(vertex[0], vertex[1], 0, point);
                    consumer.addVertex(point.x, point.y, point.z).setColor(0xFFFFFFFF).setUv(vertex[2], vertex[3])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal.x, normal.y, normal.z);
                }
            });
            pose.popPose();
        }
        var glyph = state.glyph;
        if (!glyph.isEmpty()) {
            pose.translate(-0.95, -0.95, -0.04 - 2.25 * lift);
            pose.scale(1.9f, 1.9f, -1);
            collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(HexAPI.modLoc("textures/entity/white.png")),
                (matrix, consumer) -> {
                    var point = new Vector3f();
                    var normal = matrix.transformNormal(0, 0, 1, new Vector3f());
                    for (int triangle = 0; triangle < glyph.size(); triangle += 3) {
                        for (int vertex = 0; vertex < 4; vertex++) {
                            var entry = glyph.get(triangle + Math.min(vertex, 2));
                            matrix.pose().transformPosition(entry.x(), entry.y(), entry.z(), point);
                            consumer.addVertex(point.x, point.y, point.z).setColor(entry.color()).setUv(0, 0)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal.x, normal.y, normal.z);
                        }
                    }
                });
        }
        pose.popPose();
    }

    private record Layer(int sprite, float lift, int spin) {}
}

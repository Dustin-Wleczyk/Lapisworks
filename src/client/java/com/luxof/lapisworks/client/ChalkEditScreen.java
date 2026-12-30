package com.luxof.lapisworks.client;

import at.petrak.hexcasting.api.casting.math.HexCoord;
import at.petrak.hexcasting.api.casting.math.HexPattern;
import at.petrak.hexcasting.api.casting.math.HexSignature;
import at.petrak.hexcasting.api.mod.HexConfig;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.blocks.ChalkEditMenu;
import com.luxof.lapisworks.blocks.ChalkEditPayload;
import com.luxof.lapisworks.blocks.ChalkWithPatternEntity;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

@EventBusSubscriber(modid = Lapisworks.MOD_ID, value = Dist.CLIENT)
public final class ChalkEditScreen extends AbstractContainerScreen<ChalkEditMenu> {
    private static final Identifier BACKGROUND = Identifier.parse("lapisworks:textures/gui/chalk_with_pattern.png");
    private static final int COLOR = 0xFFFBC9E3;
    private static final int[] EVEN_X = {27, 62, 96, 131, 166, 200, 235};
    private static final int[] ODD_X = {10, 44, 79, 114, 148, 183, 218};
    private static final int[] ROW_Y = {22, 52, 82, 112, 141, 171, 202, 232};
    private static final List<Node> GRID = createGrid();
    private final List<HexPattern> originalPatterns;
    private final List<List<Node>> strokes = new ArrayList<>();
    private final List<Node> drawing = new ArrayList<>();
    private Button undo;
    private boolean retainOriginal;
    private boolean tracing;

    public ChalkEditScreen(ChalkEditMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 256, 256);
        originalPatterns = menu.openedPatterns();
        retainOriginal = !originalPatterns.isEmpty();
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Lapisworks.CHALK_MENU.get(), ChalkEditScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        int y = Math.min(height - 21, topPos + imageHeight + 2);
        undo = addRenderableWidget(Button.builder(Component.translatable("gui.lapisworks.chalk.undo"), button -> {
            if (!strokes.isEmpty()) strokes.removeLast();
            updateButtons();
        }).bounds(leftPos + 7, y, 76, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.lapisworks.chalk.clear"), button -> {
            retainOriginal = false;
            tracing = false;
            drawing.clear();
            strokes.clear();
            updateButtons();
        }).bounds(leftPos + 90, y, 76, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
            .bounds(leftPos + 173, y, 76, 20).build());
        updateButtons();
    }

    private void updateButtons() {
        undo.active = !strokes.isEmpty();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // The original artwork fills the drawing surface.
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        super.extractBackground(graphics, mouseX, mouseY, partial);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, leftPos, topPos, 0, 0, 256, 256, 256, 256);
        if (tracing && HexConfig.client().clickingTogglesDrawing()) extend(mouseX, mouseY);
        if (retainOriginal) {
            var label = Component.translatable("gui.lapisworks.chalk.existing", originalPatterns.size());
            graphics.text(font, label, leftPos + 10, topPos + 4, COLOR, false);
        }
        for (var stroke : strokes) draw(graphics, stroke);
        draw(graphics, drawing);
    }

    private void draw(GuiGraphicsExtractor graphics, List<Node> stroke) {
        for (int index = 1; index < stroke.size(); index++) {
            var start = stroke.get(index - 1);
            var end = stroke.get(index);
            int steps = Math.max(Math.abs(end.x - start.x), Math.abs(end.y - start.y));
            for (int i = 0; i <= steps; i++) {
                int x = leftPos + start.x + (end.x - start.x) * i / steps;
                int y = topPos + start.y + (end.y - start.y) * i / steps;
                graphics.fill(x - 2, y - 2, x + 3, y + 3, COLOR);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || getChildAt(event.x(), event.y()).isPresent()) {
            return super.mouseClicked(event, doubleClick);
        }
        if (tracing && HexConfig.client().clickingTogglesDrawing()) {
            finishStroke();
            return true;
        }
        if (retainOriginal || strokes.size() >= ChalkWithPatternEntity.MAXIMUM_PATTERNS) return false;
        var point = nearest(event.x(), event.y());
        if (point == null || strokes.stream().anyMatch(stroke -> stroke.contains(point))) return false;
        tracing = true;
        drawing.add(point);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!tracing || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseDragged(event, dx, dy);
        extend(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!tracing || event.button() != InputConstants.MOUSE_BUTTON_LEFT || HexConfig.client().clickingTogglesDrawing()) {
            return super.mouseReleased(event);
        }
        finishStroke();
        return true;
    }

    private void extend(double x, double y) {
        var point = nearest(x, y);
        if (point == null) return;
        var last = drawing.getLast();
        if (last.coord.immediateDelta(point.coord) == null) return;
        if (drawing.size() > 1 && drawing.get(drawing.size() - 2).equals(point)) {
            drawing.removeLast();
        } else if (drawing.size() < 58 && !usesEdge(drawing, last, point) && strokes.stream().noneMatch(stroke -> usesEdge(stroke, last, point))) {
            drawing.add(point);
        }
    }

    private void finishStroke() {
        if (drawing.size() >= 2) strokes.add(List.copyOf(drawing));
        drawing.clear();
        tracing = false;
        updateButtons();
    }

    private Node nearest(double x, double y) {
        Node result = null;
        var distance = Math.pow(17.0 * HexConfig.client().gridSnapThreshold(), 2);
        for (var node : GRID) {
            var dx = leftPos + node.x - x;
            var dy = topPos + node.y - y;
            var candidate = dx * dx + dy * dy;
            if (candidate < distance) {
                distance = candidate;
                result = node;
            }
        }
        return result;
    }

    @Override
    public void onClose() {
        if (tracing) finishStroke();
        List<HexPattern> result = retainOriginal ? originalPatterns : strokes.stream().map(ChalkEditScreen::serialize).toList();
        if (originalPatterns.equals(result)) {
            super.onClose();
        } else {
            ClientPacketDistributor.sendToServer(new ChalkEditPayload(getMenu().containerId, result));
        }
    }

    private static boolean usesEdge(List<Node> stroke, Node first, Node second) {
        for (int i = 1; i < stroke.size(); i++) {
            var a = stroke.get(i - 1);
            var b = stroke.get(i);
            if (a.equals(first) && b.equals(second) || a.equals(second) && b.equals(first)) return true;
        }
        return false;
    }

    private static HexPattern serialize(List<Node> stroke) {
        var start = stroke.get(0).coord.immediateDelta(stroke.get(1).coord);
        var previous = start;
        var angles = new HexSignature.Builder(true);
        for (int i = 2; i < stroke.size(); i++) {
            var next = stroke.get(i - 1).coord.immediateDelta(stroke.get(i).coord);
            angles.addAngle(next.angleFrom(previous));
            previous = next;
        }
        return new HexPattern(start, angles.build());
    }

    private static List<Node> createGrid() {
        var points = new ArrayList<Node>();
        for (int row = 0; row < ROW_Y.length; row++) {
            int[] x = row % 2 == 0 ? EVEN_X : ODD_X;
            for (int col = 0; col < x.length; col++) {
                points.add(new Node(new HexCoord(col - (row + 1) / 2, row), x[col], ROW_Y[row]));
            }
        }
        return List.copyOf(points);
    }

    private record Node(HexCoord coord, int x, int y) {}
}

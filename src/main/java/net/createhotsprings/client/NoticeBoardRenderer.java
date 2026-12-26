package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.locale.Language;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.item.SpringWaterReading;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.client.gui.Font;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.state.BlockState;

/** Writes what a notice board shows on its paper, as a sign writes its text. */
public class NoticeBoardRenderer implements BlockEntityRenderer<NoticeBoardBlockEntity> {
    /** Font pixels per block: 96 pixels of text fill a block. */
    private static final float SCALE = 1 / 96f;
    /** The width of the paper in font pixels. */
    private static final int WIDTH = 76;
    private static final int MAX_LINES = 8;
    /** Blocks from which the small writing of a composition table can still be told from a grey line. */
    private static final double READABLE = 16;
    private static final int INK = 0x2A2018;

    private final Font font;

    public NoticeBoardRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(NoticeBoardBlockEntity board, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        var part = board.getBlockState().getValue(NoticeBoardBlock.PART);
        if (!part.isAnchor()) {
            return;
        }
        if (board.report().isPresent()) {
            // A board in a Ponder scene is not where the player's eyes are.
            boolean here = board.getLevel() == Minecraft.getInstance().level;
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (here && !facesCamera(board, camera)) {
                return;
            }
            boolean near = !here || camera.distanceToSqr(Vec3.atCenterOf(board.getBlockPos())) < READABLE * READABLE;
            report(board, near, board.report().get(), poseStack, buffers, light);
            return;
        }
        if (board.reportBoard()) {
            blank(board, poseStack, buffers, light);
            return;
        }
        var lines = new ArrayList<FormattedCharSequence>();
        for (var line : board.lines()) {
            lines.addAll(font.split(line, WIDTH));
        }
        if (lines.size() > MAX_LINES) {
            lines.subList(MAX_LINES, lines.size()).clear();
        }
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(-board.getBlockState().getValue(NoticeBoardBlock.FACING).toYRot()));
        // The paper's face, two pixels out from the wall.
        poseStack.translate(0, 0, -0.5 + 2 / 16.0 + 0.004);
        poseStack.scale(SCALE, -SCALE, SCALE);
        float top = -lines.size() * (font.lineHeight + 1) / 2f;
        for (int index = 0; index < lines.size(); index++) {
            var line = lines.get(index);
            float x = -font.width(line) / 2f;
            font.drawInBatch(line, x, top + index * (font.lineHeight + 1), INK, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, light);
        }
        poseStack.popPose();
    }
    private static final RenderType PAPER = BoardLighting.paper(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
    private static final RenderType PATTERN = BoardLighting.paper(InventoryMenu.BLOCK_ATLAS);

    private record Layer(RenderType type, Mesh mesh) { }

    private static final class Cached {
        final SpringWaterReading sample;
        final Language language;
        final SpringReportLayout page;
        BlockState boardState;
        BlockState pattern;
        Object patternSprite;
        int ink;
        boolean near;
        List<Layer> layers;

        Cached(SpringWaterReading sample, Language language, SpringReportLayout page) {
            this.sample = sample;
            this.language = language;
            this.page = page;
        }
    }

    private static final class SheetRecorder implements MultiBufferSource {
        final java.util.LinkedHashMap<RenderType, Mesh> layers = new java.util.LinkedHashMap<>();
        final float nx;
        final float ny;
        final float nz;

        SheetRecorder(Direction facing) {
            nx = facing.getStepX();
            ny = facing.getStepY();
            nz = facing.getStepZ();
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            var mesh = layers.get(type);
            if (mesh == null) {
                mesh = new Mesh();
                layers.put(type, mesh);
            }
            final var target = mesh;
            return new net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper(target) {
                @Override
                public VertexConsumer addVertex(float x, float y, float z) {
                    target.addVertex(x, y, z);
                    target.setNormal(nx, ny, nz);
                    return this;
                }
            };
        }
    }

    private final WeakHashMap<NoticeBoardBlockEntity, Cached> pages = new WeakHashMap<>();

    @Override
    public AABB getRenderBoundingBox(NoticeBoardBlockEntity board) {
        var box = new AABB(board.getBlockPos());
        var state = board.getBlockState();
        var part = state.getValue(NoticeBoardBlock.PART);
        if (part.isAnchor()) {
            var side = state.getValue(NoticeBoardBlock.FACING).getCounterClockWise();
            int span = part.width() - 1;
            return box.expandTowards(side.getStepX() * span, part.height() - 1, side.getStepZ() * span);
        }
        return box;
    }

    /** Whether the camera is on the side of the wall the sheet is on. */
    private static boolean facesCamera(NoticeBoardBlockEntity board, Vec3 camera) {
        var facing = board.getBlockState().getValue(NoticeBoardBlock.FACING);
        return camera.subtract(Vec3.atCenterOf(board.getBlockPos())).dot(Vec3.atLowerCornerOf(facing.getNormal())) > -.375;
    }

    private static void rect(VertexConsumer out, Matrix4f matrix, int light, float x, float y, float endX, float endY,
            float z, int color) {
        out.addVertex(matrix, x, y, z).setColor(color).setUv(0, 0).setLight(light);
        out.addVertex(matrix, x, endY, z).setColor(color).setUv(0, 1).setLight(light);
        out.addVertex(matrix, endX, endY, z).setColor(color).setUv(1, 1).setLight(light);
        out.addVertex(matrix, endX, y, z).setColor(color).setUv(1, 0).setLight(light);
    }

    /** Moves to the sheet of a board of {@code part}'s size, {@code w} by {@code h} units from its top left corner. */
    private static void onSheet(PoseStack pose, BlockState state, NoticeBoardBlock.Part part, int w, int h) {
        pose.translate(.5, .5, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(NoticeBoardBlock.FACING).toYRot()));
        pose.translate(-.4375, part.height() - .5625, -.370);
        pose.scale((part.width() - .125f) / w, -((part.height() - .125f) / h), .004f);
    }

    /** A report board with no sheet on it yet: one plain board of its whole size, asking for one. */
    private void blank(NoticeBoardBlockEntity board, PoseStack pose, MultiBufferSource buffers, int light) {
        var state = board.getBlockState();
        var part = state.getValue(NoticeBoardBlock.PART);
        int w = Math.round((part.width() - .125f) / SCALE);
        int h = Math.round((part.height() - .125f) / SCALE);
        pose.pushPose();
        onSheet(pose, state, part, w, h);
        buffers = BoardLighting.sheet(board, buffers, pose.last());
        var matrix = pose.last().pose();
        var paper = buffers.getBuffer(PAPER);
        rect(paper, matrix, light, 0, 0, w, h, 0, 0xff643e25);
        rect(paper, matrix, light, 2, 2, w - 2, h - 2, .15f, 0xffd7aa65);
        rect(paper, matrix, light, 3, 3, w - 3, h - 3, .5f, part.isPortrait() ? 0xfffaf6e9 : 0xfff7e9c6);
        var lines = new ArrayList<FormattedCharSequence>();
        for (var line : board.lines()) {
            lines.addAll(font.split(line, w - 16));
        }
        float top = (h - lines.size() * (font.lineHeight + 1)) / 2f;
        for (int index = 0; index < lines.size(); index++) {
            var line = lines.get(index);
            pose.pushPose();
            pose.translate((w - font.width(line)) / 2f, top + index * (font.lineHeight + 1), 1);
            font.drawInBatch(line, 0, 0, INK, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
            pose.popPose();
        }
        pose.popPose();
    }

    private void report(NoticeBoardBlockEntity board, boolean near, SpringWaterReading sample, PoseStack pose, MultiBufferSource buffers, int light) {
        var state = board.getBlockState();
        var part = state.getValue(NoticeBoardBlock.PART);
        var cached = pages.get(board);
        var language = Language.getInstance();
        if (cached == null || cached.sample != sample || cached.language != language
                || cached.page.portrait != part.isPortrait()) {
            cached = new Cached(sample, language, new SpringReportLayout(font, sample, part.isPortrait()));
            pages.put(board, cached);
        }
        int columns = part.width();
        int rows = part.height();
        int w = cached.page.width();
        int h = cached.page.height();
        var pattern = board.background();
        var patternSprite = pattern.isAir() ? null : SpringReportLayout.sprite(pattern);
        int ink = switch (board.ink()) {
            case BLACK -> 0xff000000;
            case WHITE -> 0xffffffff;
            default -> 0xff000000 | board.ink().getTextColor();
        };
        if (cached.layers == null || cached.boardState != state || cached.pattern != pattern || cached.patternSprite != patternSprite
                || cached.ink != ink || cached.near != near) {
            cached.boardState = state;
            cached.pattern = pattern;
            cached.patternSprite = patternSprite;
            cached.ink = ink;
            cached.near = near;
            var recorder = new SheetRecorder(state.getValue(NoticeBoardBlock.FACING));
            var sheetPose = new PoseStack();
            onSheet(sheetPose, state, part, w, h);
            var matrix = sheetPose.last().pose();
            var base = recorder.getBuffer(PAPER);
            rect(base, matrix, 0, 0, 0, w, h, 0, 0xff643e25);
            rect(base, matrix, 0, 3, 3, w - 3, h - 3, .15f, 0xffd7aa65);
            if (!pattern.isAir()) {
                var tiles = patternSprite.wrap(recorder.getBuffer(PATTERN));
                for (int row = 0; row < rows; row++) {
                    for (int col = 0; col < columns; col++) {
                        rect(tiles, matrix, 0, 5 + (w - 10) * col / columns, 5 + (h - 10) * row / rows,
                            5 + (w - 10) * (col + 1) / columns, 5 + (h - 10) * (row + 1) / rows, .3f, -1);
                    }
                }
            }
            var paper = recorder.getBuffer(PAPER);
            if (pattern.isAir()) {
                rect(paper, matrix, 0, 5, 5, w - 5, h - 5, .5f, part.isPortrait() ? 0xfffaf6e9 : 0xfff7e9c6);
            }
            for (var rule : cached.page.rules) {
                rect(paper, matrix, 0, rule.x(), rule.y(), rule.endX(), rule.endY(), .75f, rule.color());
            }
            if (!near) {
                for (var line : cached.page.lines) {
                    rect(paper, matrix, 0, line.x(), line.y() + line.scaleY() * 2, line.x() + font.width(line.value()) * line.scaleX(),
                        line.y() + line.scaleY() * 6, 1, ink & 0xffffff | 0x60000000);
                }
            } else {
                for (var line : cached.page.lines) {
                    sheetPose.pushPose();
                    sheetPose.translate(line.x(), line.y(), 1);
                    sheetPose.scale(line.scaleX(), line.scaleY(), 1);
                    font.drawInBatch(line.value(), 0, 0, ink, false, sheetPose.last().pose(), recorder, Font.DisplayMode.NORMAL, 0, 0);
                    sheetPose.popPose();
                }
            }
            var built = new ArrayList<Layer>(recorder.layers.size());
            for (var entry : recorder.layers.entrySet()) {
                built.add(new Layer(entry.getKey(), entry.getValue()));
            }
            cached.layers = built;
        }
        var blockLast = pose.last();
        var wrapped = BoardLighting.sheet(board, buffers, blockLast);
        var targetBuffers = BoardLighting.unwrap(wrapped);
        for (var layer : cached.layers) {
            layer.mesh().draw(blockLast, targetBuffers.getBuffer(BoardLighting.resolve(wrapped, layer.type())), light);
        }
    }
}

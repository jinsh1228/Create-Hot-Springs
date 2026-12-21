package net.createhotsprings.client;

import java.util.ArrayList;

import net.minecraft.locale.Language;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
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
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.FormattedCharSequence;

/** Writes what a notice board shows on its paper, as a sign writes its text. */
public class NoticeBoardRenderer implements BlockEntityRenderer<NoticeBoardBlockEntity> {
    /** Font pixels per block: 96 pixels of text fill a block. */
    private static final float SCALE = 1 / 96f;
    /** The width of the paper in font pixels. */
    private static final int WIDTH = 76;
    private static final int MAX_LINES = 8;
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
            report(board, board.report().get(), poseStack, buffers, light);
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
    private static final RenderType PAPER = RenderType.text(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
    private static final RenderType PATTERN = RenderType.text(InventoryMenu.BLOCK_ATLAS);
    private record Cached(SpringWaterReading sample, Language language, SpringReportLayout page) { }
    private final WeakHashMap<NoticeBoardBlockEntity, Cached> pages = new WeakHashMap<>();

    @Override
    public AABB getRenderBoundingBox(NoticeBoardBlockEntity board) {
        var box = new AABB(board.getBlockPos());
        var state = board.getBlockState();
        var part = state.getValue(NoticeBoardBlock.PART);
        if (part == NoticeBoardBlock.Part.LEFT || part.isLarge()) {
            var side = state.getValue(NoticeBoardBlock.FACING).getCounterClockWise();
            boolean large = part.isLarge();
            int span = large ? 3 : 1;
            return box.expandTowards(side.getStepX() * span, large ? 1 : 0, side.getStepZ() * span);
        }
        return box;
    }

    private static void rect(VertexConsumer out, Matrix4f matrix, int light, float x, float y, float endX, float endY,
            float z, int color) {
        out.addVertex(matrix, x, y, z).setColor(color).setUv(0, 0).setLight(light);
        out.addVertex(matrix, x, endY, z).setColor(color).setUv(0, 1).setLight(light);
        out.addVertex(matrix, endX, endY, z).setColor(color).setUv(1, 1).setLight(light);
        out.addVertex(matrix, endX, y, z).setColor(color).setUv(1, 0).setLight(light);
    }

    private void report(NoticeBoardBlockEntity board, SpringWaterReading sample, PoseStack pose, MultiBufferSource buffers, int light) {
        var cached = pages.get(board);
        var language = Language.getInstance();
        if (cached == null || cached.sample() != sample || cached.language() != language) {
            cached = new Cached(sample, language, new SpringReportLayout(font, sample));
            pages.put(board, cached);
        }
        var state = board.getBlockState();
        var part = state.getValue(NoticeBoardBlock.PART);
        int columns = part.isLarge() ? 4 : part == NoticeBoardBlock.Part.LEFT ? 2 : 1;
        int rows = columns == 4 ? 2 : 1;
        int w = SpringReportLayout.W;
        int h = SpringReportLayout.H;
        pose.pushPose();
        pose.translate(.5, .5, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(NoticeBoardBlock.FACING).toYRot()));
        pose.translate(-.4375, rows - .5625, -.370);
        pose.scale((columns - .125f) / w, -((rows - .125f) / h), .004f);
        var matrix = pose.last().pose();
        var base = buffers.getBuffer(PAPER);
        rect(base, matrix, light, 0, 0, w, h, 0, 0xff643e25);
        rect(base, matrix, light, 3, 3, w - 3, h - 3, .15f, 0xffd7aa65);
        var pattern = board.background();
        if (!pattern.isAir()) {
            var tiles = SpringReportLayout.sprite(pattern).wrap(buffers.getBuffer(PATTERN));
            for (int row = 0; row < rows; row++) {
                for (int col = 0; col < columns; col++) {
                    rect(tiles, matrix, light, 5 + (w - 10) * col / columns, 5 + (h - 10) * row / rows,
                        5 + (w - 10) * (col + 1) / columns, 5 + (h - 10) * (row + 1) / rows, .3f, -1);
                }
            }
        }
        var paper = buffers.getBuffer(PAPER);
        if (pattern.isAir()) {
            rect(paper, matrix, light, 5, 5, w - 5, h - 5, .5f, 0xfff7e9c6);
        }
        for (var rule : cached.page().rules) {
            if (!pattern.isAir() && rule.isPaperFill()) {
                continue;
            }
            rect(paper, matrix, light, rule.x(), rule.y(), rule.endX(), rule.endY(), .75f, rule.color());
        }
        int ink = switch (board.ink()) {
            case BLACK -> 0xff000000;
            case WHITE -> 0xffffffff;
            default -> 0xff000000 | board.ink().getTextColor();
        };
        for (var line : cached.page().lines) {
            pose.pushPose();
            pose.translate(line.x(), line.y(), 1);
            pose.scale(line.scaleX(), line.scaleY(), 1);
            font.drawInBatch(line.value(), 0, 0, ink, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
            pose.popPose();
        }
        pose.popPose();
    }
}

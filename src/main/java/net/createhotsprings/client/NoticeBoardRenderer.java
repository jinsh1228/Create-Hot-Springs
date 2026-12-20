package net.createhotsprings.client;

import java.util.ArrayList;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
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
}

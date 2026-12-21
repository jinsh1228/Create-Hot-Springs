package net.createhotsprings.client;

import java.util.ArrayList;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.spring.SpringClassification;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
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
    private static final int VERMILION = 0x923526;

    private static final int[][] GRID = new int[][]{{0,0,216,216,0xfff7e9c6},{4,4,212,5,0xff916531},{4,211,212,212,0xff916531},
                {4,5,5,211,0xff916531},{211,5,212,211,0xff916531},{10,29,206,31,0xff663c24},
                {10,55,206,56,0xffad8860},{10,78,206,79,0xffad8860},{10,101,206,102,0xffad8860},
                {10,124,206,125,0xffad8860},{10,147,206,148,0xffad8860},{10,170,206,171,0xffad8860},
                {10,54,11,171,0xffad8860},{205,54,206,171,0xffad8860},{94,55,95,171,0xffad8860}};
    private static final String[] KEYS = {"sourceTemp", "waterTemp", "ph", "dissolved", "location"};
    private final java.util.Map<SpringWaterReading, Summary> summaries = new java.util.WeakHashMap<>();

    private record Summary(Component name, Component fullName, Component[] values) {
        static Summary of(SpringWaterReading data) {
            var spring = data.spring();
            var type = SpringClassification.of(spring);
            return new Summary(type.name(), type.fullName(), new Component[]{
                Component.literal(SpringReportScreen.number(spring.sourceKelvin() - 273.15) + " °C"),
                Component.literal(SpringReportScreen.number(data.kelvin() - 273.15) + " °C"),
                Component.literal(SpringReportScreen.number(spring.ph())),
                Component.literal(SpringReportScreen.number(type.dissolvedSolids()) + " mg/kg"),
                Component.literal(spring.chunkX() + " / " + spring.chunkZ())
            });
        }
    }

    private void report(NoticeBoardBlockEntity board, SpringWaterReading data, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(.5, .5, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-board.getBlockState().getValue(NoticeBoardBlock.FACING).toYRot()));
        pose.translate(-.375, .375, -.370);
        pose.scale(.75f / 216, -.75f / 216, .75f / 216);
        var paper = buffers.getBuffer(PAPER);
        var matrix = pose.last().pose();
        // The wall copy uses a compact grid. The full constituent list opens on use.
        for (int[] rule : GRID) {
            float z = rule == GRID[0] ? 0 : .4f;
            paper.addVertex(matrix,rule[0],rule[1],z).setColor(rule[4]).setUv(0,0).setLight(light);
            paper.addVertex(matrix,rule[0],rule[3],z).setColor(rule[4]).setUv(0,1).setLight(light);
            paper.addVertex(matrix,rule[2],rule[3],z).setColor(rule[4]).setUv(1,1).setLight(light);
            paper.addVertex(matrix,rule[2],rule[1],z).setColor(rule[4]).setUv(1,0).setLight(light);
        }
        pose.translate(0,0,.7);
        var type = summaries.computeIfAbsent(data, Summary::of);
        print(pose,buffers,light,SpringReportScreen.label("title"),108,12,189,1.45f,VERMILION);
        print(pose,buffers,light,type.name(),108,37,189,1.3f,INK);
        for (int i=0;i<KEYS.length;i++) {
            print(pose,buffers,light,SpringReportScreen.label(KEYS[i]),52,62+i*23,76,1.1f,INK);
            print(pose,buffers,light,type.values()[i],150,62+i*23,102,1.15f,INK);
        }
        print(pose,buffers,light,type.fullName(),108,178,190,1,INK);
        print(pose,buffers,light,SpringReportScreen.label("open"),108,194,185,1,VERMILION);
        pose.popPose();
    }

    private void print(PoseStack pose, MultiBufferSource buffers, int light, Component value, int x, int y,
            int width, float maxScale, int color) {
        pose.pushPose();
        int w = font.width(value);
        float scale = Math.min(maxScale, width / (float) Math.max(1, w));
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        font.drawInBatch(value, -w / 2f, 0, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }
}

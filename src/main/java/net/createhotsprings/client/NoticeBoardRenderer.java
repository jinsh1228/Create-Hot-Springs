package net.createhotsprings.client;

import java.util.ArrayList;

import net.createhotsprings.spring.Constituent;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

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
        if (board.getBlockState().getValue(NoticeBoardBlock.PART) == NoticeBoardBlock.Part.RIGHT) {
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
    private static final int VERMILION = 0x923526;

    private static final RenderType PATTERN = RenderType.text(InventoryMenu.BLOCK_ATLAS);
    private static final Constituent[] IONS = {Constituent.SODIUM, Constituent.CALCIUM, Constituent.CHLORIDE,
        Constituent.HYDROGEN_CARBONATE, Constituent.SULFATE};

    @Override
    public AABB getRenderBoundingBox(NoticeBoardBlockEntity board) {
        var box = new AABB(board.getBlockPos());
        var state = board.getBlockState();
        if (state.getValue(NoticeBoardBlock.PART) == NoticeBoardBlock.Part.LEFT) {
            var side = state.getValue(NoticeBoardBlock.FACING).getCounterClockWise();
            return box.expandTowards(side.getStepX(), 0, side.getStepZ());
        }
        return box;
    }

    private static void rect(VertexConsumer out, Matrix4f matrix, int light, int x, int y, int endX, int endY,
            float z, int color) {
        out.addVertex(matrix, x, y, z).setColor(color).setUv(0, 0).setLight(light);
        out.addVertex(matrix, x, endY, z).setColor(color).setUv(0, 1).setLight(light);
        out.addVertex(matrix, endX, endY, z).setColor(color).setUv(1, 1).setLight(light);
        out.addVertex(matrix, endX, y, z).setColor(color).setUv(1, 0).setLight(light);
    }

    private static final String[] KEYS = {"sourceTemp", "waterTemp", "ph", "dissolved", "location"};
    private final java.util.Map<SpringWaterReading, Summary> summaries = new java.util.WeakHashMap<>();

    private record Summary(Component name, Component fullName, Component[] values, Component[] ions) {
        static Summary of(SpringWaterReading data) {
            var spring = data.spring();
            var type = SpringClassification.of(spring);
            Component[] ions = new Component[IONS.length];
            for (int i = 0; i < ions.length; i++) {
                float amount = spring.amount(IONS[i]);
                ions[i] = Component.literal(amount == 0 ? "–" : amount < .01 ? "<0.01" : SpringReportScreen.number(amount));
            }
            return new Summary(type.name(), type.fullName(), new Component[]{
                Component.literal(SpringReportScreen.number(spring.sourceKelvin() - 273.15) + " °C"),
                Component.literal(SpringReportScreen.number(data.kelvin() - 273.15) + " °C"),
                Component.literal(SpringReportScreen.number(spring.ph())),
                Component.literal(SpringReportScreen.number(type.dissolvedSolids()) + " mg/kg"),
                Component.literal(spring.chunkX() + " / " + spring.chunkZ())
            }, ions);
        }
    }

    private void report(NoticeBoardBlockEntity board, SpringWaterReading data, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(.5, .5, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-board.getBlockState().getValue(NoticeBoardBlock.FACING).toYRot()));
        boolean wide = board.getBlockState().getValue(NoticeBoardBlock.PART) == NoticeBoardBlock.Part.LEFT;
        float scale = (wide ? 1.875f : .875f) / 450;
        pose.translate(-.4375, 105 * scale, -.370);
        pose.scale(scale, -scale, scale);
        var matrix = pose.last().pose();
        var base = buffers.getBuffer(PAPER);
        rect(base, matrix, light, 0, 0, 450, 210, 0, 0xff643e25);
        rect(base, matrix, light, 3, 3, 447, 207, .15f, 0xffd7aa65);
        var pattern = board.background();
        if (!pattern.isAir()) {
            var sprite = SpringReportScreen.sprite(pattern);
            var tiles = sprite.wrap(buffers.getBuffer(PATTERN));
            rect(tiles, matrix, light, 5, 5, 225, 205, .3f, -1);
            rect(tiles, matrix, light, 225, 5, 445, 205, .3f, -1);
        }
        var paper = buffers.getBuffer(PAPER);
        int inset = pattern.isAir() ? 5 : 13;
        rect(paper, matrix, light, inset, inset, 450 - inset, 210 - inset, .5f, pattern.isAir() ? 0xfff7e9c6 : 0xbffff3d4);
        int rule = 0xff926638;
        rect(paper, matrix, light, 20, 40, 430, 42, .75f, rule);
        for (int i = 0; i <= 5; i++) {
            rect(paper, matrix, light, 20, 67 + i * 22, 430, 68 + i * 22, .75f, rule);
        }
        rect(paper, matrix, light, 224, 44, 225, 178, .75f, rule);
        rect(paper, matrix, light, 108, 67, 109, 178, .75f, rule);
        rect(paper, matrix, light, 360, 67, 361, 178, .75f, rule);
        pose.translate(0, 0, 1);
        var type = summaries.computeIfAbsent(data, Summary::of);
        print(pose, buffers, light, SpringReportScreen.label("title"), 225, 19, 398, 1.8f, VERMILION);
        print(pose, buffers, light, type.fullName(), 122, 50, 197, 1.2f, INK);
        print(pose, buffers, light, SpringReportScreen.label("ions"), 327, 50, 195, 1.25f, VERMILION);
        for (int i = 0; i < KEYS.length; i++) {
            int y = 74 + i * 22;
            print(pose, buffers, light, SpringReportScreen.label(KEYS[i]), 64, y, 81, 1.15f, INK);
            print(pose, buffers, light, type.values()[i], 166, y, 107, 1.15f, INK);
            var ion = Component.translatable("spring.create_hot_springs.constituent." + IONS[i].getSerializedName());
            print(pose, buffers, light, ion, 292, y, 129, 1.1f, INK);
            print(pose, buffers, light, type.ions()[i], 395, y, 64, 1.15f, INK);
        }
        print(pose, buffers, light, SpringReportScreen.label("open"), 225, 182, 395, 1.1f, VERMILION);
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

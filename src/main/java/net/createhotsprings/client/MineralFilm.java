package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Local coordinates in texels, with the outlet facing north. */
final class MineralFilm {
    private static final ResourceLocation[] MASK = {
        CreateHotSprings.id("block/mineral_film_1"), CreateHotSprings.id("block/mineral_film_2"),
        CreateHotSprings.id("block/mineral_film_3")
    };
    private final VertexConsumer out;
    private final TextureAtlasSprite sprite;
    private int light;
    private boolean mirrored;
    private final int color;

    private MineralFilm(MineralDeposit deposit, MultiBufferSource buffers, int light) {
        this.out = BathSpoutRenderer.translucent(buffers);
        this.sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(mask(deposit.stage()));
        this.light = light;
        this.color = tint(deposit);
    }

    static ResourceLocation mask(int stage) {
        return MASK[stage - 1];
    }

    static int tint(MineralDeposit deposit) {
        // Keep the wood grain and stone visible even under the heaviest scale.
        int alpha = Math.round(48 + 115 * deposit.strength());
        int rgb = deposit.color();
        int grey = ((rgb >> 16 & 255) + 2 * (rgb >> 8 & 255) + (rgb & 255)) / 4;
        int muted = net.minecraft.util.FastColor.ARGB32.lerp(.28f, rgb, grey * 0x010101);
        return (alpha << 24) | (muted & 0xffffff);
    }

    private void vertex(PoseStack.Pose p, float x, float y, float z, float u, float v, boolean top) {
        out.addVertex(p, x / 16, y / 16, z / 16).setColor(color).setUv(sprite.getU(mirrored ? 1 - u : u), sprite.getV(v))
            .setLight(light).setNormal(p, 0, top ? 1 : 0, top ? 0 : -1);
    }

    // Grow inward from the wet edge across the top, with short drips down its front.
    private void band(PoseStack.Pose p, float half, float z, float left, float right, float width, float drip) {
        if (width > 0) {
            vertex(p, -half, left + .035f, z, 0, 0, true);
            vertex(p, -half, left + .035f, z + width, 0, 1, true);
            vertex(p, half, right + .035f, z + width, 1, 1, true);
            vertex(p, half, right + .035f, z, 1, 0, true);
        }
        if (drip > 0) {
            vertex(p, -half, left - drip, z - .035f, 0, 1, false);
            vertex(p, -half, left, z - .035f, 0, 0, false);
            vertex(p, half, right, z - .035f, 1, 0, false);
            vertex(p, half, right - drip, z - .035f, 1, 1, false);
        }
    }

    private static void align(PoseStack pose, Direction facing) {
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
    }

    static void bath(BathSpoutBlockEntity bath, PoseStack pose, MultiBufferSource buffers, int light) {
        if (bath.deposit().stage() == 0 || bath.getLevel() == null || !bath.shape().whole()) {
            return;
        }
        var film = new MineralFilm(bath.deposit(), buffers, light);
        var origin = bath.getBlockPos();
        for (var edge : bath.spillEdges()) {
            var wall = edge.wall();
            if (edge.other() != null || !bath.getLevel().hasChunkAt(wall)
                    || !bath.getLevel().getBlockState(wall).isCollisionShapeFullBlock(bath.getLevel(), wall)) {
                continue;
            }
            pose.pushPose();
            pose.translate(wall.getX() - origin.getX(), wall.getY() - origin.getY(), wall.getZ() - origin.getZ());
            align(pose, edge.side().getOpposite());
            int seed = wall.hashCode() * 0x9e3779b9;
            film.mirrored = seed < 0;
            film.light = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(), wall.above());
            film.band(pose.last(), 8, -8, 16, 16, 4 + ((seed >>> 16) & 3), 6 + ((seed >>> 20) & 3));
            pose.popPose();
        }
        if (bath.getBlockState().is(net.createhotsprings.registry.HSBlocks.BATH_SPOUT.get())) {
            pose.pushPose();
            align(pose, bath.facing());
            film.light = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(), origin.above());
            film.band(pose.last(), 3, -12, 13, 13, 4, 3);
            pose.popPose();
        }
    }

    static void channel(ChannelEntity channel, PoseStack pose, MultiBufferSource buffers, int light) {
        if (channel.deposit().stage() == 0 || channel.gate() || channel.covered()) {
            return;
        }
        var film = new MineralFilm(channel.deposit(), buffers, light);
        pose.pushPose();
        align(pose, channel.facing());
        for (int sign = -1; sign <= 1; sign += 2) {
            if (!channel.slope() && FlumePorts.open(channel.getBlockState(), sign < 0 ? 2 : 4)) {
                continue;
            }
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90 * sign));
            float low = 9 + 16 * channel.outletOffset();
            float high = 9 + 16 * channel.inletOffset();
            film.mirrored = (channel.getBlockPos().hashCode() & 1) == 0;
            film.band(pose.last(), 8, 5, sign < 0 ? low : high, sign < 0 ? high : low, 3, 7);
            pose.popPose();
        }
        pose.popPose();
    }

    static void nozzle(NozzleEntity nozzle, PoseStack pose, MultiBufferSource buffers, int light) {
        if (nozzle.deposit().stage() == 0) {
            return;
        }
        var film = new MineralFilm(nozzle.deposit(), buffers, light);
        pose.pushPose();
        align(pose, nozzle.facing());
        if (nozzle.kind().diagonal()) {
            pose.mulPose(Axis.YP.rotationDegrees(-45));
            film.band(pose.last(), 2.5f, -8.52f, 3, 3, 4, 3);
        } else {
            boolean shower = nozzle.kind() == NozzleBlock.Kind.SHOWER;
            film.band(pose.last(), shower ? 3 : 5, -8, 2, 2, 6, 2);
            for (int side = -1; side <= 1; side += 2) {
                pose.pushPose();
                pose.translate(side * (shower ? 4 : 6.5) / 16, 0, 0);
                float h = shower ? 9 : 3;
                film.band(pose.last(), shower ? 1 : 1.5f, -8, h, h, 2, h);
                pose.popPose();
            }
        }
        pose.popPose();
    }
}

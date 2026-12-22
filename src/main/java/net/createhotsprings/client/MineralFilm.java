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
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;

/** Local coordinates in texels, with the outlet facing north. */
final class MineralFilm {
    private static final ResourceLocation[] MASK = {
        CreateHotSprings.id("block/mineral_film_1"), CreateHotSprings.id("block/mineral_film_2"),
        CreateHotSprings.id("block/mineral_film_3")
    };
    private static final ResourceLocation[] SCALE = textures("mineral_scale_", 6);
    private static final ResourceLocation[] SCALE_CORNER = textures("mineral_scale_corner_", 3);
    /** Blocks from the camera beyond which the stains on a rim are too small to see. */
    private static final double VIEW = 96;
    /** An even crust for whole faces; how thick it is comes from the colours of the corners. */
    static final ResourceLocation STAIN = CreateHotSprings.id("block/mineral_stain");
    private final VertexConsumer out;
    private TextureAtlasSprite sprite;
    private final TextureAtlasSprite stain;
    private final float spread;
    private int light;
    private boolean mirrored;
    private final int color;

    private MineralFilm(MineralDeposit deposit, MultiBufferSource buffers, int light) {
        this.out = BathSpoutRenderer.translucent(buffers);
        this.sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(mask(deposit.stage()));
        this.stain = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STAIN);
        this.spread = deposit.stage() / 3f;
        this.light = light;
        this.color = tint(deposit);
    }

    static ResourceLocation mask(int stage) {
        return MASK[stage - 1];
    }

    static int tint(MineralDeposit deposit) {
        // Keep the wood grain and stone visible even under the heaviest scale.
        int alpha = deposit.ancient() ? 225 : Math.round(48 + 115 * deposit.strength());
        int rgb = deposit.color();
        int grey = ((rgb >> 16 & 255) + 2 * (rgb >> 8 & 255) + (rgb & 255)) / 4;
        int muted = net.minecraft.util.FastColor.ARGB32.lerp(.28f, rgb, grey * 0x010101);
        return (alpha << 24) | (muted & 0xffffff);
    }

    private void vertex(PoseStack.Pose p, float x, float y, float z, float u, float v, boolean top) {
        out.addVertex(p, x / 16, y / 16, z / 16).setColor(color).setUv(sprite.getU(mirrored ? 1 - u : u), sprite.getV(v))
            .setLight(light).setNormal(p, 0, top ? 1 : 0, top ? 0 : -1);
    }

    /** A corner of the crust: a place in texels, where it reads the crust and how thick that is there. */
    private void corner(PoseStack.Pose p, float x, float y, float z, float u, float v, float thick, boolean top) {
        int alpha = Math.round((color >>> 24) * Mth.clamp(thick, 0, 1));
        out.addVertex(p, x / 16, y / 16, z / 16).setColor(alpha << 24 | color & 0xffffff).setUv(stain.getU(u), stain.getV(v))
            .setLight(light).setNormal(p, 0, top ? 1 : 0, top ? 0 : -1);
    }

    /** Down a wall facing north, from its height at either end to the foot, thinning from one thickness to the other. */
    private void wall(PoseStack.Pose p, float half, float z, float left, float right, float leftFoot, float rightFoot, float head, float foot,
            float leftUneven, float rightUneven) {
        float u0 = .5f - half / 16;
        float u1 = .5f + half / 16;
        float deep = Math.min(1, Math.max(left - leftFoot, right - rightFoot) / 16);
        corner(p, -half, leftFoot, z - .035f, u0, deep, foot * leftUneven, false);
        corner(p, -half, left, z - .035f, u0, 0, head * leftUneven, false);
        corner(p, half, right, z - .035f, u1, 0, head * rightUneven, false);
        corner(p, half, rightFoot, z - .035f, u1, deep, foot * rightUneven, false);
    }

    /** Across a floor away from the foot of a wall. */
    private void floor(PoseStack.Pose p, float half, float z, float left, float right, float width, float near, float far, float leftUneven,
            float rightUneven) {
        float u0 = .5f - half / 16;
        float u1 = .5f + half / 16;
        corner(p, -half, left + .035f, z - width, u0, width / 16, far * leftUneven, true);
        corner(p, -half, left + .035f, z, u0, 0, near * leftUneven, true);
        corner(p, half, right + .035f, z, u1, 0, near * rightUneven, true);
        corner(p, half, right + .035f, z - width, u1, width / 16, far * rightUneven, true);
    }

    /** How the crust thickens and thins along an edge: a function of the place, so that neighbouring blocks join up. */
    private static float uneven(double x, double y, double z) {
        return (float) (.55 + .75 * StreamFilm.noise(x * .8, y * .5, z * .8));
    }

    // Grow inward from the wet edge across the top, and cover the front below it.
    private void band(PoseStack.Pose p, float half, float z, float left, float right, float width, float drip) {
        if (width > 0) {
            vertex(p, -half, left + .035f, z, 0, 0, true);
            vertex(p, -half, left + .035f, z + width, 0, 1, true);
            vertex(p, half, right + .035f, z + width, 1, 1, true);
            vertex(p, half, right + .035f, z, 1, 0, true);
        }
        if (drip > 0) {
            wall(p, half, z, left, right, left - drip, right - drip, 1, .35f + .4f * spread, 1, 1);
        }
    }

    private static ResourceLocation[] textures(String name, int count) {
        var textures = new ResourceLocation[count];
        for (int i = 0; i < count; i++) {
            textures[i] = CreateHotSprings.id("block/" + name + i);
        }
        return textures;
    }

    private void use(ResourceLocation[] variants, int seed) {
        sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(variants[Math.floorMod(seed, variants.length)]);
    }

    /** The scale of ages over the whole top of a rim block. The wall below it is covered like that of any other bath. */
    private void scale(PoseStack.Pose p, int seed) {
        use(SCALE, seed >>> 8);
        mirrored = (seed & 1) != 0;
        band(p, 8, -8, 16, 16, 16, 0);
    }

    /** The scale round an outside corner: {@code dx} and {@code dz} lead away from the water. */
    private void outsideCorner(PoseStack.Pose p, int dx, int dz, int seed) {
        use(SCALE_CORNER, seed >>> 8);
        mirrored = false;
        boolean turned = (seed & 1) != 0;
        for (int i = 0; i < 4; i++) {
            int x = i >> 1;
            int z = i == 1 || i == 2 ? 1 : 0;
            int u = dx > 0 ? x : 1 - x;
            int v = dz > 0 ? z : 1 - z;
            vertex(p, 16 * x, 16.035f, 16 * z, turned ? v : u, turned ? u : v, true);
        }
    }

    private static void align(PoseStack pose, Direction facing) {
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
    }

    /** Whether a wall of the bath gives the film a flat face to lie on. */
    private static boolean flat(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isCollisionShapeFullBlock(level, pos) || state.is(net.createhotsprings.registry.HSDecor.get("bath_boulder"));
    }

    static void bath(BathSpoutBlockEntity bath, PoseStack pose, MultiBufferSource buffers, int light) {
        if (bath.deposit().stage() == 0 || bath.getLevel() == null || !bath.shape().whole()) {
            return;
        }
        var film = new MineralFilm(bath.deposit(), buffers, light);
        var origin = bath.getBlockPos();
        var camera = bath.getLevel() == Minecraft.getInstance().level ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition() : null;
        for (var edge : bath.stainedEdges()) {
            var wall = edge.wall();
            if (camera != null && camera.distanceToSqr(wall.getX() + .5, wall.getY() + .5, wall.getZ() + .5) > VIEW * VIEW) {
                continue;
            }
            if (edge.other() != null && !bath.deposit().ancient() || !bath.getLevel().hasChunkAt(wall)
                    || !flat(bath.getLevel(), wall)) {
                continue;
            }
            pose.pushPose();
            pose.translate(wall.getX() - origin.getX(), wall.getY() - origin.getY(), wall.getZ() - origin.getZ());
            film.light = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(), wall.above());
            if (bath.deposit().ancient()) {
                int seed = (int) (net.minecraft.util.Mth.getSeed(wall) >>> 8) * 31 + edge.side().ordinal() * 0x51ed27;
                if (edge.other() != null) {
                    film.outsideCorner(pose.last(), edge.side().getStepX() + edge.other().getStepX(), edge.side().getStepZ() + edge.other().getStepZ(), seed);
                    pose.popPose();
                    continue;
                }
                align(pose, edge.side().getOpposite());
                film.scale(pose.last(), seed);
            } else {
                align(pose, edge.side().getOpposite());
                int seed = wall.hashCode() * 0x9e3779b9;
                film.mirrored = seed < 0;
                film.band(pose.last(), 8, -8, 16, 16, 4 + ((seed >>> 16) & 3), 0);
            }
            // Local -X is this way along the wall.
            var left = edge.side().getOpposite().getCounterClockWise();
            double cx = wall.getX() + .5;
            double cz = wall.getZ() + .5;
            float one = uneven(cx + left.getStepX() * .5, wall.getY(), cz + left.getStepZ() * .5);
            float two = uneven(cx - left.getStepX() * .5, wall.getY(), cz - left.getStepZ() * .5);
            var pool = wall.relative(edge.side().getOpposite());
            int depth = bath.shape().depthAt(pool.getX(), pool.getZ());
            film.light = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(), pool);
            for (int down = 0; down < depth; down++) {
                float head = 1 - (1 - .3f * film.spread) * down / depth;
                float foot = 1 - (1 - .3f * film.spread) * (down + 1) / depth;
                if (flat(bath.getLevel(), wall.below(down))) {
                    film.wall(pose.last(), 8, -8, 16 - 16 * down, 16 - 16 * down, -16 * down, -16 * down, head, foot, one, two);
                }
            }
            film.floor(pose.last(), 8, -8, 16 - 16 * depth, 16 - 16 * depth, 8 * film.spread, .45f, 0, one, two);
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
            float left = sign < 0 ? low : high;
            float right = sign < 0 ? high : low;
            film.band(pose.last(), 8, 5, left, right, 3, 7);
            film.floor(pose.last(), 8, 5, left - 7, right - 7, 5, .35f + .3f * film.spread, .25f * film.spread, 1, 1);
            pose.popPose();
        }
        pose.popPose();
    }

    static void nozzle(NozzleEntity nozzle, PoseStack pose, MultiBufferSource buffers, int light) {
        if (nozzle.deposit().stage() == 0 || nozzle.kind() == NozzleBlock.Kind.SEAT) {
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
            boolean rock = nozzle.kind() == NozzleBlock.Kind.ROCK;
            film.band(pose.last(), shower ? 3 : rock ? 4 : 5, -8, rock ? 4 : 2, rock ? 4 : 2, 6, rock ? 4 : 2);
            for (int side = -1; side <= 1 && !rock; side += 2) {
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

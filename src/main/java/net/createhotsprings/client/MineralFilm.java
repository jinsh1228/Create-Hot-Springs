package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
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
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;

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
    /** Clear of the surface close by, in texels. */
    private static final float LIFT = .035f;
    /** How much more with the square of the distance: what tells two depths apart grows coarser like that. */
    private static final float LIFT_AFAR = 4e-5f;
    /** Still below the water that runs over a rim. */
    private static final float MOST_LIFT = .3f;
    /**
     * The crust of baths. It writes no depth: the crusts of two baths, or of a bath and a river, may lie on one block, and whichever is drawn last
     * would else cut the other to pieces, differently in every frame.
     */
    static final RenderType BATH = RenderType.create("hot_spring_crust", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 65536, false, false,
        RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER)
            .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setOutputState(RenderStateShard.TRANSLUCENT_TARGET)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .createCompositeState(false));
    private float lift = LIFT;
    private final VertexConsumer out;
    private TextureAtlasSprite sprite;
    private final TextureAtlasSprite stain;
    private final float spread;
    private int light;
    private boolean mirrored;
    private final int color;

    private MineralFilm(VertexConsumer out, MineralDeposit deposit, int light) {
        this.out = out;
        this.sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(mask(deposit.stage()));
        this.stain = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STAIN);
        this.spread = deposit.stage() / 3f;
        this.light = light;
        this.color = tint(deposit);
    }

    /** Where to put the crust of a bath. */
    private static VertexConsumer bath(Level level, MultiBufferSource buffers) {
        return level == Minecraft.getInstance().level && !ShaderPacks.active() ? buffers.getBuffer(BATH) : ShaderWater.crust(level, buffers);
    }

    /** Lifts what is drawn next far enough off its surface to be told apart from it at that distance. */
    private void liftFor(Level level, double x, double y, double z) {
        if (level == Minecraft.getInstance().level) {
            double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z);
            lift = (float) Math.min(MOST_LIFT, LIFT + LIFT_AFAR * away);
        }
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
        corner(p, -half, leftFoot, z - lift, u0, deep, foot * leftUneven, false);
        corner(p, -half, left, z - lift, u0, 0, head * leftUneven, false);
        corner(p, half, right, z - lift, u1, 0, head * rightUneven, false);
        corner(p, half, rightFoot, z - lift, u1, deep, foot * rightUneven, false);
    }

    /** Across a floor away from the foot of a wall. Where another wall meets it at an end, the two share the corner along its diagonal. */
    private void floor(PoseStack.Pose p, float half, float z, float left, float right, float width, float near, float far, float leftUneven,
            float rightUneven, boolean leftMeets, boolean rightMeets) {
        float u0 = .5f - half / 16;
        float u1 = .5f + half / 16;
        float leftCut = leftMeets ? width : 0;
        float rightCut = rightMeets ? width : 0;
        corner(p, -half + leftCut, left + lift, z - width, u0 + leftCut / 16, width / 16, far * leftUneven, true);
        corner(p, -half, left + lift, z, u0, 0, near * leftUneven, true);
        corner(p, half, right + lift, z, u1, 0, near * rightUneven, true);
        corner(p, half - rightCut, right + lift, z - width, u1 - rightCut / 16, width / 16, far * rightUneven, true);
    }

    /** How the crust thickens and thins along an edge: a function of the place, so that neighbouring blocks join up. */
    static float uneven(double x, double y, double z) {
        return (float) (.55 + .75 * StreamFilm.noise(x * .8, y * .5, z * .8));
    }

    // Grow inward from the wet edge across the top, and cover the front below it.
    private void band(PoseStack.Pose p, float half, float z, float left, float right, float width, float drip) {
        if (width > 0) {
            vertex(p, -half, left + lift, z, 0, 0, true);
            vertex(p, -half, left + lift, z + width, 0, 1, true);
            vertex(p, half, right + lift, z + width, 1, 1, true);
            vertex(p, half, right + lift, z, 1, 0, true);
        }
        if (drip > 0) {
            wall(p, half, z, left, right, left - drip, right - drip, 1, .35f + .4f * spread, 1, 1);
        }
    }

    /** The crust on top of a wall block, growing in from its wet edge. With more sides of the block wet, each has what lies nearest to it. */
    private void top(PoseStack.Pose p, float width, BathView.Stain stain) {
        float deep = Math.min(width, stain.topBehind || stain.topLeft && stain.topRight ? 8 : 16);
        float left = stain.topLeft ? deep : 0;
        float right = stain.topRight ? deep : 0;
        float v = deep / width;
        // Where the two inner corners meet, the quad is a triangle. A shader pack finds no way across the texture from three corners of which
        // two are one, and paints it black: the quad then starts at another corner.
        boolean pointed = left + right >= 16;
        if (pointed) {
            vertex(p, 8, 16 + lift, -8, 1, 0, true);
        }
        vertex(p, -8, 16 + lift, -8, 0, 0, true);
        vertex(p, -8 + left, 16 + lift, -8 + deep, left / 16, v, true);
        vertex(p, 8 - right, 16 + lift, -8 + deep, 1 - right / 16, v, true);
        if (!pointed) {
            vertex(p, 8, 16 + lift, -8, 1, 0, true);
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
    private void scale(PoseStack.Pose p, int seed, BathView.Stain stain) {
        use(SCALE, seed >>> 8);
        mirrored = (seed & 1) != 0;
        top(p, 16, stain);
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
            vertex(p, 16 * x, 16 + lift, 16 * z, turned ? v : u, turned ? u : v, true);
        }
    }

    private static void align(PoseStack pose, Direction facing) {
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
    }

    /** Whether a wall of the bath gives the film a flat face to lie on. */
    static boolean flat(Level level, net.minecraft.core.BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isCollisionShapeFullBlock(level, pos) || state.is(net.createhotsprings.registry.HSDecor.get("bath_boulder"));
    }

    static void bath(BathSpoutBlockEntity bath, PoseStack pose, MultiBufferSource buffers, int light) {
        if (bath.deposit().stage() == 0 || bath.getLevel() == null || !bath.shape().whole()) {
            return;
        }
        if (bath.getLevel() == Minecraft.getInstance().level && !ShaderPacks.active() && WaterBuffer.fits(pose.last())) {
            var kept = BathView.of(bath).crust;
            var deposit = bath.deposit();
            long look = (long) tint(deposit) << 8 | deposit.stage() << 1 | (deposit.ancient() ? 1 : 0);
            long now = net.minecraft.Util.getMillis();
            if (kept.lost() || now >= kept.next || look != kept.look || bath.shape() != kept.shape) {
                // The lifts and the light change slowly, and what is far off is looked at less often.
                var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                kept.next = now + (bath.shape().bounds().distanceToSqr(eye) < 40 * 40 ? ChannelEntity.LOOK_AGAIN : 1000);
                kept.look = look;
                kept.shape = bath.shape();
                bath(bath, new PoseStack(), new MineralFilm(kept.water.fill(), deposit, light));
                kept.water.filled(null, 0);
            }
            WorldWater.crust(kept.water, pose.last());
            return;
        }
        bath(bath, pose, new MineralFilm(bath(bath.getLevel(), buffers), bath.deposit(), light));
    }

    /** The crust of a bath as it was last worked out. */
    static final class Kept {
        private final WaterBuffer water = new WaterBuffer(0);
        private long look;
        private net.createhotsprings.bath.BathShape shape;
        private long next;

        boolean lost() {
            return water.lost();
        }
    }

    private static void bath(BathSpoutBlockEntity bath, PoseStack pose, MineralFilm film) {
        var origin = bath.getBlockPos();
        var camera = bath.getLevel() == Minecraft.getInstance().level ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition() : null;
        var view = BathView.of(bath);
        var edges = bath.stainedEdges();
        for (int i = 0; i < edges.size(); i++) {
            var edge = edges.get(i);
            var wall = edge.wall();
            if (camera != null && camera.distanceToSqr(wall.getX() + .5, wall.getY() + .5, wall.getZ() + .5) > VIEW * VIEW) {
                continue;
            }
            if (edge.other() != null && !bath.deposit().ancient()) {
                continue;
            }
            var stain = view.stain(bath, edges, i);
            if (stain.flat == 0 || edge.other() != null && stain.topCovered) {
                continue;
            }
            film.liftFor(bath.getLevel(), wall.getX() + .5, wall.getY() + .5, wall.getZ() + .5);
            pose.pushPose();
            pose.translate(wall.getX() - origin.getX(), wall.getY() - origin.getY(), wall.getZ() - origin.getZ());
            film.light = stain.topLight;
            if (bath.deposit().ancient()) {
                int seed = (int) (net.minecraft.util.Mth.getSeed(wall) >>> 8) * 31 + edge.side().ordinal() * 0x51ed27;
                if (edge.other() != null) {
                    film.outsideCorner(pose.last(), edge.side().getStepX() + edge.other().getStepX(), edge.side().getStepZ() + edge.other().getStepZ(), seed);
                    pose.popPose();
                    continue;
                }
                align(pose, edge.side().getOpposite());
                film.scale(pose.last(), seed, stain);
            } else {
                align(pose, edge.side().getOpposite());
                int seed = wall.hashCode() * 0x9e3779b9;
                film.mirrored = seed < 0;
                film.top(pose.last(), 4 + ((seed >>> 16) & 3), stain);
            }
            // Local -X is to the left along the wall.
            float one = stain.left;
            float two = stain.right;
            int depth = stain.depth;
            film.light = stain.poolLight;
            for (int down = 0; down < depth; down++) {
                float head = 1 - (1 - .3f * film.spread) * down / depth;
                float foot = 1 - (1 - .3f * film.spread) * (down + 1) / depth;
                if ((stain.flat >> down & 1) != 0) {
                    film.wall(pose.last(), 8, -8, 16 - 16 * down, 16 - 16 * down, -16 * down, -16 * down, head, foot, one, two);
                }
            }
            film.floor(pose.last(), 8, -8, 16 - 16 * depth, 16 - 16 * depth, 8 * film.spread, .45f, 0, one, two,
                stain.floorLeft, stain.floorRight);
            pose.popPose();
        }
        if (bath.getBlockState().is(net.createhotsprings.registry.HSBlocks.BATH_SPOUT.get())) {
            pose.pushPose();
            align(pose, bath.facing());
            film.light = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(), origin.above());
            film.liftFor(bath.getLevel(), origin.getX() + .5, origin.getY() + .5, origin.getZ() + .5);
            film.band(pose.last(), 3, -12, 13, 13, 4, 3);
            pose.popPose();
        }
    }

    static void channel(ChannelEntity channel, PoseStack pose, MultiBufferSource buffers, int light) {
        if (channel.deposit().stage() == 0 || channel.gate() || channel.covered()) {
            return;
        }
        var film = new MineralFilm(ShaderWater.crust(channel.getLevel(), buffers), channel.deposit(), light);
        var at = channel.getBlockPos();
        film.liftFor(channel.getLevel(), at.getX() + .5, at.getY() + .5, at.getZ() + .5);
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
            film.floor(pose.last(), 8, 5, left - 7, right - 7, 5, .35f + .3f * film.spread, .25f * film.spread, 1, 1, false, false);
            pose.popPose();
        }
        pose.popPose();
    }

    static void nozzle(NozzleEntity nozzle, PoseStack pose, MultiBufferSource buffers, int light) {
        if (nozzle.deposit().stage() == 0 || nozzle.kind() == NozzleBlock.Kind.SEAT) {
            return;
        }
        var film = new MineralFilm(ShaderWater.crust(nozzle.getLevel(), buffers), nozzle.deposit(), light);
        var at = nozzle.getBlockPos();
        film.liftFor(nozzle.getLevel(), at.getX() + .5, at.getY() + .5, at.getZ() + .5);
        pose.pushPose();
        align(pose, nozzle.facing());
        if (nozzle.kind().diagonal()) {
            pose.mulPose(Axis.YP.rotationDegrees(-45));
            film.band(pose.last(), 2.5f, -8.52f, 3, 3, 4, 3);
        } else if (nozzle.kind() == NozzleBlock.Kind.MASU) {
            film.band(pose.last(), 4, -8, 5, 5, 4, 2);
        } else if (nozzle.kind() == NozzleBlock.Kind.LOG) {
            film.band(pose.last(), 3, -8, 4, 4, 7, 3);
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

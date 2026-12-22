package net.createhotsprings.client;

import net.minecraft.world.level.block.state.BlockState;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import org.joml.Vector3f;
import java.util.function.Function;

import javax.annotation.Nullable;

import net.createhotsprings.flow.FlumePorts;
import net.createhotsprings.flow.FlumeWood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local -Z is downstream. A vanilla flowing-water sprite spans two metres in each direction. */
public final class ChannelRenderer implements BlockEntityRenderer<ChannelEntity> {
    static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    static final ResourceLocation CASCADE = net.createhotsprings.CreateHotSprings.id("block/thermal_cascade");
    private static final ResourceLocation DEPOSIT = net.createhotsprings.CreateHotSprings.id("block/yunohana_crust");
    static final ResourceLocation FOAM = ResourceLocation.withDefaultNamespace("block/water_still");

    public ChannelRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(ChannelEntity channel, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MineralFilm.channel(channel, pose, buffers, light);
        if (channel.gate()) {
            GateWater.fluids(channel, pose.last(), buffers, light);
        }
        if (!channel.covered() && channel.depositFraction() == 0 && channel.amount() == 0 && channel.flow() == 0) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        if (channel.covered()) {
            renderLid(channel, pose, buffers.getBuffer(RenderType.solid()), atlas, light);
        }
        if (channel.depositFraction() > 0 && !channel.slope()) {
            crust(channel, atlas.apply(DEPOSIT)).draw(pose.last(), buffers.getBuffer(RenderType.solid()), light);
        }
        if (channel.amount() == 0 && channel.flow() == 0) {
            return;
        }
        var water = atlas.apply(FLOW);
        var out = channel.getLevel() == Minecraft.getInstance().level ? buffers.getBuffer(RenderType.translucent())
            : BathSpoutRenderer.translucent(buffers);
        var facing = channel.facing();
        float time = (channel.getLevel().getGameTime() % 2000 + partial) / 20f;
        float width = width(channel);
        float y = depth(channel);
        int color = churned(channel.waterColor(), channel.flow(), channel.grade());
        pose.pushPose();
        pose.translate(.5, 0, .5);
        if (channel.slope()) {
            if (!channel.covered()) {
                run(pose, out, atlas.apply(CASCADE), light, color, facing, .5f, y + channel.inletOffset(), -.5f, y + channel.outletOffset(), width);
            }
            y += channel.outletOffset();
        } else if (!channel.covered()) {
            surface(channel, pose.last(), out, atlas.apply(FOAM), light, width, y);
        }
        if (channel.spillRate() > 0) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
            float phase = time + (channel.getBlockPos().asLong() & 255) * .17f;
            // Over both side walls, and over the end wall too where the front is closed.
            // A sloped flume spills only over its lower (front) end.
            boolean closedFront = !channel.slope() && !FlumePorts.open(channel.getBlockState(), 1);
            for (int sign = -1; sign <= 1; sign++) {
                if (channel.slope() ? sign != 0 : sign == 0 && !closedFront) {
                    continue;
                }
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(-90 * sign));
                var toward = sign < 0 ? facing.getCounterClockWise() : sign > 0 ? facing.getClockWise() : facing;
                float drop = channel.spillDrop(toward, channel.getBlockPos().getY() + y + .02);
                overflow(pose.last(), out, water, atlas.apply(FOAM), light, color, y, phase, sign, channel.spillRate(), drop);
                pose.popPose();
            }
            pose.popPose();
        }
        for (int i = 0; i < 3; i++) {
            int drop = channel.fall(i);
            if (drop < 0 || !FlumePorts.open(channel.getBlockState(), 1 << i)) {
                continue;
            }
            var side = switch (i) {
                case 1 -> facing.getCounterClockWise();
                case 2 -> facing.getClockWise();
                default -> facing;
            };
            if (drop > 0) {
                var impact = channel.getBlockPos().relative(side).below(drop);
                float bottom = .19f - drop;
                float landed = channel.surface(i);
                if (!Float.isNaN(landed)) {
                    // The water of the bath or the ground the stream lands on, as the server found it: the stream stops there and splashes.
                    bottom = landed - channel.getBlockPos().getY() - .03f;
                } else if (channel.getLevel().getBlockEntity(impact) instanceof BathSpoutBlockEntity bath && bath.shape().whole()) {
                    bottom = (float) (bath.shape().surface(bath.water().amount()) - channel.getBlockPos().getY()) - .035f;
                }
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
                cascade(pose.last(), out, atlas.apply(CASCADE), light, channel.outgoingColor(), y, bottom,
                    channel.inletOffset() - channel.outletOffset(), width, channel.flow(), lip(channel, side, light, color, atlas));
                pose.popPose();
                float away = .5f + ChannelEntity.fallReach(channel.flow(), y - bottom, channel.inletOffset() - channel.outletOffset());
                var at = channel.getBlockPos();
                pose.pushPose();
                pose.translate(-.5, 0, -.5);
                JetFoot.land(channel, i, new Vec3(at.getX() + .5 + side.getStepX() * away, at.getY() + bottom + .03,
                    at.getZ() + .5 + side.getStepZ() * away), side.getStepX(), side.getStepZ(), width,
                    ChannelEffects.jetForce(y - bottom, channel.flow(), width), pose, buffers);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    /**
     * The lid is boards of the flume's own wood, laid along the water, with two battens of the unstripped log across them. The wood is the
     * flume block's, so a lid on a birch flume is birch and the same lid on a dark oak flume is dark oak. It slopes with the flume.
     */
    private static void renderLid(ChannelEntity channel, PoseStack pose, VertexConsumer out, Function<ResourceLocation, TextureAtlasSprite> atlas, int light) {
        var wood = channel.getBlockState().getBlock() instanceof ChannelBlock block ? block.wood() : FlumeWood.SPRUCE;
        var boards = atlas.apply(wood.planksTexture());
        var batten = atlas.apply(wood.barkTexture());
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - channel.facing().toYRot()));
        var p = pose.last();
        float high = .625f + channel.inletOffset();
        float low = .625f + channel.outletOffset();
        float thickness = .0625f;
        // The boards run along the water: the sprite is turned so that its u axis is the flow and its v axis the width.
        turnedQuad(p, out, boards, light, SHADE_TOP,
            -.5f, high, .5f, .5f, high, .5f, .5f, low, -.5f, -.5f, low, -.5f);
        turnedQuad(p, out, boards, light, SHADE_BOTTOM,
            -.5f, low - thickness, -.5f, .5f, low - thickness, -.5f, .5f, high - thickness, .5f, -.5f, high - thickness, .5f);
        lidQuad(p, out, boards, light, SHADE_SIDE, 1, thickness,
            .5f, high, .5f, -.5f, high, .5f, -.5f, high - thickness, .5f, .5f, high - thickness, .5f);
        lidQuad(p, out, boards, light, SHADE_SIDE, 1, thickness,
            -.5f, low, -.5f, .5f, low, -.5f, .5f, low - thickness, -.5f, -.5f, low - thickness, -.5f);
        lidQuad(p, out, boards, light, SHADE_SIDE, 1, thickness,
            -.5f, high, .5f, -.5f, low, -.5f, -.5f, low - thickness, -.5f, -.5f, high - thickness, .5f);
        lidQuad(p, out, boards, light, SHADE_SIDE, 1, thickness,
            .5f, low, -.5f, .5f, high, .5f, .5f, high - thickness, .5f, .5f, low - thickness, -.5f);
        // Two battens, each three pixels wide and a pixel high, at two and eleven pixels from the upstream edge.
        for (float start : new float[] {2 / 16f, 11 / 16f}) {
            float end = start + 3 / 16f;
            float rise = high - low;
            float y0 = high - start * rise;
            float y1 = high - end * rise;
            float z0 = .5f - start;
            float z1 = .5f - end;
            float lift = .0625f;
            lidQuad(p, out, batten, light, SHADE_TOP, 1, 3 / 16f,
                -.5f, y0 + lift, z0, .5f, y0 + lift, z0, .5f, y1 + lift, z1, -.5f, y1 + lift, z1);
            lidQuad(p, out, batten, light, SHADE_SIDE, 1, lift,
                .5f, y0 + lift, z0, -.5f, y0 + lift, z0, -.5f, y0, z0, .5f, y0, z0);
            lidQuad(p, out, batten, light, SHADE_SIDE, 1, lift,
                -.5f, y1 + lift, z1, .5f, y1 + lift, z1, .5f, y1, z1, -.5f, y1, z1);
            lidQuad(p, out, batten, light, SHADE_SIDE, 3 / 16f, lift,
                -.5f, y0 + lift, z0, -.5f, y1 + lift, z1, -.5f, y1, z1, -.5f, y0, z0);
            lidQuad(p, out, batten, light, SHADE_SIDE, 3 / 16f, lift,
                .5f, y1 + lift, z1, .5f, y0 + lift, z0, .5f, y0, z0, .5f, y1, z1);
        }
        pose.popPose();
    }

    private record Crust(BlockState state, float grown, TextureAtlasSprite sprite, Mesh mesh) { }

    private static Mesh crust(ChannelEntity channel, TextureAtlasSprite sprite) {
        if (channel.drawnCrust instanceof Crust known && known.state() == channel.getBlockState() && known.grown() == channel.depositFraction()
                && known.sprite() == sprite) {
            return known.mesh();
        }
        var mesh = new Mesh();
        deposit(channel, new PoseStack().last(), mesh, sprite, 0);
        channel.drawnCrust = new Crust(channel.getBlockState(), channel.depositFraction(), sprite, mesh);
        return mesh;
    }

    /**
     * Yunohana on the floor of the flume, grown outward from the walls: the floor is cut into two-pixel cells, those along the walls fill first
     * and the crust creeps toward the middle as the deposit grows, each cell a little higher than its neighbours by a fixed pseudo-random
     * amount so that the mass is lumpy. Every open arm of the flume (a branch, a side inlet) is part of the floor, so a fork is crusted all over.
     */
    private static void deposit(ChannelEntity channel, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light) {
        var state = channel.getBlockState();
        var front = channel.facing();
        // The smallest piece of crust is 2×2 pixels, so the grid is 8×8 cells, indexed [x][z] in block space: the centre is cells 2..5, and an open
        // arm adds the two cells beyond it on that side.
        final int g = 8;
        boolean[][] floor = new boolean[g][g];
        for (int x = 2; x <= 5; x++) {
            for (int z = 2; z <= 5; z++) {
                floor[x][z] = true;
            }
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            int bit = side == front ? 1 : side == front.getCounterClockWise() ? 2 : side == front.getClockWise() ? 4 : 8;
            if (!FlumePorts.open(state, bit)) {
                continue;
            }
            for (int a = 2; a <= 5; a++) {
                for (int d = 0; d < 2; d++) {
                    int x = side.getAxis() == Direction.Axis.X ? (side.getStepX() > 0 ? 6 + d : 1 - d) : a;
                    int z = side.getAxis() == Direction.Axis.Z ? (side.getStepZ() > 0 ? 6 + d : 1 - d) : a;
                    floor[x][z] = true;
                }
            }
        }
        // How far each cell is from a wall: 0 beside one, up to 2 toward the middle of the open floor.
        int[][] depth = new int[g][g];
        for (int x = 0; x < g; x++) {
            for (int z = 0; z < g; z++) {
                if (!floor[x][z]) {
                    continue;
                }
                int d = 2;
                for (int step = 1; step <= 2; step++) {
                    for (var side : Direction.Plane.HORIZONTAL) {
                        int nx = x + side.getStepX() * step;
                        int nz = z + side.getStepZ() * step;
                        if (nx >= 0 && nx < g && nz >= 0 && nz < g && !floor[nx][nz]) {
                            d = Math.min(d, step - 1);
                        }
                    }
                }
                depth[x][z] = d;
            }
        }
        float grown = channel.depositFraction() * 3.4f;
        int[][] height = new int[g][g];
        long seed = channel.getBlockPos().asLong();
        for (int x = 0; x < g; x++) {
            for (int z = 0; z < g; z++) {
                if (!floor[x][z]) {
                    continue;
                }
                long h = (seed ^ (x * 73856093L) ^ (z * 19349663L)) * 0x9E3779B97F4A7C15L;
                float noise = ((h >>> 33) & 1023) / 1023f;
                float reach = grown - (depth[x][z] * 0.9f + noise * 1.1f);
                // Whole two-pixel steps: the crust is two to eight pixels high.
                height[x][z] = reach <= 0 ? 0 : Math.min(4, 1 + (int) (reach * 2f + noise)) * 2;
            }
        }
        float base = 2f;
        float low = base / 16;
        for (int x = 0; x < g; x++) {
            for (int z = 0; z < g; z++) {
                if (height[x][z] <= 0) {
                    continue;
                }
                float top = (base + height[x][z]) / 16;
                // Each four-pixel cell takes an irregular one of four yellow-white tones, whatever its height, so the crust has no regular pattern.
                long mix = (seed ^ (x * 83492791L) ^ (z * 2654435761L)) * 0x9E3779B97F4A7C15L;
                int tone = 238 + (int) ((mix >>> 40) % 2) * 8;
                int topColor = 0xff000000 | tone << 16 | tone << 8 | tone;
                float x0 = x / (float) g;
                float x1 = (x + 1) / (float) g;
                float z0 = z / (float) g;
                float z1 = (z + 1) / (float) g;
                // The texture is laid over the block at one texel to the pixel, so the crust is drawn at the flume's own pixel size,
                // and each 2×2-pixel cell shows its own four texels.
                quad(p, out, sprite, light, topColor, x0, top, z0, x0, z0, x0, top, z1, x0, z1, x1, top, z1, x1, z1, x1, top, z0, x1, z0);
                int side = shadeColor(topColor, .75f);
                if (x == 0 || height[x - 1][z] < height[x][z]) {
                    float nb = x == 0 ? low : (base + height[x - 1][z]) / 16;
                    quad(p, out, sprite, light, side, x0, top, z1, z1, 1 - top, x0, top, z0, z0, 1 - top, x0, nb, z0, z0, 1 - nb, x0, nb, z1, z1, 1 - nb);
                }
                if (x == g - 1 || height[x + 1][z] < height[x][z]) {
                    float nb = x == g - 1 ? low : (base + height[x + 1][z]) / 16;
                    quad(p, out, sprite, light, side, x1, top, z0, z0, 1 - top, x1, top, z1, z1, 1 - top, x1, nb, z1, z1, 1 - nb, x1, nb, z0, z0, 1 - nb);
                }
                if (z == 0 || height[x][z - 1] < height[x][z]) {
                    float nb = z == 0 ? low : (base + height[x][z - 1]) / 16;
                    quad(p, out, sprite, light, side, x0, top, z0, x0, 1 - top, x1, top, z0, x1, 1 - top, x1, nb, z0, x1, 1 - nb, x0, nb, z0, x0, 1 - nb);
                }
                if (z == g - 1 || height[x][z + 1] < height[x][z]) {
                    float nb = z == g - 1 ? low : (base + height[x][z + 1]) / 16;
                    quad(p, out, sprite, light, side, x1, top, z1, x1, 1 - top, x0, top, z1, x0, 1 - top, x0, nb, z1, x0, 1 - nb, x1, nb, z1, x1, 1 - nb);
                }
            }
        }
    }

    private static int shadeColor(int color, float shade) {
        int r = Math.round((color >> 16 & 255) * shade);
        int g = Math.round((color >> 8 & 255) * shade);
        int b = Math.round((color & 255) * shade);
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    /** One quad; each vertex is a position and the place in the sprite it reads, as fractions of the sprite's width and height. */
    private static void quad(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int color,
        float ax, float ay, float az, float au, float av, float bx, float by, float bz, float bu, float bv,
        float cx, float cy, float cz, float cu, float cv, float dx, float dy, float dz, float du, float dv) {
        out.addVertex(p, ax, ay, az).setColor(color).setUv(sprite.getU(au), sprite.getV(av)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, bx, by, bz).setColor(color).setUv(sprite.getU(bu), sprite.getV(bv)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, cx, cy, cz).setColor(color).setUv(sprite.getU(cu), sprite.getV(cv)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, dx, dy, dz).setColor(color).setUv(sprite.getU(du), sprite.getV(dv)).setLight(light).setNormal(p, 0, 1, 0);
    }

    private static final float SHADE_TOP = 1f;
    private static final float SHADE_SIDE = .8f;
    private static final float SHADE_BOTTOM = .55f;

    /** One lid quad. The sprite is read from its corner across {@code width} of its width and down {@code height} of its height. */
    private static void lidQuad(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, float shade,
        float width, float height,
        float ax, float ay, float az, float bx, float by, float bz,
        float cx, float cy, float cz, float dx, float dy, float dz) {
        int color = shaded(shade);
        out.addVertex(p, ax, ay, az).setColor(color).setUv(sprite.getU(0), sprite.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, bx, by, bz).setColor(color).setUv(sprite.getU(width), sprite.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, cx, cy, cz).setColor(color).setUv(sprite.getU(width), sprite.getV(height)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, dx, dy, dz).setColor(color).setUv(sprite.getU(0), sprite.getV(height)).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** A lid face with the sprite turned a quarter, so its boards run from the first edge (a to d) rather than across it. */
    private static void turnedQuad(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, float shade,
        float ax, float ay, float az, float bx, float by, float bz,
        float cx, float cy, float cz, float dx, float dy, float dz) {
        int color = shaded(shade);
        out.addVertex(p, ax, ay, az).setColor(color).setUv(sprite.getU(0), sprite.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, bx, by, bz).setColor(color).setUv(sprite.getU(0), sprite.getV(1)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, cx, cy, cz).setColor(color).setUv(sprite.getU(1), sprite.getV(1)).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, dx, dy, dz).setColor(color).setUv(sprite.getU(1), sprite.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** Solid blocks are lit without normals, so each face is darkened by hand to keep its edges readable. */
    private static int shaded(float shade) {
        int level = Math.round(255 * shade);
        return 0xff000000 | level << 16 | level << 8 | level;
    }

    static float spillReach(float volume, float drop) {
        return ChannelEntity.spillReach(volume, drop);
    }

    /**
     * Water running over the rim of the wall as a thin sheet: it swells at the lip, slides over the edge, then falls in a parabola, its width
     * broken into ribbons that surge and thin out the longer the fall, until it hits whatever lies {@code drop} blocks below and splashes.
     */
    static void overflow(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite water, TextureAtlasSprite foam,
        int light, int color, float y, float time, int side, int rate, float drop) {
        overflow(pose, out, water, foam, light, color, y, time, side, rate, drop, 0, false);
    }

    /** How strongly the surplus runs at {@code along} metres along a rim: smooth in the position, so neighbouring blocks join up, and uneven. */
    static float runoff(float along, float time) {
        // Waves that slosh along the rim at different speeds: the places where it spills glide smoothly, merge and part.
        float g = .5f * Mth.sin(along * 1.5f - time * .9f) + .3f * Mth.sin(along * 3.1f + time * .7f + 1.7f) + .2f * Mth.sin(along * 5.3f - time * 1.3f);
        return Mth.clamp(.75f + .9f * g, 0, 1.2f);
    }

    /**
     * With {@code varied}, the sheet's strength follows {@link #runoff} of {@code anchor} (the position along the rim in the world), so water
     * runs thicker in some stretches and thin or not at all in others, with no seam at the block edges.
     */
    static void overflow(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite water, TextureAtlasSprite foam,
        int light, int color, float y, float time, int side, int rate, float drop, float anchor, boolean varied) {
        float baseVolume = Mth.sqrt(Math.min(1, rate / 50f));
        float volume = baseVolume;
        float reach = spillReach(volume, drop);
        int lanes = 15;
        float film = 1 - Mth.clamp(drop / 1.5f, 0, 1);
        int steps = Math.max(film > 0 ? 16 : 0, Math.min(48, 8 + Mth.ceil(drop * 3)));
        for (int lane = 0; lane < lanes; lane++) {
            float across = (lane - (lanes - 1) / 2f) * .066f;
            float strength = varied ? runoff(anchor + across, time) : 1;
            if (strength < .08f) {
                continue;
            }
            if (varied) {
                volume = baseVolume * Math.min(1, strength);
                reach = spillReach(volume, drop);
            }
            float edge = 1 - Math.abs(across) / .5f;
            // One wave travels smoothly across the whole width, so neighbouring lanes rise and fall together and the sheet reads as a single flow.
            float phase = time * 3.4f + (anchor + across) * 4.5f + side * 1.1f;
            float surge = .5f + .5f * Mth.sin(phase);
            float half = .04f * (varied ? .55f + .45f * Math.min(1, strength) : 1);
            float thick = (.012f + .022f * volume) * (.75f + .25f * edge) * (.88f + .12f * surge);
            // The sheet swells just before the rim, then runs flat over the wall's top face.
            // A bath's water lies right up to the inner edge of the wall, so the sheet runs across the whole top of the wall without a gap.
            var a = new Section(across, y + .03f, varied ? .5f : -.27f, half, thick, 0);
            var lip = new Section(across, y + .02f, -.5f, half, thick, 0);
            overflowStrip(pose, out, water, foam, light, color, a, lip, 1, 0, 0);
            a = lip;
            for (int n = 1; n <= steps; n++) {
                float s = (float) n / steps;
                float pulse = Mth.sin(phase - s * 6);
                float y1 = y + .02f - drop * s * s;
                float tangent = 2 * drop * s / Math.max(.05f, reach);
                float inv = 1 / Mth.sqrt(1 + tangent * tangent);
                float fade = Math.max(drop > 3 ? Mth.clamp((s - .7f) / .3f, 0, 1) : 0, film * Mth.clamp((s - .45f) / .55f, 0, 1));
                float w = half * (1 + (.12f + .9f * film) * s) * (1 + .06f * pulse * s);
                var b = new Section(across * (1 + .5f * film * s) + (.012f + .03f * film) * Mth.sin(phase * .6f - s * 4) * s, y1, -.5f - reach * s, w, thick * (1 - .4f * s) * inv, -tangent * thick * inv);
                int tint = (color & 0xffffff) | (int) (Math.min(255, (color >>> 24) * (1 + .8f * film)) * (1 - .85f * fade)) << 24;
                overflowStrip(pose, out, water, foam, light, tint, a, b, 1 - s, pulse, fade);
                a = b;
            }
        }
        // Where it lands.
        reach = spillReach(baseVolume, drop);
        for (int k = -1; k <= 1; k++) {
            if (varied && runoff(anchor + k * .33f, time) < .3f) {
                continue;
            }
            pose.pose().translate(k * .22f, 0, 0);
            impact(pose, out, foam, light, color, y + .02f - drop, -.5f - reach, time + k * .37f, Math.max(2, rate / 3), drop);
            pose.pose().translate(-k * .22f, 0, 0);
        }
    }

    /**
     * The surplus of a brimful bath as one continuous, single-sided sheet of water, one block wide so neighbouring cells join up with no seam:
     * it lies flush over the whole top of the wall at the water level, rolls over the outer edge and either spreads over the floor close
     * below as a film or falls to the one deep below. Its height ripples with waves that depend on the position in the world, and it thins
     * out where the surplus runs less ({@link #runoff}) and towards its far end.
     */
    static void sheet(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite still, TextureAtlasSprite flow, int light, int color,
        float y, float time, int rate, float drop, float anchor) {
        float volume = Mth.sqrt(Math.min(1, rate / 50f));
        float reach = spillReach(volume, drop);
        float film = 1 - Mth.clamp(drop / 1.5f, 0, 1);
        // A deep fall does not leave the wall: the water clings to its outer face and runs down it, bulging a little, and spreads out only where it lands.
        float cling = Mth.clamp((drop - .5f) / .5f, 0, 1);
        float landing = .15f + .35f * volume;
        var sprite = film > .5f ? still : flow;
        int columns = 8;
        int steps = Math.max(film > 0 ? 18 : 0, Math.min(40, 10 + Mth.ceil(drop * 3)));
        int rows = steps + 3;
        // Thin enough to see the wall through it while it runs down.
        int baseAlpha = (int) Mth.lerp(film, 105, 225);
        var px = SHEET_X;
        var py = SHEET_Y;
        var pz = SHEET_Z;
        var pa = SHEET_ALPHA;
        var dist = SHEET_ALONG;
        for (int r = 0; r < rows; r++) {
            // Over the top of the wall (rows 0 to 2), then out and down.
            float s = r < 3 ? 0 : (float) (r - 2) / steps;
            // Lifted above the wall and the floor by more than the ripples are high, so that they never poke through it.
            float base = y + .03f - (r < 3 ? 0 : drop * Mth.lerp(cling, s * s, s));
            for (int c = 0; c <= columns; c++) {
                float x = -.5f + (float) c / columns;
                float world = anchor + x;
                float raw = Mth.clamp((runoff(world, time) - .02f) / .2f, 0, 1);
                // A film on the floor never breaks up: it only reaches farther where more runs and less where less does.
                float strength = Mth.lerp(film, raw, .7f + .3f * raw);
                float away = reach * s * Mth.lerp(film, 1, .85f + .15f * raw);
                float along = .03f + .05f * Mth.sin(Mth.PI * s) + landing * Mth.clamp((s - .88f) / .12f, 0, 1);
                float z = r < 3 ? .5f - r * .5f : -.5f - Mth.lerp(cling, away, along);
                dist[r][c] = .5f - z;
                float ripple = (.004f + .012f * film) * Mth.sin(world * 7 + dist[r][c] * 5 - time * 3.2f) * (r < 3 ? .5f : Math.min(1, s * 4));
                px[r][c] = x;
                py[r][c] = base + ripple * strength;
                pz[r][c] = z;
                float fade = film * Mth.clamp((s - .35f) / .65f, 0, 1);
                if (drop > 3) {
                    fade = Math.max(fade, Mth.clamp((s - .7f) / .3f, 0, 1));
                }
                pa[r][c] = strength * (1 - .9f * fade) * (r < 3 ? Math.min(1, .6f + strength) : 1);
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c <= columns; c++) {
                SHEET_COLOR[r][c] = (color & 0xffffff) | (int) (baseAlpha * pa[r][c]) << 24;
                SHEET_U[r][c] = sprite.getU((px[r][c] + .5f) / dist[rows - 1][c]);
                SHEET_V[r][c] = sprite.getV(dist[r][c] / dist[rows - 1][c]);
            }
        }
        pose.transformNormal(0, 1, 0, UP);
        for (int r = 0; r + 1 < rows; r++) {
            for (int c = 0; c < columns; c++) {
                // Seen from both sides.
                sheetCorner(pose, out, light, r, c);
                sheetCorner(pose, out, light, r, c + 1);
                sheetCorner(pose, out, light, r + 1, c + 1);
                sheetCorner(pose, out, light, r + 1, c);
                sheetCorner(pose, out, light, r + 1, c);
                sheetCorner(pose, out, light, r + 1, c + 1);
                sheetCorner(pose, out, light, r, c + 1);
                sheetCorner(pose, out, light, r, c);
            }
        }
        // Where a fall lands.
        if (film < .5f) {
            reach = Mth.lerp(cling, spillReach(volume, drop), .03f + landing);
            for (int k = -1; k <= 1; k++) {
                if (runoff(anchor + k * .33f, time) < .3f) {
                    continue;
                }
                pose.pose().translate(k * .3f, 0, 0);
                impact(pose, out, still, light, color, y + .02f - drop, -.5f - reach, time + k * .37f, Math.max(2, rate / 3), drop);
                pose.pose().translate(-k * .3f, 0, 0);
            }
        }
    }

    /** The most rows a sheet has. Reused on the render thread. */
    private static final int SHEET_ROWS = 43;
    private static final float[][] SHEET_X = new float[SHEET_ROWS][9];
    private static final float[][] SHEET_Y = new float[SHEET_ROWS][9];
    private static final float[][] SHEET_Z = new float[SHEET_ROWS][9];
    private static final float[][] SHEET_ALPHA = new float[SHEET_ROWS][9];
    private static final float[][] SHEET_ALONG = new float[SHEET_ROWS][9];
    private static final float[][] SHEET_U = new float[SHEET_ROWS][9];
    private static final float[][] SHEET_V = new float[SHEET_ROWS][9];
    private static final int[][] SHEET_COLOR = new int[SHEET_ROWS][9];
    private static final Vector3f UP = new Vector3f();

    private static void sheetCorner(PoseStack.Pose pose, VertexConsumer out, int light, int r, int c) {
        Mesh.vertex(pose.pose(), out, SHEET_X[r][c], SHEET_Y[r][c], SHEET_Z[r][c], SHEET_COLOR[r][c], SHEET_U[r][c], SHEET_V[r][c], light, UP);
    }

    private static void overflowStrip(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite water, TextureAtlasSprite foam, int light,
        int tint, Section a, Section b, float v, float pulse, float fade) {
        float to = v - .08f;
        strip(pose, out, water, light, tint, a, b, -1, 0, 1, 0, v, to);
        strip(pose, out, water, light, tint, a, b, 1, 0, 1, -2, v, to);
        strip(pose, out, water, light, tint, a, b, 1, -2, -1, -2, v, to);
        strip(pose, out, water, light, tint, a, b, -1, -2, -1, 0, v, to);
        int glint = 0xe8ffff | (int) ((40 + 36 * pulse) * (1 - fade)) << 24;
        strip(pose, out, foam, light, glint, a, b, -.9f, .08f, -.4f + .25f * pulse, .08f, v, to);
    }

    static float width(ChannelEntity part) {
        return part.flow() > 0 ? .3125f : .25f;
    }

    static float depth(ChannelEntity part) {
        if (part.spillRate() > 0) {
            return .56f;
        }
        if (part.gate()) {
            return Math.min(.39f, .11f + part.settingIndex() * .125f);
        }
        float running = .34f - .018f * part.grade() + Math.min(.10f, part.flow() * .002f);
        return Math.max(running, .55f * part.amount() / ChannelEntity.CAPACITY);
    }

    /** One central patch and non-overlapping arms. Each end is shared by the two adjacent channels.
     * Use a single world-aligned, repeating water tile, even at right-angle bends and forks. */
    private static void surface(ChannelEntity channel, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water,
        int light, float width, float y) {
        var state = channel.getBlockState();
        var front = channel.facing();
        var level = channel.getLevel();
        var pos = channel.getBlockPos();
        int tint = channel.waterColor();
        var tile = new Tile(water, (pos.getX() & 1) == 0 ? 1 : -1, (pos.getZ() & 1) == 0 ? 1 : -1);
        if (!channel.gate()) {
            vertex(p, out, tile, light, tint, -width, y, width);
            vertex(p, out, tile, light, tint, width, y, width);
            vertex(p, out, tile, light, tint, width, y, -width);
            vertex(p, out, tile, light, tint, -width, y, -width);
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            if (channel.gate() && side != front) {
                continue;
            }
            int index = side == front ? 0 : side == front.getCounterClockWise() ? 1 : side == front.getClockWise() ? 2 : -1;
            if (!FlumePorts.open(state, index < 0 ? 8 : 1 << index)) continue;
            boolean incoming = index < 0 || state.hasProperty(ChannelBlock.INCOMING_LEFT)
                && (index == 1 && state.getValue(ChannelBlock.INCOMING_LEFT)
                    || index == 2 && state.getValue(ChannelBlock.INCOMING_RIGHT));
            var next = pos.relative(side);
            var neighbor = level.getBlockEntity(next) instanceof ChannelEntity other ? other : null;
            boolean wet = neighbor != null && (neighbor.flow() > 0 || neighbor.amount() > 0);
            boolean outlet = index >= 0 && ((ChannelBlock.outputs(state) & (1 << index)) != 0
                || channel.gate() && index == 0);
            if (!incoming && (index < 0 || channel.fall(index) < 0 && !(outlet && wet && !channel.gate()))) {
                continue;
            }
            float rim = width;
            float edgeY = y;
            int edgeTint = tint;
            int edgeLight = light;
            if (wet && !neighbor.slope()) {
                // The same commutative calculation on both sides avoids a vertical lip or a narrow slit.
                rim = (width + width(neighbor)) * .5f;
                edgeY = (y + depth(neighbor)) * .5f;
                edgeTint = average(tint, neighbor.waterColor());
                int otherLight = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, next);
                edgeLight = Math.max(light & 0xffff, otherLight & 0xffff) | Math.max(light >>> 16, otherLight >>> 16) << 16;
            }
            int dx = side.getStepX();
            int dz = side.getStepZ();
            float start = channel.gate() ? -.066f : width;
            float startY = channel.gate() ? .124f + .125f * channel.settingIndex() : y;
            float inside = channel.gate() ? .375f : width;
            vertex(p, out, tile, light, tint, start * dx + inside * dz, startY, start * dz - inside * dx);
            vertex(p, out, tile, light, tint, start * dx - inside * dz, startY, start * dz + inside * dx);
            vertex(p, out, tile, edgeLight, edgeTint, .5f * dx - rim * dz, edgeY, .5f * dz + rim * dx);
            vertex(p, out, tile, edgeLight, edgeTint, .5f * dx + rim * dz, edgeY, .5f * dz - rim * dx);
        }
    }

    /** Component-wise, symmetric average in ARGB without carry between colour channels. */
    private static int average(int a, int b) {
        return (a & b) + (((a ^ b) & 0xfefefefe) >>> 1);
    }

    /** The surface of the water in a flume, running on over one of its ends. */
    @Nullable
    private static FallLip lip(ChannelEntity channel, Direction side, int light, int color, Function<ResourceLocation, TextureAtlasSprite> atlas) {
        if (channel.covered()) {
            return null;
        }
        if (channel.slope()) {
            // As the slope is drawn in run().
            float length = Mth.sqrt(1 + Mth.square(channel.inletOffset() - channel.outletOffset()));
            return new FallLip(atlas.apply(CASCADE), new FallLip.Skin(.5f, .5f - length * .25f, .5f, 0, 0, -.5f), color, light);
        }
        var pos = channel.getBlockPos();
        int u = (pos.getX() & 1) == 0 ? 1 : -1;
        int v = (pos.getZ() & 1) == 0 ? 1 : -1;
        return new FallLip(atlas.apply(FOAM), FallLip.Skin.block(side, u, 0, 0, v), channel.waterColor(), light);
    }

    // Mirror alternate tiles. Neighbours sample exactly the same atlas edge in either axis.
    private record Tile(TextureAtlasSprite sprite, int u, int v) { }

    private static void vertex(PoseStack.Pose p, VertexConsumer out, Tile tile, int light, int tint,
        float x, float y, float z) {
        out.addVertex(p, x, y, z).setColor(tint).setUv(tile.sprite.getU(.5f + x * tile.u), tile.sprite.getV(.5f + z * tile.v))
            .setLight(light).setNormal(p, 0, 1, 0);
    }

    private static void run(PoseStack pose, VertexConsumer out, TextureAtlasSprite sprite, int light, int color,
        Direction side, float z, float y, float end, float bottom, float width) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
        var p = pose.last();
        float length = Mth.sqrt(Mth.square(end - z) + Mth.square(y - bottom));
        float u0 = sprite.getU(.5f - width * .5f);
        float u1 = sprite.getU(.5f + width * .5f);
        float v0 = sprite.getV(.5f + length * .25f);
        float v1 = sprite.getV(.5f - length * .25f);
        float ny = (z - end) / length;
        float nz = (bottom - y) / length;
        out.addVertex(p, -width, y, z).setColor(color).setUv(u0, v0).setLight(light).setNormal(p, 0, ny, nz);
        out.addVertex(p, width, y, z).setColor(color).setUv(u1, v0).setLight(light).setNormal(p, 0, ny, nz);
        out.addVertex(p, width, bottom, end).setColor(color).setUv(u1, v1).setLight(light).setNormal(p, 0, ny, nz);
        out.addVertex(p, -width, bottom, end).setColor(color).setUv(u0, v1).setLight(light).setNormal(p, 0, ny, nz);
        pose.popPose();
    }

    // Sections are perpendicular to the parabolic centre line. The throw stays inside the receiving block.
    record Section(float x, float y, float z, float w, float dy, float dz) { }

    private static Section section(float t, float y, float reach, float grade, float bend, float width) {
        float tangent = grade + 2 * bend * t / reach;
        float thickness = (.061f + width * .36f) * (1 - .15f * t) / Mth.sqrt(1 + tangent * tangent);
        return new Section(0, y - grade * reach * t - bend * t * t, -.5f - reach * t, width * (1 + .04f * t), thickness, -tangent * thickness);
    }

    /** The falling water itself; what it does where it lands is drawn by {@link JetFoot}. */
    static void cascade(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water,
        int light, int color, float y, float bottom, float grade, float width, int flow, @Nullable FallLip lip) {
        float height = Math.max(.05f, y - bottom);
        ribbon(p, out, water, light, color, y, height, ChannelEntity.fallReach(flow, height, grade), grade, width, lip);
    }

    /**
     * The falling water of {@link #cascade}, landing {@code reach} beyond the lip. Where the surface of the water above can be seen it runs on
     * over the lip; water out of a pipe or from under a lid has none.
     */
    static void ribbon(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water, int light, int color, float y, float height, float reach,
        float grade, float width, @Nullable FallLip lip) {
        // Only its texture moves.
        var key = new Ribbon(water, color, y, height, reach, grade, width, lip == null ? null : lip.lit(0));
        var mesh = RIBBONS.getAndMoveToLast(key);
        if (mesh == null) {
            mesh = new Mesh();
            weave(new PoseStack().last(), mesh, water, 0, color, y, height, reach, grade, width, lip);
            RIBBONS.putAndMoveToLast(key, mesh);
            if (RIBBONS.size() > MOST_RIBBONS) {
                RIBBONS.removeFirst();
            }
        }
        mesh.draw(p, out, light);
    }

    private record Ribbon(TextureAtlasSprite water, int color, float y, float height, float reach, float grade, float width,
            @Nullable FallLip lip) { }

    private static final int MOST_RIBBONS = 256;
    private static final Object2ObjectLinkedOpenHashMap<Ribbon, Mesh> RIBBONS = new Object2ObjectLinkedOpenHashMap<>();

    private static void weave(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water, int light, int color, float y, float height,
        float reach, float grade, float width, @Nullable FallLip lip) {
        float bend = height - grade * reach;
        // The ribbon's texture is one block of falling water that repeats seamlessly top to bottom and scrolls down fast. A whole number of
        // tiles covers the stream, so no tile is cut short and no seam shows between them.
        float arc = Mth.sqrt(Mth.square(reach) + Mth.square(height)) + .35f * reach;
        int tiles = Mth.clamp(Math.round(arc), 1, 140);
        int perTile = 4;
        int steps = tiles * perTile;
        // Falling water takes in air: it leaves the lip as clear, tinted water and turns milky white within a few blocks of fall.
        // A fall is not one slab: it is several thin strands side by side. Each strand has its own width, thinness and phase in the texture's
        // scroll, so the streaks run out of step and the strands overlap here and leave a gap there.
        // A thin jet is churned faster than a broad sheet and goes white sooner.
        float rate = width < .2f ? 2.2f : 1;
        int lanes = Mth.clamp(Math.round(width * 2 * 12), 4, 12);
        for (int lane = 0; lane < lanes; lane++) {
            float h = Mth.frac(Mth.sin(lane * 12.9898f + 3.7f) * 43758.55f);
            float centre = ((lane + .5f) / lanes * 2 - 1) * .9f;
            float fraction = 2f / lanes * (1.35f + .6f * h);
            float thin = .6f + .4f * Mth.frac(h * 7.3f);
            int shift = (int) (h * 31) % perTile;
            var outline = new FallLip.Outline(-.5f, reach, grade, bend);
            var strip = new FallLip.Strip(width * (2f * lane / lanes - 1), width * (2f * (lane + 1) / lanes - 1), 0, y, y);
            float t = 0;
            float way = 0;
            var a = laneSection(section(0, y, reach, grade, bend, width), 0, centre, fraction, thin, h, lip == null ? 0 : FallLip.inside(0, arc, h),
                lip == null ? 1 : 0);
            int colorA = lip == null ? aerated(color, 0, arc) : FallLip.faded(aerated(color, 0, arc), 0);
            for (int i = 1; i <= steps; i++) {
                int j = (i - 1 + shift) % perTile;
                int pieces = lip == null ? 1 : FallLip.pieces(way, arc / steps, arc);
                for (int piece = 1; piece <= pieces; piece++) {
                    float next = (i - 1 + (float) piece / pieces) / steps;
                    var plain = section(next, y, reach, grade, bend, width);
                    int colorB = aerated(color, next * arc * rate, arc);
                    float after = way;
                    Section b;
                    if (lip == null) {
                        b = laneSection(plain, next, centre, fraction, thin, h, 0, 1);
                    } else {
                        var before = section(t, y, reach, grade, bend, width);
                        after += Mth.sqrt(Mth.square(plain.y() - before.y()) + Mth.square(plain.z() - before.z()));
                        lip.draw(p, out, outline, strip, t, way, next, after);
                        b = laneSection(plain, next, centre, fraction, thin, h, FallLip.inside(after, arc, h), FallLip.shown(after, arc));
                        colorB = FallLip.faded(colorB, FallLip.shown(after, arc));
                    }
                    // Half a texel in from each end, so the tile edges sample the rows that wrap into each other.
                    float v = Mth.lerp((j + (piece - 1f) / pieces) / perTile, 1 - 1 / 32f, 1 / 32f);
                    float w = Mth.lerp((j + (float) piece / pieces) / perTile, 1 - 1 / 32f, 1 / 32f);
                    strip(p, out, water, light, colorA, colorB, a, b, -1, 0, 1, 0, v, w);
                    strip(p, out, water, light, colorA, colorB, a, b, 1, 0, 1, -2, v, w);
                    strip(p, out, water, light, colorA, colorB, a, b, 1, -2, -1, -2, v, w);
                    strip(p, out, water, light, colorA, colorB, a, b, -1, -2, -1, 0, v, w);
                    t = next;
                    way = after;
                    a = b;
                    colorA = colorB;
                }
            }
        }
    }

    /**
     * One strand of the sheet: centred a fraction of the way across it, a fraction of its width, and thinner than the sheet. Strands sit at
     * different depths and fan out sideways as they fall, so the stream has a body and ragged edges and does not read as one slab.
     */
    private static Section laneSection(Section s, float t, float centre, float fraction, float thin, float h, float inside,
            float loose) {
        float depth = (Mth.frac(h * 13.1f) - .5f) * (.1f + .26f * t) * loose;
        float lift = (Mth.frac(h * 5.7f) - .5f) * .05f * t * loose;
        float fan = 1 + .45f * t;
        // Inward is across the sheet, the way its thickness lies.
        float across = inside / Mth.sqrt(Mth.square(s.dy()) + Mth.square(s.dz()));
        return new Section(s.x() + centre * s.w() * fan, s.y() + lift - s.dy() * across, s.z() + depth - s.dz() * across, s.w() * fraction * fan, s.dy() * thin, s.dz() * thin);
    }

    /** Water running fast or down a slope takes in air and goes whitish; standing water keeps its own colour. */
    private static int churned(int color, int flow, float grade) {
        if (flow <= 0) {
            return color;
        }
        float milk = Mth.clamp(.08f + .05f * Mth.sqrt(flow) + .22f * Math.max(0, grade), 0, .6f);
        int alpha = Math.min(255, (color >>> 24) + (int) (60 * milk));
        int r = (int) Mth.lerp(milk, color >> 16 & 255, 244);
        int g = (int) Mth.lerp(milk, color >> 8 & 255, 250);
        int b = (int) Mth.lerp(milk, color & 255, 252);
        return alpha << 24 | r << 16 | g << 8 | b;
    }

    /** The colour of falling water after it has dropped a distance: tinted and clearer at the lip, white and opaque further down. */
    static int aerated(int color, float fallen, float arc) {
        float milk = Mth.clamp(.96f * (1 - (float) Math.exp(-fallen * .55f)), 0, .96f);
        // Nearly clear as it leaves the flume, then a smooth gradient to opaque white.
        int alpha = (int) Mth.lerp(milk, 62, 255);
        int r = (int) Mth.lerp(milk, color >> 16 & 255, 244);
        int g = (int) Mth.lerp(milk, color >> 8 & 255, 250);
        int b = (int) Mth.lerp(milk, color & 255, 252);
        return alpha << 24 | r << 16 | g << 8 | b;
    }

    private static final float[] CIRCLE_COS = new float[37];
    private static final float[] CIRCLE_SIN = new float[37];

    static {
        for (int i = 0; i < CIRCLE_COS.length; i++) {
            CIRCLE_COS[i] = Mth.cos(i * Mth.TWO_PI / 36);
            CIRCLE_SIN[i] = Mth.sin(i * Mth.TWO_PI / 36);
        }
    }

    // Fast, broken crowns of aerated water around the point of impact.
    static void impact(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite foam, int light, int color,
        float y, float z, float time, int flow, float fall) {
        p.transformNormal(0, 1, 0, UP);
        float energy = Mth.clamp(.22f + .09f * Mth.sqrt(flow) + .12f * Mth.sqrt(fall), .28f, 1);
        for (int band = 0; band < 2; band++) {
            float cycle = time * 2.9f + band * .5f;
            float age = Mth.frac(cycle);
            float crest = 4 * age * (1 - age);
            float radius = .16f + age * (.13f + .19f * energy);
            float u = foam.getU(.47f);
            float v = foam.getV(.42f);
            float u1 = foam.getU(.58f);
            float v1 = foam.getV(.63f);
            for (int segment = 0; segment < 36; segment++) {
                float a = segment * Mth.TWO_PI / 36;
                float ripple = Mth.sin(a * 7 + time * 6) * Mth.cos(a * 11 - time * 3);
                float lift = (.21f + .27f * ripple) * energy * crest;
                if (lift < .015f) {
                    continue;
                }
                float r = radius + .05f * ripple;
                float edge = r + .1f * crest;
                float base = y + .07f;
                int top = 0xeaffff | (int) (204 * crest) << 24;
                float ca = CIRCLE_COS[segment];
                float sa = CIRCLE_SIN[segment];
                float cb = CIRCLE_COS[segment + 1];
                float sb = CIRCLE_SIN[segment + 1];
                Mesh.vertex(p.pose(), out, r * ca, base, z + r * sa, color, u, v, light, UP);
                Mesh.vertex(p.pose(), out, edge * ca, base + lift, z + edge * sa, top, u, v1, light, UP);
                Mesh.vertex(p.pose(), out, edge * cb, base + .73f * lift, z + edge * sb, top, u1, v1, light, UP);
                Mesh.vertex(p.pose(), out, r * cb, base, z + r * sb, color, u1, v, light, UP);
            }
        }
    }

    private static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int color,
        Section a, Section b, float x0, float h0, float x1, float h1, float from, float to) {
        strip(p, out, sprite, light, color, color, a, b, x0, h0, x1, h1, from, to);
    }

    private static final int CLEAR = 16;

    static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int colorA, int colorB,
        Section a, Section b, float x0, float h0, float x1, float h1, float from, float to) {
        float nx = (h0 - h1) * .5f;
        float ny = (x1 - x0) * .5f;
        float nz = 0;
        if (ny != 0) {
            float tilt = Math.max(.001f, Mth.sqrt(Mth.square(a.dy) + Mth.square(a.dz)));
            nz = Math.signum(ny) * a.dz / tilt;
            ny = Math.signum(ny) * a.dy / tilt;
        }
        if (colorA >>> 24 < CLEAR && colorB >>> 24 < CLEAR) {
            // It could not be seen, but would hide the water behind it.
            return;
        }
        float v0 = sprite.getV(Mth.clamp(from, 0, 1));
        float v1 = sprite.getV(Mth.clamp(to, 0, 1));
        float u0 = sprite.getU(.25f);
        float u1 = sprite.getU(Math.min(.999f, .25f + Math.abs(x1 - x0) * a.w + Math.abs(h1 - h0) * .09f));
        out.addVertex(p, a.x + a.w*x0, a.y + a.dy*h0, a.z + a.dz*h0).setColor(colorA).setUv(u0, v0).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, a.x + a.w*x1, a.y + a.dy*h1, a.z + a.dz*h1).setColor(colorA).setUv(u1, v0).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, b.x + b.w*x1, b.y + b.dy*h1, b.z + b.dz*h1).setColor(colorB).setUv(u1, v1).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, b.x + b.w*x0, b.y + b.dy*h0, b.z + b.dz*h0).setColor(colorB).setUv(u0, v1).setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public boolean shouldRenderOffScreen(ChannelEntity channel) {
        return channel.fall(0) > 0 || channel.fall(1) > 0 || channel.fall(2) > 0 || channel.spillRate() > 0;
    }

    @Override
    public AABB getRenderBoundingBox(ChannelEntity channel) {
        int drop = Math.max(0, Math.max(channel.fall(0), Math.max(channel.fall(1), channel.fall(2))));
        var pos = channel.getBlockPos();
        int pad = drop > 0 || channel.spillRate() > 0 ? 2 : 0;
        return new AABB(pos.getX() - pad, pos.getY() - Math.max(drop, pad), pos.getZ() - pad,
            pos.getX() + 1 + pad, pos.getY() + 1 + channel.inletOffset(), pos.getZ() + 1 + pad);
    }
}

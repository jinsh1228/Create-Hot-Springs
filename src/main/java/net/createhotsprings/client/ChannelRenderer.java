package net.createhotsprings.client;

import net.minecraft.world.level.block.state.BlockState;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.function.Function;

import javax.annotation.Nullable;

import net.createhotsprings.flow.FallCatch;
import net.createhotsprings.flow.FlumeFall;
import net.createhotsprings.flow.FlumePorts;
import net.createhotsprings.flow.FlumeWood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local -Z is downstream. A vanilla flowing-water sprite spans two metres in each direction. */
public final class ChannelRenderer implements BlockEntityRenderer<ChannelEntity> {
    static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    static final ResourceLocation CASCADE = net.createhotsprings.CreateHotSprings.id("block/thermal_cascade");
    /** The crust of each kind of yunohana. */
    private static final ResourceLocation[] DEPOSITS = java.util.Arrays.stream(CloudyMineral.values())
        .map(mineral -> net.createhotsprings.CreateHotSprings.id("block/" + mineral.prefix() + "yunohana_crust")).toArray(ResourceLocation[]::new);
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
            lid(channel, atlas).draw(pose.last(), buffers.getBuffer(RenderType.solid()), light);
        }
        if (channel.depositFraction() > 0 && !channel.slope()) {
            crust(channel, atlas).draw(pose.last(), buffers.getBuffer(RenderType.solid()), light);
        }
        if (channel.amount() == 0 && channel.flow() == 0) {
            return;
        }
        var out = ShaderWater.surface(channel.getLevel(), buffers);
        var falling = ShaderWater.falling(channel.getLevel(), buffers);
        var facing = channel.facing();
        float width = width(channel);
        float y = depth(channel);
        int color = churned(channel);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        drawWater(channel, pose.last(), buffers, out, atlas, light, width, y, color);
        if (channel.slope()) {
            y += channel.outletOffset();
        }
        pose.pushPose();
        pose.translate(-.5, 0, -.5);
        Overflow.flume(channel, pose, buffers, y, color);
        pose.popPose();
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
                var fall = FlumeFall.of(channel, i, side, y);
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
                FlumeCascade.draw(pose.last(), falling, atlas.apply(CASCADE), light, channel.outgoingColor(), color, fall,
                    channel.outletOffset() + 2 / 16f, width, channel.getLevel().getGameTime());
                pose.popPose();
                pose.pushPose();
                pose.translate(-.5, 0, -.5);
                JetFoot.land(channel, i, fall.strike(channel.getBlockPos(), side), side.getStepX(), side.getStepZ(), fall, pose, buffers);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    /** The feet of the water that misses the flume it falls on. The pose stands at the block the water leaves. */
    static void spills(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos outlet, Object source, int branch, FallCatch flume, Direction side,
            float y, float bottom, float reach, float width, int flow, PoseStack pose, MultiBufferSource buffers) {
        var spills = flume.spills(y, bottom, reach, width);
        for (int n = 0; n < spills.size(); n++) {
            var spill = spills.get(n);
            JetFoot.land(level, outlet, source, branch + 3 * (n + 1), spill.at(outlet, side), side.getStepX(), side.getStepZ(), spill.half(),
                ChannelEffects.jetForce(y - spill.bottom(), Math.max(1, Math.round(flow * spill.share())), spill.half()), pose, buffers);
        }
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

    private record Lid(BlockState state, TextureAtlasSprite sprite, Mesh mesh) { }

    private static Mesh lid(ChannelEntity channel, Function<ResourceLocation, TextureAtlasSprite> atlas) {
        var wood = channel.getBlockState().getBlock() instanceof ChannelBlock block ? block.wood() : FlumeWood.SPRUCE;
        var boards = atlas.apply(wood.planksTexture());
        if (channel.drawnLid instanceof Lid known && known.state() == channel.getBlockState() && known.sprite() == boards) {
            return known.mesh();
        }
        var mesh = new Mesh();
        renderLid(channel, new PoseStack(), mesh, atlas, 0);
        channel.drawnLid = new Lid(channel.getBlockState(), boards, mesh);
        return mesh;
    }

    private static final class DrawnWater {
        final Mesh surface = new Mesh();
        final Mesh current = new Mesh();
        BlockState state;
        TextureAtlasSprite sprite;
        int light;
        float width;
        float y;
        int color;
        int flow;
        float currentFlow;
        float residualFoam;
        int setting;
        int fallsPacked;
        long tick = Long.MIN_VALUE;
    }

    private static void drawWater(ChannelEntity channel, PoseStack.Pose pose, MultiBufferSource buffers, VertexConsumer out,
            Function<ResourceLocation, TextureAtlasSprite> atlas, int light, float width, float y, int color) {
        var foamSprite = atlas.apply(FOAM);
        var state = channel.getBlockState();
        int flow = channel.flow();
        float currentFlow = channel.currentFlow();
        float residualFoam = channel.residualFoam();
        int setting = channel.settingIndex();
        int fallsPacked = (channel.fall(0) + 2) | (channel.fall(1) + 2) << 8 | (channel.fall(2) + 2) << 16;
        long tick = channel.getLevel().getGameTime();
        DrawnWater drawn;
        if (channel.drawnWater instanceof DrawnWater existing) {
            drawn = existing;
        } else {
            drawn = new DrawnWater();
            channel.drawnWater = drawn;
        }
        if (drawn.tick != tick || drawn.state != state || drawn.sprite != foamSprite || drawn.light != light
                || drawn.width != width || drawn.y != y || drawn.color != color || drawn.flow != flow
                || drawn.currentFlow != currentFlow || drawn.residualFoam != residualFoam
                || drawn.setting != setting || drawn.fallsPacked != fallsPacked) {
            drawn.tick = tick;
            drawn.state = state;
            drawn.sprite = foamSprite;
            drawn.light = light;
            drawn.width = width;
            drawn.y = y;
            drawn.color = color;
            drawn.flow = flow;
            drawn.currentFlow = currentFlow;
            drawn.residualFoam = residualFoam;
            drawn.setting = setting;
            drawn.fallsPacked = fallsPacked;
            drawn.surface.clear();
            drawn.current.clear();
            var identity = new PoseStack().last();
            if (channel.slope()) {
                run(channel, identity, drawn.current, drawn.surface, atlas, light, width, y, color);
            } else {
                var current = flow > 0 ? new FlumeCurrent(channel, identity, drawn.current, atlas, light, color) : null;
                surface(channel, identity, drawn.surface, foamSprite, light, width, y, color, current);
            }
        }
        drawn.surface.drawLit(pose, out);
        if (!drawn.current.isEmpty()) {
            drawn.current.drawLit(pose, ShaderWater.current(channel.getLevel(), buffers));
        }
    }

    private record Crust(BlockState state, double[] deposits, TextureAtlasSprite sprite, Mesh mesh) { }

    /** Remembered with the sprite of its first kind, which changes when the textures are loaded anew. */
    private static Mesh crust(ChannelEntity channel, Function<ResourceLocation, TextureAtlasSprite> atlas) {
        var sprite = atlas.apply(DEPOSITS[0]);
        if (channel.drawnCrust instanceof Crust known && known.state() == channel.getBlockState() && channel.holds(known.deposits())
                && known.sprite() == sprite) {
            return known.mesh();
        }
        var mesh = new Mesh();
        FlumeCrust.draw(channel, new PoseStack().last(), mesh, java.util.Arrays.stream(DEPOSITS).map(atlas).toArray(TextureAtlasSprite[]::new));
        channel.drawnCrust = new Crust(channel.getBlockState(), channel.deposits(), sprite, mesh);
        return mesh;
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

    /** The walls the surplus runs over: both sides, and the end where the front is closed; a sloped flume only over its lower (front) end. */
    static java.util.List<Direction> spillSides(ChannelEntity channel) {
        var facing = channel.facing();
        if (channel.slope()) {
            return java.util.List.of(facing);
        }
        var left = facing.getCounterClockWise();
        var right = facing.getClockWise();
        return FlumePorts.open(channel.getBlockState(), 1) ? java.util.List.of(left, right) : java.util.List.of(left, right, facing);
    }

    static float width(ChannelEntity part) {
        return part.flow() > 0 ? .3125f : .25f;
    }

    static float depth(ChannelEntity part) {
        return FlumeFall.depth(part);
    }

    /** The tint runs across all the open arms. Only the arms carrying water take part in the current. */
    private static void surface(ChannelEntity channel, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water,
        int light, float width, float y, int tint, @Nullable FlumeCurrent current) {
        var state = channel.getBlockState();
        var front = channel.facing();
        var level = channel.getLevel();
        var pos = channel.getBlockPos();
        var tile = new Tile(water, (pos.getX() & 1) == 0 ? 1 : -1, (pos.getZ() & 1) == 0 ? 1 : -1);
        // On a straight run the two arms meet in the middle, so the fade spans the whole block.
        boolean fading = channel.residualFoam() > 0 && channel.fall(0) >= 0 && FlumePorts.open(state, 8)
            && FlumePorts.open(state, 1) && !FlumePorts.open(state, 2) && !FlumePorts.open(state, 4);
        if (!channel.gate() && !fading) {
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
            if (!FlumePorts.open(state, index < 0 ? 8 : 1 << index)) {
                continue;
            }
            boolean incoming = index < 0 || state.hasProperty(ChannelBlock.INCOMING_LEFT)
                && (index == 1 && state.getValue(ChannelBlock.INCOMING_LEFT)
                    || index == 2 && state.getValue(ChannelBlock.INCOMING_RIGHT));
            var next = pos.relative(side);
            var adjacent = level.getBlockEntity(next);
            var neighbor = adjacent instanceof ChannelEntity other ? other : null;
            boolean wet = neighbor != null && (neighbor.flow() > 0 || neighbor.amount() > 0);
            boolean outlet = index >= 0 && ((ChannelBlock.outputs(state) & (1 << index)) != 0
                || channel.gate() && index == 0);
            if (!incoming && (index < 0 || channel.fall(index) < 0 && !(outlet && wet && !channel.gate()))) {
                continue;
            }
            float rim = width;
            float edgeY = outlet ? outletDepth(adjacent, side, y) : y;
            int edgeTint = tint;
            int edgeLight = light;
            if (wet && !neighbor.slope()) {
                // The same commutative calculation on both sides avoids a vertical lip or a narrow slit.
                rim = (width + width(neighbor)) * .5f;
                edgeY = (y + depth(neighbor)) * .5f;
                edgeTint = average(tint, churned(neighbor));
                int otherLight = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, next);
                edgeLight = Math.max(light & 0xffff, otherLight & 0xffff) | Math.max(light >>> 16, otherLight >>> 16) << 16;
            } else if (wet && neighbor.facing() == side.getOpposite() && channel.residualFoam() > 0) {
                edgeTint = churned(neighbor);
            }
            int dx = side.getStepX();
            int dz = side.getStepZ();
            float start = channel.gate() ? -.066f : fading ? 0 : width;
            float startY = channel.gate() ? .124f + .125f * channel.settingIndex() : y;
            float inside = channel.gate() ? .375f : width;
            vertex(p, out, tile, light, tint, start * dx + inside * dz, startY, start * dz - inside * dx);
            vertex(p, out, tile, light, tint, start * dx - inside * dz, startY, start * dz + inside * dx);
            vertex(p, out, tile, edgeLight, edgeTint, .5f * dx - rim * dz, edgeY, .5f * dz + rim * dx);
            vertex(p, out, tile, edgeLight, edgeTint, .5f * dx + rim * dz, edgeY, .5f * dz - rim * dx);
            if (current != null) {
                boolean leaving = index >= 0 && channel.fall(index) >= 0;
                if (leaving || fading || FlumeCurrent.feeds(neighbor, side.getOpposite())) {
                    boolean foam = channel.gate() || !leaving && neighbor != null && neighbor.slope();
                    current.arm(side, leaving, start, inside, startY, rim, edgeY, edgeLight, edgeTint, foam);
                }
            }
        }
        if (current != null && !channel.gate() && !fading) {
            current.centre(width, y);
        }
    }

    /** Component-wise, symmetric average in ARGB without carry between colour channels. */
    private static int average(int a, int b) {
        return (a & b) + (((a ^ b) & 0xfefefefe) >>> 1);
    }

    // Mirror alternate tiles. Neighbours sample exactly the same atlas edge in either axis.
    private record Tile(TextureAtlasSprite sprite, int u, int v) { }

    private static void vertex(PoseStack.Pose p, VertexConsumer out, Tile tile, int light, int tint,
        float x, float y, float z) {
        out.addVertex(p, x, y, z).setColor(tint).setUv(tile.sprite.getU(.5f + x * tile.u), tile.sprite.getV(.5f + z * tile.v))
            .setLight(light).setNormal(p, 0, 1, 0);
    }

    private static float outletDepth(@Nullable BlockEntity next, Direction side, float depth) {
        if (next instanceof NozzleEntity nozzle && nozzle.facing() == side && nozzle.flow() > 0
            && (nozzle.kind() == NozzleBlock.Kind.MASU || nozzle.kind() == NozzleBlock.Kind.LOG)) {
            return nozzle.kind().waterY();
        }
        return depth;
    }

    /** The flume or outlet that goes on from an end of a slope, or null. */
    @Nullable
    private static BlockEntity beyond(ChannelEntity slope, boolean upstream) {
        var side = upstream ? slope.facing().getOpposite() : slope.facing();
        var next = slope.getBlockPos().relative(side);
        if (upstream && slope.inletOffset() == 1) {
            next = next.above();
        }
        var level = slope.getLevel();
        var adjacent = level.getBlockEntity(next);
        if (!upstream && slope.outletOffset() == 0 && adjacent instanceof NozzleEntity) {
            return adjacent;
        }
        if (adjacent instanceof ChannelEntity other && (upstream || other.inletOffset() == slope.outletOffset())) {
            return other;
        }
        return !upstream && slope.outletOffset() == 0 && level.getBlockEntity(next.below()) instanceof ChannelEntity other && other.inletOffset() == 1
            ? other : null;
    }

    private static float edgeDepth(@Nullable ChannelEntity neighbor, float y) {
        if (neighbor == null || neighbor.amount() == 0 && neighbor.flow() == 0) {
            return y;
        }
        return neighbor.slope() ? (depth(neighbor) + y) * .5f : depth(neighbor);
    }

    private static int edgeTint(@Nullable ChannelEntity neighbor, int tint) {
        if (neighbor == null || neighbor.amount() == 0 && neighbor.flow() == 0) {
            return tint;
        }
        int other = churned(neighbor);
        return neighbor.slope() ? average(tint, other) : other;
    }

    private static void run(ChannelEntity channel, PoseStack.Pose p, VertexConsumer currentOut, VertexConsumer out,
            Function<ResourceLocation, TextureAtlasSprite> atlas, int light, float width, float y, int tint) {
        var pos = channel.getBlockPos();
        var facing = channel.facing();
        var above = beyond(channel, true) instanceof ChannelEntity inlet ? inlet : null;
        var next = beyond(channel, false);
        var below = next instanceof ChannelEntity outlet ? outlet : null;
        float top = channel.inletOffset() + edgeDepth(above, y);
        float bottom = channel.outletOffset() + outletDepth(next, facing, edgeDepth(below, y));
        int tintAbove = edgeTint(above, tint);
        int tintBelow = below != null && below.residualFoam() > 0 ? tint : edgeTint(below, tint);
        var tile = new Tile(atlas.apply(FOAM), (pos.getX() & 1) == 0 ? 1 : -1, (pos.getZ() & 1) == 0 ? 1 : -1);
        var current = channel.flow() > 0 && channel.fall(0) >= 0 && FlumePorts.open(channel.getBlockState(), 1)
            ? new FlumeCurrent(channel, p, currentOut, atlas, light, tint) : null;
        float from = -.5f;
        float y0 = top;
        if (tintAbove != tint) {
            float y1 = Mth.lerp(.28f, top, bottom);
            slopeStrip(p, out, tile, light, facing, width, from, y0, tintAbove, -.22f, y1, tint, current);
            from = -.22f;
            y0 = y1;
        }
        if (tintBelow != tint) {
            float y1 = Mth.lerp(.78f, top, bottom);
            slopeStrip(p, out, tile, light, facing, width, from, y0, tint, .28f, y1, tint, current);
            slopeStrip(p, out, tile, light, facing, width, .28f, y1, tint, .5f, bottom, tintBelow, current);
        } else {
            slopeStrip(p, out, tile, light, facing, width, from, y0, tint, .5f, bottom, tint, current);
        }
    }

    private static void slopeStrip(PoseStack.Pose p, VertexConsumer out, Tile tile, int light, Direction facing, float width,
            float from, float top, int tintAbove, float to, float bottom, int tintBelow, @Nullable FlumeCurrent current) {
        int dx = facing.getStepX();
        int dz = facing.getStepZ();
        vertex(p, out, tile, light, tintAbove, from * dx + width * dz, top, from * dz - width * dx);
        vertex(p, out, tile, light, tintAbove, from * dx - width * dz, top, from * dz + width * dx);
        vertex(p, out, tile, light, tintBelow, to * dx - width * dz, bottom, to * dz + width * dx);
        vertex(p, out, tile, light, tintBelow, to * dx + width * dz, bottom, to * dz - width * dx);
        if (current != null) {
            current.slope(facing, width, from, top, tintAbove, to, bottom, tintBelow);
        }
    }

    // Sections are perpendicular to the parabolic centre line. The throw stays inside the receiving block.
    record Section(float x, float y, float z, float w, float dy, float dz) { }

    private static Section section(float t, float y, float reach, float grade, float bend, float width) {
        float carried = FallCatch.carried(t);
        float tangent = grade + 2 * bend * t / reach;
        if (t > 1) {
            tangent *= (float) Math.exp(2 * (t - 1));
        }
        float thickness = (.061f + width * .36f) * (1 - .15f * carried) / Mth.sqrt(1 + tangent * tangent);
        return new Section(0, y - grade * reach * t - bend * t * t, -.5f - reach * carried, width * (1 + .04f * carried), thickness, -tangent * thickness);
    }

    /** The falling water itself; what it does where it lands is drawn by {@link JetFoot}. */
    static void cascade(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water,
        int light, int color, float y, float bottom, float grade, float width, int flow, @Nullable FallLip lip,
        @Nullable FallCatch flume, @Nullable VertexConsumer torn) {
        float height = Math.max(.05f, y - bottom);
        if (flume != null && !flume.held()) {
            StreamFall.keepMoving();
        }
        ribbon(p, out, water, light, color, y, height, ChannelEntity.fallReach(flow, height, grade), grade, width, lip, flume, torn);
    }

    /**
     * The falling water of {@link #cascade}, landing {@code reach} beyond the lip. Where the surface of the water above can be seen it runs on
     * over the lip; water out of a pipe or from under a lid has none.
     */
    static void ribbon(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water, int light, int color, float y, float height, float reach,
        float grade, float width, @Nullable FallLip lip, @Nullable FallCatch flume, @Nullable VertexConsumer torn) {
        // Only its texture moves.
        var key = new Ribbon(water, color, y, height, reach, grade, width, lip == null ? null : lip.lit(0), flume);
        var woven = RIBBONS.getAndMoveToLast(key);
        if (woven == null) {
            var mesh = new Mesh();
            Mesh beside = null;
            weave(new PoseStack().last(), mesh, water, 0, color, y, height, reach, grade, width, lip, flume);
            if (flume != null && !flume.held()) {
                mesh = FallCut.cut(mesh, flume, y - height);
                beside = new Mesh();
                FallTear.draw(beside, flume, flume.spills(y, y - height, reach, width), color);
            }
            woven = new Woven(mesh, beside);
            RIBBONS.putAndMoveToLast(key, woven);
            if (RIBBONS.size() > MOST_RIBBONS) {
                RIBBONS.removeFirst();
            }
        }
        woven.fall().draw(p, out, light);
        if (woven.torn() != null && torn != null) {
            woven.torn().draw(p, torn, light);
        }
    }

    /** How many blocks of falling water the sprite {@link #CASCADE} shows. */
    static final int CASCADE_BLOCKS = 3;

    /**
     * The place in that sprite at a share of the way down it, which is also the way its water runs. Half a texel in from each end, so that the ends
     * sample the rows that wrap into each other.
     */
    static float cascadeV(float share) {
        return Mth.lerp(share, 1 / 96f, 1 - 1 / 96f);
    }

    private record Ribbon(TextureAtlasSprite water, int color, float y, float height, float reach, float grade, float width,
            @Nullable FallLip lip, @Nullable FallCatch flume) { }

    /** A fall, and apart from it what the edge of a flume has torn off. */
    private record Woven(Mesh fall, @Nullable Mesh torn) { }

    private static final int MOST_RIBBONS = 256;
    private static final Object2ObjectLinkedOpenHashMap<Ribbon, Woven> RIBBONS = new Object2ObjectLinkedOpenHashMap<>();

    private static void weave(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water, int light, int color, float y, float height,
        float reach, float grade, float width, @Nullable FallLip lip, @Nullable FallCatch flume) {
        float bend = height - grade * reach;
        // The ribbon's texture is three blocks of falling water that repeat seamlessly top to bottom and scroll down fast.
        float arc = Mth.sqrt(Mth.square(reach) + Mth.square(height)) + .35f * reach;
        int perTile = 4 * CASCADE_BLOCKS;
        int steps = Mth.clamp(Math.round(arc), 1, 140) * 4;
        // Falling water takes in air: it leaves the lip as clear, tinted water and turns milky white within a few blocks of fall.
        // A fall is not one slab: it is several thin strands side by side. Each strand has its own width, thinness and phase in the texture's
        // scroll, so the streaks run out of step and the strands overlap here and leave a gap there.
        // A thin jet is churned faster than a broad sheet and goes white sooner.
        float rate = width < .2f ? 2.2f : 1;
        int lanes = Mth.clamp(Math.round(width * 2 * 12), 4, 12);
        // A low fall on a flume keeps between its walls; from high up some of it strikes their edge.
        float drawn = flume != null && flume.held() ? .14f : 0;
        int last = flume == null || flume.held() ? steps : Mth.ceil(steps * Math.max(1, FallCatch.time(y - flume.rim() + FallCut.LOST, height, reach, grade)));
        float depth = lip == null ? 0 : lip.depth();
        var start = section(0, y, reach, grade, bend, width);
        for (int lane = 0; lane < lanes; lane++) {
            float h = Mth.frac(Mth.sin(lane * 12.9898f + 3.7f) * 43758.55f);
            float centre = ((lane + .5f) / lanes * 2 - 1) * .9f;
            float fraction = 2f / lanes * (1.35f + .6f * h);
            float thin = .6f + .4f * Mth.frac(h * 7.3f);
            int shift = (int) (h * 131) % perTile;
            var outline = new FallLip.Outline(-.5f, reach, grade, bend);
            var strip = new FallLip.Strip(width * (2f * lane / lanes - 1), width * (2f * (lane + 1) / lanes - 1), 0, y, y);
            float t = 0;
            float way = 0;
            boolean left = depth == 0 || lane == 0;
            boolean right = depth == 0 || lane == lanes - 1;
            var a = depth > 0 ? spoutLane(start, strip, depth)
                : laneSection(start, 0, centre, fraction, thin, h, lip == null ? 0 : FallLip.inside(0, arc, h), lip == null ? 1 : 0);
            int film = depth > 0 ? lip.color() : 0;
            int colorA = lip == null ? aerated(color, 0, arc) : FallLip.faded(aerated(color, 0, arc), 0);
            for (int i = 1; i <= last; i++) {
                int j = (i - 1 + shift) % perTile;
                int pieces = lip == null ? 1 : FallLip.pieces(way, arc / steps, arc);
                for (int piece = 1; piece <= pieces; piece++) {
                    float next = (i - 1 + (float) piece / pieces) / steps;
                    var plain = section(next, y, reach, grade, bend, width * (1 - drawn * next));
                    int colorB = aerated(color, next * arc * rate, arc);
                    float after = way;
                    Section b;
                    if (lip == null) {
                        b = laneSection(plain, next, centre, fraction, thin, h, 0, 1);
                    } else {
                        var before = section(t, y, reach, grade, bend, width);
                        after += Mth.sqrt(Mth.square(plain.y() - before.y()) + Mth.square(plain.z() - before.z()));
                        float shown = FallLip.shown(after, arc);
                        lip.draw(p, out, outline, strip, t, way, next, after);
                        if (depth > 0) {
                            b = spoutLane(plain, strip, depth);
                            if (film >>> 24 >= CLEAR) {
                                int far = FallLip.faded(lip.color(), 1 - shown);
                                sides(p, out, lip.sprite(), light, film, far, a, b, left, right, lip.skin().v() + way * .5f, lip.skin().v() + after * .5f);
                                film = far;
                            }
                        } else {
                            b = laneSection(plain, next, centre, fraction, thin, h, FallLip.inside(after, arc, h), shown);
                        }
                        colorB = FallLip.faded(colorB, shown);
                    }
                    float v = cascadeV((j + (piece - 1f) / pieces) / perTile);
                    float w = cascadeV((j + (float) piece / pieces) / perTile);
                    strip(p, out, water, light, colorA, colorB, a, b, -1, 0, 1, 0, v, w);
                    sides(p, out, water, light, colorA, colorB, a, b, left, right, v, w);
                    t = next;
                    way = after;
                    a = b;
                    colorA = colorB;
                }
            }
        }
    }

    /** Water leaving a wooden channel keeps the width of its opening. Turn the underside with the arc, clear of the sill. */
    private static Section spoutLane(Section s, FallLip.Strip strip, float depth) {
        float scale = depth / (2 * Mth.sqrt(Mth.square(s.dy()) + Mth.square(s.dz())));
        float dz = Math.max(s.dz() * scale, (s.z() + .5f) / 4);
        return new Section((strip.left() + strip.right()) / 2, s.y(), s.z(), (strip.right() - strip.left()) / 2, s.dy() * scale, dz);
    }

    private static void sides(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int start, int end,
            Section a, Section b, boolean left, boolean right, float v, float w) {
        if (right) {
            strip(p, out, sprite, light, start, end, a, b, 1, 0, 1, -2, v, w);
        }
        strip(p, out, sprite, light, start, end, a, b, 1, -2, -1, -2, v, w);
        if (left) {
            strip(p, out, sprite, light, start, end, a, b, -1, -2, -1, 0, v, w);
        }
    }

    /**
     * One strand of the sheet: centred a fraction of the way across it, a fraction of its width, and thinner than the sheet. Strands sit at
     * different depths and fan out sideways as they fall, so the stream has a body and ragged edges and does not read as one slab.
     */
    private static Section laneSection(Section s, float t, float centre, float fraction, float thin, float h, float inside,
            float loose) {
        t = FallCatch.carried(t);
        float depth = (Mth.frac(h * 13.1f) - .5f) * (.1f + .26f * t) * loose;
        float lift = (Mth.frac(h * 5.7f) - .5f) * .05f * t * loose;
        float fan = 1 + .45f * t;
        // Inward is across the sheet, the way its thickness lies.
        float across = inside / Mth.sqrt(Mth.square(s.dy()) + Mth.square(s.dz()));
        return new Section(s.x() + centre * s.w() * fan, s.y() + lift - s.dy() * across, s.z() + depth - s.dz() * across, s.w() * fraction * fan, s.dy() * thin, s.dz() * thin);
    }

    /** Water running fast or down a slope takes in air and goes whitish; standing water keeps its own colour. */
    private static int churned(ChannelEntity part) {
        int color = part.waterColor();
        if (part.flow() == 0) {
            return color;
        }
        float slope = Math.max(part.inletOffset() - part.outletOffset(), part.residualFoam());
        float air = FlumeFall.aeration(part.currentFlow(), slope);
        return FastColor.ARGB32.lerp(air, color, 0xFFF4FAFC);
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

    private static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int color,
        Section a, Section b, float x0, float h0, float x1, float h1, float from, float to) {
        strip(p, out, sprite, light, color, color, a, b, x0, h0, x1, h1, from, to);
    }

    private static final int CLEAR = 16;

    static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int colorA, int colorB,
        Section a, Section b, float x0, float h0, float x1, float h1, float from, float to) {
        strip(p, out, sprite, light, light, colorA, colorB, a, b, x0, h0, x1, h1, from, to);
    }

    static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int lightA, int lightB, int colorA, int colorB,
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
        out.addVertex(p, a.x + a.w*x0, a.y + a.dy*h0, a.z + a.dz*h0).setColor(colorA).setUv(u0, v0).setLight(lightA).setNormal(p, nx, ny, nz);
        out.addVertex(p, a.x + a.w*x1, a.y + a.dy*h1, a.z + a.dz*h1).setColor(colorA).setUv(u1, v0).setLight(lightA).setNormal(p, nx, ny, nz);
        out.addVertex(p, b.x + b.w*x1, b.y + b.dy*h1, b.z + b.dz*h1).setColor(colorB).setUv(u1, v1).setLight(lightB).setNormal(p, nx, ny, nz);
        out.addVertex(p, b.x + b.w*x0, b.y + b.dy*h0, b.z + b.dz*h0).setColor(colorB).setUv(u0, v1).setLight(lightB).setNormal(p, nx, ny, nz);
    }

    @Override
    public boolean shouldRenderOffScreen(ChannelEntity channel) {
        return channel.fall(0) > 0 || channel.fall(1) > 0 || channel.fall(2) > 0 || channel.spillRate() > 0;
    }

    @Override
    public AABB getRenderBoundingBox(ChannelEntity channel) {
        int drop = Math.max(0, Math.max(channel.fall(0), Math.max(channel.fall(1), channel.fall(2))));
        var pos = channel.getBlockPos();
        int pad = channel.spillRate() > 0 ? 3 : drop > 0 ? 2 : 0;
        return new AABB(pos.getX() - pad, pos.getY() - Math.max(drop, channel.spillRate() > 0 ? 24 : pad), pos.getZ() - pad,
            pos.getX() + 1 + pad, pos.getY() + 1 + channel.inletOffset(), pos.getZ() + 1 + pad);
    }
}

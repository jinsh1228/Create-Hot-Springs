package net.createhotsprings.client;

import net.createhotsprings.flow.FlumePorts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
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

/** Local -Z is downstream. A vanilla flowing-water sprite spans two metres in each direction. */
public final class ChannelRenderer implements BlockEntityRenderer<ChannelEntity> {
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    private static final ResourceLocation CASCADE = net.createhotsprings.CreateHotSprings.id("block/thermal_cascade");
    private static final ResourceLocation FOAM = ResourceLocation.withDefaultNamespace("block/water_still");

    public ChannelRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(ChannelEntity channel, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (channel.amount() == 0 && channel.flow() == 0) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var water = atlas.apply(FLOW);
        var out = buffers.getBuffer(RenderType.translucent());
        var facing = channel.facing();
        float time = (channel.getLevel().getGameTime() % 2000 + partial) / 20f;
        float width = width(channel);
        float y = depth(channel);
        int color = channel.waterColor();
        pose.pushPose();
        pose.translate(.5, 0, .5);
        if (channel.slope()) {
            run(pose, out, water, light, color, facing, .5f, y + channel.inletOffset(), -.5f, y + channel.outletOffset(), width);
            y += channel.outletOffset();
        } else {
            surface(channel, pose.last(), out, atlas.apply(FOAM), light, width, y);
        }
        if (channel.spillRate() > 0) {
            // A closed end throws the water over both side rails instead of making a full waterfall.
            float lip = .585f + channel.outletOffset();
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
            pose.translate(0, 0, -.23);
            for (var side : new Direction[]{Direction.EAST, Direction.WEST}) {
                float spread = .145f + .023f * Mth.sin(time * 9 + side.ordinal());
                run(pose, out, water, light, color, side, -.12f, lip - .025f, -.49f, lip + .04f, spread);
                run(pose, out, water, light, color, side, -.49f, lip + .04f, -.61f, lip, spread);
                run(pose, out, water, light, color, side, -.61f, lip, -.75f, lip - .34f, spread);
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
                if (channel.getLevel().getBlockEntity(impact) instanceof BathSpoutBlockEntity bath && bath.shape().whole()) {
                    bottom = (float) (bath.shape().surface(bath.water().amount()) - channel.getBlockPos().getY()) - .035f;
                }
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
                cascade(pose.last(), out, atlas.apply(CASCADE), atlas.apply(FOAM), light, channel.outgoingColor(), y, bottom,
                    channel.inletOffset() - channel.outletOffset(), width, time, channel.flow());
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static float width(ChannelEntity part) {
        return part.flow() > 0 ? .3125f : .25f;
    }

    private static float depth(ChannelEntity part) {
        if (part.spillRate() > 0) {
            return .56f;
        }
        if (part.gate()) {
            return Math.min(.39f, .11f + part.settingIndex() * .125f);
        }
        float running = .34f - .018f * part.grade() + Math.min(.10f, part.flow() * .002f);
        return part.heater() ? running : Math.max(running, .55f * part.amount() / ChannelEntity.CAPACITY);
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
            boolean incoming = index < 0 && !channel.heater() || state.hasProperty(ChannelBlock.INCOMING_LEFT)
                && (index == 1 && state.getValue(ChannelBlock.INCOMING_LEFT)
                    || index == 2 && state.getValue(ChannelBlock.INCOMING_RIGHT));
            var next = pos.relative(side);
            var neighbor = level.getBlockEntity(next) instanceof ChannelEntity other ? other : null;
            boolean wet = neighbor != null && (neighbor.flow() > 0 || neighbor.amount() > 0);
            boolean outlet = index >= 0 && ((ChannelBlock.outputs(channel.settingIndex()) & (1 << index)) != 0
                || (channel.gate() || channel.heater()) && index == 0);
            if (!incoming && (index < 0 || channel.fall(index) < 0 && !(outlet && wet && !channel.gate() && !channel.heater()))) {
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
    private record Section(float x, float y, float z, float w, float dy, float dz) { }

    private static Section section(float t, float y, float reach, float grade, float bend, float width, float time) {
        float tangent = grade + 2 * bend * t / reach;
        float thickness = (.061f + width * .36f) * (1 - .15f * t) / Mth.sqrt(1 + tangent * tangent);
        float pulse = Mth.sin(17 * t - time * 6);
        return new Section(.018f * pulse * t, y - grade * reach * t - bend * t * t, -.5f - reach * t,
            width * (1 + .04f * t + .12f * t * pulse), thickness, -tangent * thickness);
    }

    private static void cascade(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite water, TextureAtlasSprite foam,
        int light, int color, float y, float bottom, float grade, float width, float time, int flow) {
        float height = Math.max(.05f, y - bottom);
        float reach = Math.min(.88f, (.27f + .042f * Mth.sqrt(flow)) * Mth.sqrt(height)) / (1 + .48f * grade);
        reach = Math.min(reach, height / (grade + .1f));
        float bend = height - grade * reach;
        int steps = Math.min(580, 10 + Mth.ceil(height * 2.25f));
        var a = section(0, y, reach, grade, bend, width, time);
        float distance = 0;
        for (int i = 1; i <= steps; i++) {
            var b = section((float) i / steps, y, reach, grade, bend, width, time);
            float length = Mth.sqrt(Mth.square(a.y - b.y) + Mth.square(a.z - b.z));
            // Keep each tile in its own atlas rectangle, even on a very long drop.
            float v = 1 - distance;
            float next = v - length;
            strip(p, out, water, light, color, a, b, -1, 0, 1, 0, v, next);
            strip(p, out, water, light, color, a, b, 1, 0, 1, -2, v, next);
            strip(p, out, water, light, color, a, b, 1, -2, -1, -2, v, next);
            strip(p, out, water, light, color, a, b, -1, -2, -1, 0, v, next);
            float pulse = .5f + .5f * Mth.sin(8 * (y - b.y) - time * 10);
            int white = ((int) (117 + 109 * pulse) << 24) | 0xffffff;
            strip(p, out, foam, light, white, a, b, -.98f, .05f, -.76f + .18f * pulse, .05f, v, next);
            strip(p, out, foam, light, white, a, b, .68f - .1f * pulse, .05f, .98f, .05f, v, next);
            distance += length;
            if (distance + length * 1.35f > 1) {
                distance = 0;
            }
            a = b;
        }
    }

    private static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, int color,
        Section a, Section b, float x0, float h0, float x1, float h1, float from, float to) {
        float nx = (h0 - h1) * .5f;
        float ny = (x1 - x0) * .5f;
        float nz = 0;
        if (ny != 0) {
            float tilt = Math.max(.001f, Mth.sqrt(Mth.square(a.dy) + Mth.square(a.dz)));
            nz = Math.signum(ny) * a.dz / tilt;
            ny = Math.signum(ny) * a.dy / tilt;
        }
        float v0 = sprite.getV(Mth.clamp(from, 0, 1));
        float v1 = sprite.getV(Mth.clamp(to, 0, 1));
        float u0 = sprite.getU(.25f);
        float u1 = sprite.getU(Math.min(.999f, .25f + Math.abs(x1 - x0) * a.w + Math.abs(h1 - h0) * .09f));
        out.addVertex(p, a.x + a.w*x0, a.y + a.dy*h0, a.z + a.dz*h0).setColor(color).setUv(u0, v0).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, a.x + a.w*x1, a.y + a.dy*h1, a.z + a.dz*h1).setColor(color).setUv(u1, v0).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, b.x + b.w*x1, b.y + b.dy*h1, b.z + b.dz*h1).setColor(color).setUv(u1, v1).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, b.x + b.w*x0, b.y + b.dy*h0, b.z + b.dz*h0).setColor(color).setUv(u0, v1).setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public boolean shouldRenderOffScreen(ChannelEntity channel) {
        return channel.flow() > 0;
    }

    @Override
    public AABB getRenderBoundingBox(ChannelEntity channel) {
        int drop = Math.max(0, Math.max(channel.fall(0), Math.max(channel.fall(1), channel.fall(2))));
        return new AABB(channel.getBlockPos()).inflate(1, 0, 1).expandTowards(0, -drop, 0)
            .expandTowards(0, channel.inletOffset(), 0);
    }
}

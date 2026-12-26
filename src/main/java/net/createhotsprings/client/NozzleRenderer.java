package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The thin stream of a shower spout: the arc of a flume's waterfall, narrowed to a few pixels, from the pipe's open front down to the water. */
public final class NozzleRenderer implements BlockEntityRenderer<NozzleEntity> {
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    private static final ResourceLocation CASCADE = CreateHotSprings.id("block/thermal_cascade");
    /** The height of the water in the channel, and half the width of the stream. */
    public static final float AXIS = .3f;
    public static final float HALF_WIDTH = .14f;

    private static final ChannelRenderer.Section ROCK_LEFT = rockSection(3);
    private static final ChannelRenderer.Section ROCK_RIGHT = rockSection(1);
    private static final ChannelRenderer.Section ROCK_LIP = rockSection(0);

    public NozzleRenderer(BlockEntityRendererProvider.Context context) { }

    private static ChannelRenderer.Section rockSection(int z) {
        var rock = NozzleBlock.Kind.ROCK;
        return new ChannelRenderer.Section(0, rock.waterY(), (z - 8) / 16f, rock.channelHalf(), (rock.waterY() - 4 / 16f) / 2, 0);
    }

    @Override
    public void render(NozzleEntity nozzle, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MineralFilm.nozzle(nozzle, pose, buffers, light);
        if (nozzle.flow() <= 0 || nozzle.getLevel() == null) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        float bottom = nozzle.bottom() - nozzle.getBlockPos().getY();
        float time = (nozzle.getLevel().getGameTime() % 2000 + partial) / 20f;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        // Local -Z is the way the pipe points, as it is for a flume.
        pose.mulPose(Axis.YP.rotationDegrees(180 - nozzle.facing().toYRot() - (nozzle.kind().diagonal() ? 45 : 0)));
        // The water in the open channel, seen from above, running out through the cut front into the arc.
        var flow = atlas.apply(FLOW);
        var out = ShaderWater.surface(nozzle.getLevel(), buffers);
        var kind = nozzle.kind();
        float y = kind.waterY();
        float half = kind.channelHalf();
        int color = nozzle.waterColor();
        float depth = switch (kind) {
            case LOG, ROCK -> y - 4 / 16f;
            case MASU -> y - 5 / 16f;
            default -> 0;
        };
        int surface = depth > 0 ? color | 0xff000000 : color;
        var p = pose.last();
        float back = .5f;
        if (kind == NozzleBlock.Kind.MASU) {
            // The pool spans the box. Only the middle eight pixels run on through the notch.
            back = -4 / 16f;
            float edge = 6 / 16f;
            out.addVertex(p, -edge, y, .5f).setColor(surface).setUv(flow.getU(0), flow.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
            out.addVertex(p, edge, y, .5f).setColor(surface).setUv(flow.getU(.5f), flow.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
            out.addVertex(p, edge, y, back).setColor(surface).setUv(flow.getU(.5f), flow.getV(.5f)).setLight(light).setNormal(p, 0, 1, 0);
            out.addVertex(p, -edge, y, back).setColor(surface).setUv(flow.getU(0), flow.getV(.5f)).setLight(light).setNormal(p, 0, 1, 0);
        } else if (kind == NozzleBlock.Kind.ROCK) {
            // The two rocks end at different distances from the lip, leaving the sides of the water exposed.
            back = 1 / 16f;
            float end = (back - ROCK_LIP.z()) / 2;
            ChannelRenderer.strip(p, out, flow, light, surface, surface, ROCK_LEFT, ROCK_LIP, -1, -2, -1, 0, (back - ROCK_LEFT.z()) / 2, end);
            ChannelRenderer.strip(p, out, flow, light, surface, surface, ROCK_RIGHT, ROCK_LIP, 1, 0, 1, -2, (back - ROCK_RIGHT.z()) / 2, end);
        } else if (kind == NozzleBlock.Kind.SEAT) {
            // Down the back of the seat in a thin film, out of the slot along its top.
            back = 3 / 16f;
            float z = back - .012f;
            float top = 15 / 16f;
            float down = -time * .9f % 1;
            float v0 = down < 0 ? down + 1 : down;
            float length = (top - y) / 2;
            v0 = v0 / 2;
            out.addVertex(p, half, top, z).setColor(color).setUv(flow.getU(0), flow.getV(v0)).setLight(light).setNormal(p, 0, 0, -1);
            out.addVertex(p, half, y, z).setColor(color).setUv(flow.getU(0), flow.getV(v0 + length)).setLight(light).setNormal(p, 0, 0, -1);
            out.addVertex(p, -half, y, z).setColor(color).setUv(flow.getU(.5f), flow.getV(v0 + length)).setLight(light).setNormal(p, 0, 0, -1);
            out.addVertex(p, -half, top, z).setColor(color).setUv(flow.getU(.5f), flow.getV(v0)).setLight(light).setNormal(p, 0, 0, -1);
        }
        // The sprite runs by itself, down the way its v grows.
        float brink = (back + .5f) / 2;
        FallLip lip = null;
        if (!kind.diagonal()) {
            out.addVertex(p, -half, y, back).setColor(surface).setUv(flow.getU(0), flow.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
            out.addVertex(p, half, y, back).setColor(surface).setUv(flow.getU(.5f), flow.getV(0)).setLight(light).setNormal(p, 0, 1, 0);
            out.addVertex(p, half, y, -.5f).setColor(surface).setUv(flow.getU(.5f), flow.getV(brink)).setLight(light).setNormal(p, 0, 1, 0);
            out.addVertex(p, -half, y, -.5f).setColor(surface).setUv(flow.getU(0), flow.getV(brink)).setLight(light).setNormal(p, 0, 1, 0);
            lip = new FallLip(flow, new FallLip.Skin(.25f, brink, .25f / half, 0, 0, .5f), surface, light, depth);
        }
        int flowing = Math.max(2, nozzle.flow() / 3);
        float reach = ChannelEntity.fallReach(flowing, y - bottom, 0);
        var front = nozzle.facing();
        // Of a stream that runs between two sides the little that misses a flume is not worth a cut.
        var flume = kind.diagonal() ? null : nozzle.caught(y);
        ChannelRenderer.cascade(pose.last(), ShaderWater.falling(nozzle.getLevel(), buffers), atlas.apply(CASCADE), light,
            color, y, bottom, 0, depth > 0 ? half : kind.streamHalf(), flowing, lip, flume, FallTear.out(nozzle.getLevel(), buffers, flume));
        pose.popPose();
        float away = flume == null ? .5f + reach : flume.strike(.5f + reach);
        var turned = front.getClockWise();
        float dx = kind.diagonal() ? (front.getStepX() + turned.getStepX()) * Mth.SQRT_OF_TWO / 2 : front.getStepX();
        float dz = kind.diagonal() ? (front.getStepZ() + turned.getStepZ()) * Mth.SQRT_OF_TWO / 2 : front.getStepZ();
        var at = nozzle.getBlockPos();
        JetFoot.land(nozzle, 0, new Vec3(at.getX() + .5 + dx * away, nozzle.bottom(), at.getZ() + .5 + dz * away), dx, dz, kind.streamHalf(),
            ChannelEffects.jetForce(y - bottom, nozzle.flow(), kind.streamHalf()), pose, buffers);
        if (flume != null) {
            ChannelRenderer.spills(nozzle.getLevel(), at, nozzle, 0, flume, front, y, bottom, reach, kind.streamHalf(), nozzle.flow(), pose, buffers);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(NozzleEntity nozzle) {
        return nozzle.flow() > 0;
    }

    @Override
    public AABB getRenderBoundingBox(NozzleEntity nozzle) {
        var pos = nozzle.getBlockPos();
        int drop = Math.max(0, nozzle.fall());
        return new AABB(pos.getX() - 2, pos.getY() - Math.max(drop + 1, nozzle.beside()), pos.getZ() - 2, pos.getX() + 3, pos.getY() + 1, pos.getZ() + 3);
    }
}

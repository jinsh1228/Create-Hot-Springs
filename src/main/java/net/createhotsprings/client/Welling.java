package net.createhotsprings.client;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.UpwardVentBlock;
import net.createhotsprings.bath.VentRock;
import net.createhotsprings.flow.VentEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** The water where it leaves the vents of a natural pool: the surface heaves and foams over them, and an upward vent throws it into the air. */
final class Welling {
    /** Blocks within which the troubled water over a vent is drawn. */
    private static final double RANGE = 48;
    /** Of the strands a fountain is made of, those that run up and over, and the turn from one to the next. */
    private static final int STRANDS = 28;
    private static final float TURN = 2.39996f;
    private static final int STEPS = 11;
    /** Pieces of the sprite of falling water to a length of it. */
    private static final int PER_TILE = 4 * ChannelRenderer.CASCADE_BLOCKS;
    private static final Vector3f NORMAL = new Vector3f();

    private Welling() { }

    static void draw(BathSpoutBlockEntity spout, double surface, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        var state = spout.getBlockState();
        var shape = spout.shape();
        if (state.getBlock() instanceof UpwardVentBlock) {
            if (!spout.covered(spout.getBlockPos().above())) {
                fountain(spout, surface, partialTick, pose, buffers);
            }
        } else if (spout.vent()) {
            swell(spout, 0, spout.getBlockPos(), spout.facing(), surface, pose, buffers);
        }
        int branch = 1;
        for (var mouth : shape.mouths()) {
            var facing = VentRock.mouth(spout.getLevel().getBlockState(mouth));
            if (facing != null) {
                swell(spout, ++branch, mouth, facing, surface, pose, buffers);
            }
        }
    }

    /** The water that comes out of a wall runs forward, and that out of the bed rises straight up and spreads. */
    private static void swell(BathSpoutBlockEntity spout, int branch, BlockPos vent, Direction facing, double surface, PoseStack pose,
            MultiBufferSource buffers) {
        var strike = VentEffects.strike(vent, facing, surface);
        boolean world = spout.getLevel() == Minecraft.getInstance().level;
        if (world && !strike.closerThan(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), RANGE)
                || spout.covered(vent.relative(facing))) {
            return;
        }
        float force = VentEffects.force(vent, facing, surface);
        boolean up = facing == Direction.UP;
        JetFoot.land(spout, branch, strike, up ? 1 : facing.getStepX(), up ? 0 : facing.getStepZ(), up ? .3f : .26f, force, pose, buffers);
    }

    private static final org.joml.Matrix4f CLIP = new org.joml.Matrix4f();
    private static final org.joml.FrustumIntersection FRUSTUM = new org.joml.FrustumIntersection();

    private static void fountain(BathSpoutBlockEntity spout, double surface, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        var level = spout.getLevel();
        var pos = spout.getBlockPos();
        var mc = Minecraft.getInstance();
        boolean world = level == mc.level;
        if (world) {
            var eye = mc.gameRenderer.getMainCamera().getPosition();
            double rx = pos.getX() + .5 - eye.x;
            double ry = surface + UpwardVentBlock.HEIGHT * .5 - eye.y;
            double rz = pos.getZ() + .5 - eye.z;
            if (rx * rx + ry * ry + rz * rz > RANGE * RANGE) {
                return;
            }
            if (LakeSteam.canCull()) {
                CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                    .mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
                FRUSTUM.set(CLIP, false);
                if (!FRUSTUM.testSphere((float) rx, (float) ry, (float) rz, UpwardVentBlock.HEIGHT + 1.5f)) {
                    return;
                }
            }
        }
        float time = (level.getGameTime() % 24000 + partialTick) / 20f;
        var sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ChannelRenderer.CASCADE);
        var out = ShaderWater.falling(level, buffers);
        int color = BathWaterColor.of(spout.water());
        int light = world ? WaterParticle.lightAt(mc.level, pos.getX(), pos.getY() + 2, pos.getZ()) : LevelRenderer.getLightColor(level, pos.above(2));
        float foot = (float) (surface - pos.getY()) - .06f;
        // The springs of two pools do not beat together.
        float beat = time + (pos.asLong() & 63);
        float surge = .86f + .09f * Mth.sin(beat * 2.3f) + .05f * Mth.sin(beat * 5.9f + 1);
        pose.pushPose();
        pose.translate(.5, foot, .5);
        for (int i = 0; i < STRANDS; i++) {
            float roll = Mth.frac(Mth.sin(i * 12.9898f + 3.7f) * 43758.55f);
            float other = Mth.frac(roll * 13.1f);
            float height = UpwardVentBlock.HEIGHT * surge * (i < 4 ? .94f + .1f * roll : .55f + .42f * roll) * (1 + .05f * Mth.sin(beat * 7 + i * 1.9f));
            float reach = i < 4 ? .22f + .2f * other : .42f + .55f * other;
            strand(pose.last(), out, sprite, light, color, i * TURN + .25f * other, height, reach, .032f + .026f * other, (int) (roll * 97));
        }
        pose.popPose();
        var strike = new Vec3(pos.getX() + .5, surface, pos.getZ() + .5);
        JetFoot.land(spout, 0, strike, 1, 0, .34f, .42f, pose, buffers);
        JetFoot.land(spout, 1, strike, 0, 1, .34f, .42f, pose, buffers);
    }

    /** A strand of water thrown up in the middle and falling back at a distance from it: two crossed ribbons that widen on their way. */
    private static void strand(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, int light, int color, float turn, float height, float reach,
            float width, int shift) {
        float cos = Mth.cos(turn);
        float sin = Mth.sin(turn);
        float arc = 2 * height + .4f * reach;
        float beforeR = 0;
        float beforeY = 0;
        float beforeW = width * .7f;
        int beforeColor = ChannelRenderer.aerated(color, .7f, arc);
        for (int step = 1; step <= STEPS; step++) {
            float t = (float) step / STEPS;
            float r = reach * t;
            float y = 4 * height * t * (1 - t);
            float w = width * (.7f + 1.2f * t);
            int next = ChannelRenderer.aerated(color, .7f + 1.5f * t * arc, arc);
            if (step == STEPS) {
                next = next & 0xFFFFFF | 0x10000000;
            }
            int piece = (step - 1 + shift) % PER_TILE;
            float v0 = sprite.getV(ChannelRenderer.cascadeV((float) piece / PER_TILE));
            float v1 = sprite.getV(ChannelRenderer.cascadeV((piece + 1f) / PER_TILE));
            // Across the way it is thrown, and along it.
            ribbon(pose, out, sprite, light, cos, sin, beforeR, beforeY, beforeW, beforeColor, r, y, w, next, v0, v1, -sin, cos);
            ribbon(pose, out, sprite, light, cos, sin, beforeR, beforeY, beforeW, beforeColor, r, y, w, next, v0, v1, cos, sin);
            beforeR = r;
            beforeY = y;
            beforeW = w;
            beforeColor = next;
        }
    }

    /** One length of a ribbon, seen from both sides. */
    private static void ribbon(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, int light, float cos, float sin, float r0, float y0,
            float w0, int color0, float r1, float y1, float w1, int color1, float v0, float v1, float ax, float az) {
        float u0 = sprite.getU(.25f);
        float u1 = sprite.getU(.25f + 2 * w1);
        float x0 = cos * r0;
        float z0 = sin * r0;
        float x1 = cos * r1;
        float z1 = sin * r1;
        for (int way = 1; way >= -1; way -= 2) {
            NORMAL.set(-az * way, .35f, ax * way).normalize();
            vertex(pose, out, x0 - ax * w0 * way, y0, z0 - az * w0 * way, color0, u0, v0, light);
            vertex(pose, out, x0 + ax * w0 * way, y0, z0 + az * w0 * way, color0, u1, v0, light);
            vertex(pose, out, x1 + ax * w1 * way, y1, z1 + az * w1 * way, color1, u1, v1, light);
            vertex(pose, out, x1 - ax * w1 * way, y1, z1 - az * w1 * way, color1, u0, v1, light);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, int color, float u, float v, int light) {
        out.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setLight(light).setNormal(pose, NORMAL.x, NORMAL.y, NORMAL.z);
    }
}

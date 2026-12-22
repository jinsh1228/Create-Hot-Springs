package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.WeakHashMap;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** Cosmetic drift is local. Only additions and emptying the bath need network updates. */
final class YuzuRenderer {
    private static final WeakHashMap<BathSpoutBlockEntity, YuzuRenderer> POOLS = new WeakHashMap<>();
    private static final ResourceLocation SKIN = ResourceLocation.withDefaultNamespace("block/white_wool");
    private final ArrayList<Fruit> fruits = new ArrayList<>();
    private final Long2ObjectOpenHashMap<Fruit> grid = new Long2ObjectOpenHashMap<>();
    private long last = Long.MIN_VALUE;

    private static class Fruit {
        double x, z, vx, vz, oldX, oldZ;
        final double phase;
        final Vec3 origin;
        Fruit next;
        boolean visible = true;
        int surfaceLight;

        Fruit(Vec3 p, int i) {
            origin = p;
            x = oldX = p.x;
            z = oldZ = p.z;
            phase = i * 2.39996;
            vx = .019 * Math.cos(phase);
            vz = .019 * Math.sin(phase);
        }

        void repel(double dx, double dz, double range, double force) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d >= range) {
                return;
            }
            if (d < .0001) {
                dx = Math.cos(phase);
                dz = Math.sin(phase);
                d = 1;
                force *= range;
            } else {
                force *= range - d;
            }
            vx += dx * force / d;
            vz += dz * force / d;
        }
    }

    private static boolean wet(BathSpoutBlockEntity bath, double x, double z, double top) {
        int i = (int) Math.floor(x), j = (int) Math.floor(z);
        return bath.shape().contains(i, j) && bath.shape().bottomY(i, j) < top
            && !bath.covered(net.minecraft.core.BlockPos.containing(i, bath.rimY() - 1, j));
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private void step(BathSpoutBlockEntity bath, double top, long time) {
        grid.clear();
        for (Fruit f : fruits) {
            f.next = grid.put(key((int) Math.floor(f.x * 4), (int) Math.floor(f.z * 4)), f);
        }
        for (Fruit f : fruits) {
            f.oldX = f.x;
            f.oldZ = f.z;
            int x = (int) Math.floor(f.x * 4), z = (int) Math.floor(f.z * 4);
            for (int i = x - 1; i <= x + 1; i++) {
                for (int j = z - 1; j <= z + 1; j++) {
                    int n = 0;
                    for (Fruit b = grid.get(key(i, j)); b != null && n++ < 8; b = b.next) {
                        if (b != f) {
                            f.repel(f.x - b.x, f.z - b.z, .23, .045);
                        }
                    }
                }
            }
            for (var p : bath.getLevel().players()) {
                if (!p.isSpectator() && p.getY() < top + .1 && p.getBoundingBox().maxY > top) {
                    f.repel(f.x - p.getX(), f.z - p.getZ(), .78, .054);
                }
            }
            double wave = time * .037 + f.phase;
            f.vx += Math.sin(wave) * .00027;
            f.vz += Math.cos(wave * .73) * .00027;
            double drag = Math.max(1.11, Math.hypot(f.vx, f.vz) / .09);
            f.vx /= drag;
            f.vz /= drag;
        }
        for (Fruit f : fruits) {
            if (wet(bath, f.x + f.vx + Math.copySign(.105, f.vx), f.z, top)) {
                f.x += f.vx;
            } else {
                f.vx *= -.4;
            }
            if (wet(bath, f.x, f.z + f.vz + Math.copySign(.105, f.vz), top)) {
                f.z += f.vz;
            } else {
                f.vz *= -.4;
            }
            f.visible = wet(bath, f.x, f.z, top);
            // The inlet itself may be buried in a dark wall or below the floor.
            if (f.visible) {
                f.surfaceLight = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(),
                    net.minecraft.core.BlockPos.containing(f.x, top + .12, f.z));
            }
        }
    }

    static void draw(BathSpoutBlockEntity bath, float partial, PoseStack stack, MultiBufferSource buffers, int fallbackLight) {
        var points = bath.yuzu();
        if (points.isEmpty()) {
            POOLS.remove(bath);
            return;
        }
        var pool = POOLS.computeIfAbsent(bath, k -> new YuzuRenderer());
        if (pool.fruits.size() > points.size() || (!pool.fruits.isEmpty()
                && !pool.fruits.getFirst().origin.equals(points.getFirst()))) {
            pool.fruits.clear();
        }
        for (int i = pool.fruits.size(); i < points.size(); i++) {
            pool.fruits.add(new Fruit(points.get(i), i));
        }
        double top = bath.shape().surface(bath.water().amount());
        long time = bath.getLevel().getGameTime();
        if (pool.last != time) {
            pool.step(bath, top, time);
            pool.last = time;
        }
        var origin = bath.getBlockPos();
        var out = buffers.getBuffer(RenderType.solid());
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(SKIN);
        for (Fruit f : pool.fruits) {
            if (!f.visible) {
                continue;
            }
            float x = (float) (f.oldX - origin.getX() + (f.x - f.oldX) * partial);
            float z = (float) (f.oldZ - origin.getZ() + (f.z - f.oldZ) * partial);
            double wave = (time + partial) * .12 + f.phase;
            float y = (float) (top - origin.getY() + .027 + .011 * Math.sin(wave));
            stack.pushPose();
            stack.translate(x, y, z);
            stack.mulPose(com.mojang.math.Axis.YP.rotation((float) (f.phase + .28 * Math.cos(wave * .48))));
            stack.mulPose(com.mojang.math.Axis.XP.rotation((float) (.12 * Math.sin(wave) + f.vz * 3)));
            for (var v : MESH) {
                out.addVertex(stack.last(), v.x, v.y, v.z).setColor(v.color).setUv(sprite.getU(v.u), sprite.getV(v.v))
                    .setLight(f.surfaceLight == 0 ? fallbackLight : f.surfaceLight).setNormal(stack.last(), 0, 1, 0);
            }
            stack.popPose();
        }
    }

    private record Vertex(float x, float y, float z, float u, float v, int color) {}
    private static final ArrayList<Vertex> MESH = new ArrayList<>();
    static {
        float[] radius = {0, .085f, .119f, .113f, .071f, 0};
        float[] height = {-.1f, -.078f, -.026f, .047f, .091f, .101f};
        int[] colors = {0xffbe7517, 0xffdc8e13, 0xffffb911, 0xffffd429, 0xffffe257};
        for (int band = 0; band < colors.length; band++) {
            for (int side = 0; side < 8; side++) {
                int color = colors[band] - (side % 3) * 0x040700;
                for (int k = 0; k < 4; k++) {
                    int ring = band + (k == 1 || k == 2 ? 1 : 0);
                    double a = (side + k / 2) * Math.PI / 4;
                    MESH.add(new Vertex(radius[ring] * (float) Math.cos(a), height[ring],
                        radius[ring] * (float) Math.sin(a), k / 2, ring - band, color));
                }
            }
        }
        MESH.add(new Vertex(-.026f,.102f,0,0,0,0xff476426));
        MESH.add(new Vertex(.033f,.116f,.029f,0,1,0xff678334));
        MESH.add(new Vertex(.088f,.122f,0,1,1,0xff95ab42));
        MESH.add(new Vertex(.025f,.114f,-.029f,1,0,0xff547729));
    }
}

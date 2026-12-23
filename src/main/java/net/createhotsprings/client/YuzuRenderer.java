package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.WeakHashMap;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.YuzuFlow;
import net.createhotsprings.network.YuzuPickup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** Cosmetic drift and the trip over the rim are local. The server sends changes to the fruit inventory. */
final class YuzuRenderer {
    private static final WeakHashMap<BathSpoutBlockEntity, YuzuRenderer> POOLS = new WeakHashMap<>();
    private static final ResourceLocation SKIN = ResourceLocation.withDefaultNamespace("block/white_wool");
    private final ArrayList<Fruit> fruits = new ArrayList<>();
    private final ArrayList<Fruit> departing = new ArrayList<>();
    private List<Vec3> known = List.of();
    private long washed;
    private int nextPhase;
    private final Long2ObjectOpenHashMap<Fruit> grid = new Long2ObjectOpenHashMap<>();
    private long last = Long.MIN_VALUE;

    private static class Fruit {
        double x, z, vx, vz, oldX, oldZ;
        final double phase;
        Vec3 origin;
        List<Vec3> path;
        int waypoint;
        int fall;
        double y, oldY, rimY;
        double scale = 1, oldScale = 1;
        Fruit next;
        boolean visible = true;
        boolean floating;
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
            f.floating = wet(bath, f.x, f.z, top);
            if (!f.floating) {
                f.visible = bath.shape().contains((int) Math.floor(f.x), (int) Math.floor(f.z));
                f.oldX = f.x;
                f.oldZ = f.z;
                f.vx = f.vz = 0;
                f.surfaceLight = net.minecraft.client.renderer.LevelRenderer.getLightColor(bath.getLevel(),
                    net.minecraft.core.BlockPos.containing(f.x, Math.max(top, bath.shape().bottomY((int) Math.floor(f.x), (int) Math.floor(f.z))) + .1, f.z));
                continue;
            }
            f.next = grid.put(key((int) Math.floor(f.x * 4), (int) Math.floor(f.z * 4)), f);
        }
        for (Fruit f : fruits) {
            if (!f.floating) {
                continue;
            }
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
            if (!f.floating) {
                continue;
            }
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

    static void pick(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (!event.isUseItem() || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || player == null || player.isSpectator() || !player.getMainHandItem().isEmpty()) {
            return;
        }
        var start = player.getEyePosition();
        var end = start.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        double nearest = start.distanceToSqr(end);
        if (mc.hitResult != null && mc.hitResult.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            nearest = Math.min(nearest, start.distanceToSqr(mc.hitResult.getLocation()));
        }
        YuzuPickup request = null;
        for (var entry : POOLS.entrySet()) {
            var bath = entry.getKey();
            if (bath == null || bath.isRemoved() || bath.getLevel() != mc.level || !bath.shape().whole()
                    || bath.yuzu().isEmpty() || !bath.shape().bounds().inflate(.3).intersects(new net.minecraft.world.phys.AABB(start, end).inflate(.2))) {
                continue;
            }
            double top = bath.shape().surface(bath.water().amount());
            var list = entry.getValue().fruits;
            for (int i = 0; i < Math.min(list.size(), bath.yuzu().size()); i++) {
                var f = list.get(i);
                if (!f.visible) {
                    continue;
                }
                double y = Math.max(top + .03, bath.shape().bottomY((int) Math.floor(f.x), (int) Math.floor(f.z)) + .105);
                var hit = net.minecraft.world.phys.AABB.ofSize(new Vec3(f.x, y, f.z), .38, .32, .38).clip(start, end);
                if (hit.isPresent() && start.distanceToSqr(hit.get()) < nearest) {
                    nearest = start.distanceToSqr(hit.get());
                    request = new YuzuPickup(bath.getBlockPos(), i, YuzuPickup.key(f.origin), f.x, f.z);
                }
            }
        }
        if (request != null) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(request);
            event.setCanceled(true);
        }
    }

    private void reconcile(BathSpoutBlockEntity bath, double top) {
        var points = bath.yuzu();
        if (known.equals(points) && washed == bath.yuzuWashed()) {
            return;
        }
        int lost = (int) Math.clamp(bath.yuzuWashed() - washed, 0, fruits.size());
        if (lost > 0) {
            var flow = new YuzuFlow(bath, YuzuFlow.openEdges(bath));
            // The server knows spawn points, while the client knows where players have pushed the fruit.
            // Pick the outermost currently visible fruit and preserve the positions of all survivors.
            var ordered = new ArrayList<>(fruits);
            ordered.sort(java.util.Comparator.comparingDouble(f -> flow.distance(new Vec3(f.x, top, f.z))));
            var removed = new java.util.HashSet<Fruit>();
            for (int i = 0; i < lost; i++) {
                var f = ordered.get(i);
                removed.add(f);
                f.path = flow.path(f.x, f.z);
                f.y = f.oldY = top + .027;
                f.rimY = bath.rimY();
                departing.add(f);
            }
            fruits.removeIf(removed::contains);
        }

        // Match points as a multiset because several fruit can be added at precisely the same position.
        var byOrigin = new HashMap<Long, ArrayDeque<Fruit>>();
        for (var f : fruits) {
            byOrigin.computeIfAbsent(YuzuPickup.key(f.origin), k -> new ArrayDeque<>()).add(f);
        }
        var matched = new ArrayList<Fruit>();
        var unmatched = new ArrayList<Integer>();
        for (var point : points) {
            var candidates = byOrigin.get(YuzuPickup.key(point));
            if (candidates == null || candidates.isEmpty()) {
                unmatched.add(matched.size());
                matched.add(null);
            } else {
                matched.add(candidates.removeFirst());
            }
        }
        // When the client chose a different fruit for the spill, retain the unmatched survivors too.
        var remaining = new ArrayDeque<Fruit>();
        if (lost > 0) {
            for (var candidates : byOrigin.values()) {
                remaining.addAll(candidates);
            }
        }
        for (int index : unmatched) {
            var point = points.get(index);
            var f = remaining.pollFirst();
            if (f == null) {
                f = new Fruit(point, nextPhase++);
            }
            f.origin = point;
            matched.set(index, f);
        }
        fruits.clear();
        fruits.addAll(matched);
        known = List.copyOf(points);
        washed = bath.yuzuWashed();
    }

    private void stepDeparting(BathSpoutBlockEntity bath) {
        for (var f : departing) {
            f.oldX = f.x;
            f.oldZ = f.z;
            f.oldY = f.y;
            f.oldScale = f.scale;
            if (f.waypoint < f.path.size()) {
                var target = f.path.get(f.waypoint);
                double dx = target.x - f.x;
                double dz = target.z - f.z;
                double distance = Math.hypot(dx, dz);
                if (f.waypoint >= f.path.size() - 2) {
                    f.y = Math.min(f.rimY + .13, f.y + .06);
                }
                if (distance <= .14) {
                    f.x = target.x;
                    f.z = target.z;
                    f.waypoint++;
                } else {
                    f.x += dx * .14 / distance;
                    f.z += dz * .14 / distance;
                }
            } else {
                f.fall++;
                if (!f.path.isEmpty()) {
                    double drop = Math.min(.5, .035 * f.fall);
                    var below = net.minecraft.core.BlockPos.containing(f.x, f.y - drop - .1, f.z);
                    if (bath.getLevel().hasChunkAt(below) && bath.getLevel().getBlockState(below)
                            .getCollisionShape(bath.getLevel(), below).isEmpty()) {
                        f.y -= drop;
                    }
                }
                f.scale = Math.max(0, 1 - f.fall / 12.0);
            }
        }
        departing.removeIf(f -> f.fall > 12);
    }

    static void draw(BathSpoutBlockEntity bath, float partial, PoseStack stack, MultiBufferSource buffers, int fallbackLight) {
        var pool = POOLS.get(bath);
        if (pool == null) {
            if (bath.yuzu().isEmpty()) {
                return;
            }
            pool = new YuzuRenderer();
            pool.washed = bath.yuzuWashed();
            POOLS.put(bath, pool);
        }
        double top = bath.shape().surface(bath.water().amount());
        long time = bath.getLevel().getGameTime();
        if (pool.last != time) {
            pool.reconcile(bath, top);
            pool.step(bath, top, time);
            pool.stepDeparting(bath);
            pool.last = time;
        }
        if (pool.fruits.isEmpty() && pool.departing.isEmpty()) {
            POOLS.remove(bath);
            return;
        }
        var origin = bath.getBlockPos();
        var out = buffers.getBuffer(RenderType.solid());
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(SKIN);
        int floating = pool.fruits.size();
        for (int i = 0; i < floating + pool.departing.size(); i++) {
            Fruit f = i < floating ? pool.fruits.get(i) : pool.departing.get(i - floating);
            if (!f.visible && f.path == null) {
                continue;
            }
            float x = (float) (f.oldX - origin.getX() + (f.x - f.oldX) * partial);
            float z = (float) (f.oldZ - origin.getZ() + (f.z - f.oldZ) * partial);
            double wave = (time + partial) * .12 + f.phase;
            float y = (float) (top - origin.getY() + .027 + .011 * Math.sin(wave));
            if (f.path == null) {
                int floor = bath.shape().bottomY((int) Math.floor(f.x), (int) Math.floor(f.z));
                if (top <= floor + .08) {
                    y = floor - origin.getY() + .105f;
                    wave = f.phase;
                }
            } else {
                y = (float) (f.oldY + (f.y - f.oldY) * partial - origin.getY());
            }
            stack.pushPose();
            stack.translate(x, y, z);
            float scale = (float) (f.oldScale + (f.scale - f.oldScale) * partial);
            stack.scale(scale, scale, scale);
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

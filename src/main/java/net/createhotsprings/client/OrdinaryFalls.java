package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.StreamChunk.Water;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.createhotsprings.flow.ChannelEffects;

public final class OrdinaryFalls {
    // Section workers only see their one-block border. Resolve the full drop on the client thread.
    private static final Set<BlockPos> candidates = ConcurrentHashMap.newKeySet();
    private static volatile Map<Long, Water> active = Map.of();

    private OrdinaryFalls() {}

    private static boolean falling(FluidState state) {
        return state.is(Fluids.FLOWING_WATER) && state.getValue(FlowingFluid.FALLING);
    }

    public static boolean replace(BlockAndTintGetter level, BlockPos pos, FluidState state) {
        if (falling(state) && !falling(level.getFluidState(pos.above()))) {
            candidates.add(pos.above());
        }
        if (active.isEmpty() || state.isSource()) return false;
        var fall = active.get(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
        return fall != null && pos.getY() > fall.surface() && pos.getY() <= fall.top();
    }

    /**
     * The surface of the water into which a fall comes down. The game leaves it out where water stands above, but the fall that is drawn in its place
     * does not cover it.
     */
    public static void pool(BlockAndTintGetter level, BlockPos pos, VertexConsumer out) {
        if (active.isEmpty()) return;
        var fall = active.get(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
        if (fall == null || pos.getY() != fall.surface()) return;
        var still = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        int light = LevelRenderer.getLightColor(level, pos.above());
        int color = 0xFF000000 | BiomeColors.getAverageWaterColor(level, pos);
        float y = SectionPos.sectionRelative(pos.getY()) + 1;
        // Seen from above and from below.
        for (int i = 0; i < 8; i++) {
            int corner = i < 4 ? i : 7 - i;
            int u = corner >> 1;
            int v = corner == 1 || corner == 2 ? 1 : 0;
            out.addVertex(SectionPos.sectionRelative(pos.getX()) + u, y, SectionPos.sectionRelative(pos.getZ()) + v).setColor(color)
                .setUv(still.getU(u), still.getV(v)).setLight(light).setNormal(0, 1, 0);
        }
    }

    private static Water measure(ClientLevel level, BlockPos top) {
        if (!level.hasChunkAt(top) || !level.getBlockState(top).is(Blocks.WATER)
                || level.getFluidState(top).isSource() || falling(level.getFluidState(top))) return null;
        int feeds = 0;
        int direction = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = top.relative(side);
            if (level.hasChunkAt(edge) && level.getBlockState(edge).is(Blocks.WATER)
                    && !falling(level.getFluidState(edge)) && !falling(level.getFluidState(edge.below()))
                    && level.getFluidState(edge).getAmount() > level.getFluidState(top).getAmount()) {
                feeds |= 1 << side.get2DDataValue();
                direction = (side.get2DDataValue() * 2 + 6) % 8;
            }
        }
        if (feeds == 0) return null;
        var bottom = top.below();
        while (falling(level.getFluidState(bottom))) bottom = bottom.below();
        if (top.getY() - bottom.getY() < 3) return null;
        return new Water(top.getX() & 15, top.getZ() & 15, bottom.getY() - 1, bottom.getY(), top.getY(), direction, level.getFluidState(top).getAmount(), -1, feeds);
    }

    static boolean tick(ClientLevel level) {
        if (active.isEmpty() && candidates.isEmpty()) return false;
        var next = new HashMap<Long, Water>();
        active.forEach((key, fall) -> candidates.add(BlockPos.of(key).above(fall.top())));
        for (var top : candidates) {
            candidates.remove(top);
            var fall = measure(level, top);
            if (fall != null) next.merge(BlockPos.asLong(top.getX(), 0, top.getZ()), fall, (a,b) -> a.top() > b.top() ? a : b);
        }
        if (active.equals(next)) return false;
        var old = active;
        active = Map.copyOf(next);
        invalidate(level, old, next);
        invalidate(level, next, old);
        return true;
    }

    private static void invalidate(ClientLevel level, Map<Long, Water> before, Map<Long, Water> after) {
        before.forEach((key, fall) -> {
            if (fall.equals(after.get(key))) return;
            var chunk = new ChunkPos(BlockPos.of(key));
            FallCurtains.changedAround(chunk);
            for (int y = fall.surface() >> 4; y <= fall.top() >> 4; y++) {
                level.setSectionDirtyWithNeighbors(chunk.x, y, chunk.z);
            }
        });
    }

    static List<Water> append(long chunk, List<Water> rivers) {
        if (active.isEmpty()) return rivers;
        var all = new ArrayList<>(rivers);
        active.forEach((key, fall) -> {
            if (new ChunkPos(BlockPos.of(key)).toLong() == chunk) all.add(fall);
        });
        return all;
    }

    static FallFan.Falls fans() {
        var snapshot = active;
        return new FallFan.Falls((x,z) -> snapshot.get(BlockPos.asLong(x, 0, z)));
    }

    static void feet(ClientLevel level, StreamFoot feet, ChunkPos centre, int radius) {
        var falls = fans();
        active.forEach((key, fall) -> {
            var p = BlockPos.of(key);
            if (centre.getChessboardDistance(new ChunkPos(p)) <= radius) feet.add(falls, p.getX(), p.getZ(), fall.amount(), level);
        });
    }

    static void sound(ClientLevel level, Vec3 eye) {
        active.forEach((key, fall) -> {
            var p = BlockPos.of(key);
            double y = Math.clamp(eye.y, fall.surface() + .5, fall.top() + .5);
            var at = new Vec3(p.getX() + .5, y, p.getZ() + .5);
            if (eye.distanceToSqr(at) < 256) {
                ChannelEffects.audio.emit(level, at, ChannelEffects.WaterSound.FALL, fall.amount() * .6f, fall.top() - fall.surface(),
                    BlockPos.asLong(p.getX(), fall.top(), p.getZ()));
            }
        });
    }

    static void clear() {
        active = Map.of();
        candidates.clear();
    }
}

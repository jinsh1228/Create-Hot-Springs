package net.createhotsprings.river;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.SpringPool;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Digging in the hot ground beside a river or in a sea cave: hot water rises where the ground is taken away, no higher than the river stands. */
public final class RiverDigging {
    /** Ticks between the wisps of steam that show hot ground to a player walking over it. */
    private static final int WISP_INTERVAL = 6;
    private static final int WISP_RANGE = 14;

    private record Dug(BlockPos pos, ServerPlayer player) { }

    /** Blocks broken this tick. They are looked at once they are gone and the river has had its chance to run in. */
    private static final Map<ServerLevel, List<Dug>> DUG = new WeakHashMap<>();

    private RiverDigging() { }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level && RiverSprings.at(level, event.getPos()).isPresent()) {
            changed(level, event.getPos());
            if (digging(level, event.getPos(), event.getState())) {
                DUG.computeIfAbsent(level, ignored -> new ArrayList<>())
                    .add(new Dug(event.getPos().immutable(), event.getPlayer() instanceof ServerPlayer player ? player : null));
            }
        }
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level && RiverSprings.at(level, event.getPos()).isPresent()) {
            changed(level, event.getPos());
        }
    }

    /**
     * Whether breaking {@code state} there is digging the ground. Picking a flower or taking a torch down is not, nor is taking a stone out
     * of a dam, which has water on both its sides.
     */
    private static boolean digging(ServerLevel level, BlockPos pos, BlockState state) {
        if (!SpringPool.ground(state) && !state.is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
            return false;
        }
        return !(RiverPool.wet(level.getBlockState(pos.north())) && RiverPool.wet(level.getBlockState(pos.south()))
            || RiverPool.wet(level.getBlockState(pos.east())) && RiverPool.wet(level.getBlockState(pos.west())));
    }

    /** Has the hot gravel round a changed block look again at once, so that a dam holds as soon as it is closed. */
    private static void changed(ServerLevel level, BlockPos pos) {
        for (int x = (pos.getX() - RiverPool.MAX_WIDTH) >> 4; x <= (pos.getX() + RiverPool.MAX_WIDTH) >> 4; x++) {
            for (int z = (pos.getZ() - RiverPool.MAX_WIDTH) >> 4; z <= (pos.getZ() + RiverPool.MAX_WIDTH) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity seep && seep.riverbed()
                            && Math.abs(entity.getBlockPos().getY() - pos.getY()) <= RiverPool.MAX_DEPTH) {
                        seep.riverChanged();
                    }
                }
            }
        }
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        var dug = DUG.remove(level);
        if (dug != null) {
            for (var hole : dug) {
                if (dig(level, hole.pos()) && hole.player() != null) {
                    boolean cave = RiverSprings.at(level, hole.pos()).filter(RiverSprings.Field::cave).isPresent();
                    hole.player().displayClientMessage(Component.translatable(CreateHotSprings.MOD_ID + (cave ? ".river.cave.found" : ".river.found")), true);
                    HSAdvancements.grant(hole.player(), HSAdvancements.RIVER_SPRING);
                }
            }
        }
        if (level.getGameTime() % WISP_INTERVAL == 0) {
            for (var player : level.players()) {
                wisp(level, player);
            }
        }
    }

    /**
     * Lets the hot water rise at {@code hole}, just dug out: the ground under it turns into hot gravel, and the hole fills. Returns whether
     * it did. Above the river's level the hole stays dry, and it has to be dug deeper.
     */
    public static boolean dig(ServerLevel level, BlockPos hole) {
        var field = RiverSprings.at(level, hole);
        if (field.isEmpty() || !field.get().seeps(hole.getX(), hole.getZ()) || !RiverPool.open(level.getBlockState(hole))) {
            return false;
        }
        if (field.get().cave() && Math.abs(hole.getY() - field.get().caveSea()) > RiverPool.MAX_DEPTH) {
            // A pond on the land over the cave is not the sea in it.
            return false;
        }
        var bed = hole.below();
        if (!SpringPool.ground(level.getBlockState(bed))) {
            return false;
        }
        int river = RiverPool.riverLevel(level, hole);
        if (river == RiverPool.UNKNOWN_LEVEL) {
            return false;
        }
        level.setBlockAndUpdate(bed, HSBlocks.HOT_SPRING_GRAVEL.get().defaultBlockState());
        if (level.getBlockEntity(bed) instanceof BathSpoutBlockEntity seep) {
            seep.setRiverLevel(river);
        }
        double x = hole.getX() + 0.5;
        double z = hole.getZ() + 0.5;
        level.sendParticles(ChannelEffects.STEAM.get(), x, hole.getY() + 0.6, z, 14, 0.3, 0.3, 0.3, 0.03);
        level.playSound(null, hole, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, SoundSource.BLOCKS, 0.6f, 0.9f);
        return true;
    }

    /** Now and then a thin wisp of steam from the dry banks over hot ground, or the ledges of a cave. */
    private static void wisp(ServerLevel level, ServerPlayer player) {
        var random = level.getRandom();
        int x = player.getBlockX() + random.nextInt(2 * WISP_RANGE + 1) - WISP_RANGE;
        int z = player.getBlockZ() + random.nextInt(2 * WISP_RANGE + 1) - WISP_RANGE;
        var field = RiverSprings.at(level, x, z);
        if (field.isEmpty() || !field.get().seeps(x, z) || !level.hasChunk(x >> 4, z >> 4)) {
            return;
        }
        var ground = field.get().cave() ? SeaCaves.bed(level, x, z, field.get().caveSea())
            : new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        if (ground == null || Math.abs(ground.getY() - player.getBlockY()) > WISP_RANGE || !SpringPool.ground(level.getBlockState(ground))
            || RiverPool.wet(level.getBlockState(ground.above())) || RiverPool.riverLevel(level, ground.below()) == RiverPool.UNKNOWN_LEVEL) {
            return;
        }
        level.sendParticles(player, ChannelEffects.STEAM.get(), false, x + 0.5, ground.getY() + 1.1, z + 0.5, 3, 0.2, 0.05, 0.2, 0.012);
    }
}

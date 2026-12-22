package net.createhotsprings.bath;

import net.minecraft.world.level.Level;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Reads many blocks that lie close together, for one look at them: in a level it keeps the chunk of the last block, and it can tell from the
 * list of what a chunk section holds that something is nowhere in it. Never keep one beyond the look, as chunks come and go.
 */
public final class BlockCache {
    private final BlockGetter level;
    private final ServerLevel server;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private LevelChunk chunk;
    private boolean known;
    private int chunkX;
    private int chunkZ;

    public BlockCache(BlockGetter level) {
        this.level = level;
        server = level instanceof ServerLevel loaded ? loaded : null;
    }

    public BlockGetter level() {
        return level;
    }

    private LevelChunk chunk(int x, int z) {
        int cx = x >> 4;
        int cz = z >> 4;
        if (!known || cx != chunkX || cz != chunkZ) {
            known = true;
            chunkX = cx;
            chunkZ = cz;
            chunk = server.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null && server.hasChunk(cx, cz)) {
                chunk = server.getChunk(cx, cz);
            }
        }
        return chunk;
    }

    /** Whether the chunk of a column is there. Reading a block beyond that would load it. */
    public boolean loaded(int x, int z) {
        return server == null || chunk(x, z) != null;
    }

    public BlockState state(int x, int y, int z) {
        cursor.set(x, y, z);
        if (server != null && !server.isOutsideBuildHeight(y)) {
            var here = chunk(x, z);
            if (here != null) {
                return here.getBlockState(cursor);
            }
        }
        return level.getBlockState(cursor);
    }

    /**
     * Whether any block that {@code wanted} asks for may lie in the columns from {@code x0}, {@code z0} to {@code x1}, {@code z1} between two
     * heights, in the chunks that are there. It looks at what each chunk section lists, so false is certain and true is not.
     */
    public boolean mayHold(int x0, int y0, int z0, int x1, int y1, int z1, Predicate<BlockState> wanted) {
        if (server == null && !(level instanceof Level)) {
            return true;
        }
        var level = (Level) this.level;
        int low = Math.max(level.getMinSection(), y0 >> 4);
        int high = Math.min(level.getMaxSection() - 1, y1 >> 4);
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (server != null) {
                    if (chunk(cx << 4, cz << 4) == null) {
                        continue;
                    }
                } else {
                    // The levels of scenes keep their blocks elsewhere.
                    var here = level.getChunkSource().getChunkNow(cx, cz);
                    if (here == null || here.getClass() != LevelChunk.class || here.getLevel() != level) {
                        return true;
                    }
                    chunk = here;
                }
                for (int y = low; y <= high; y++) {
                    var section = chunk.getSection(level.getSectionIndexFromSectionY(y));
                    if (!section.hasOnlyAir() && section.maybeHas(wanted)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}

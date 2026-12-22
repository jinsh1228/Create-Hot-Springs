package net.createhotsprings.town;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/** Monsters never appear by themselves in the houses of a town, nor in their attics and walled gardens, whether the lamps are lit or not. */
public final class TownWatch {
    private TownWatch() {
    }

    public static void onSpawn(MobSpawnEvent.PositionCheck event) {
        var type = event.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.EVENT && type != MobSpawnType.PATROL
            || event.getEntity().getType().getCategory() != MobCategory.MONSTER || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (guarded(level, BlockPos.containing(event.getX(), event.getY(), event.getZ()))) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    /** Whether a place lies in a house of a town. Where no town is near, this is one look at the notes of the chunk. */
    public static boolean guarded(ServerLevel level, BlockPos pos) {
        var manager = level.structureManager();
        var noted = manager.getAllStructuresAt(pos);
        if (noted.isEmpty()) {
            return false;
        }
        boolean[] found = {false};
        noted.forEach((structure, starts) -> {
            if (!found[0] && structure instanceof OnsenTown) {
                manager.fillStartsForStructure(structure, starts, start -> found[0] |= inHouse(start, pos));
            }
        });
        return found[0];
    }

    private static boolean inHouse(StructureStart start, BlockPos pos) {
        if (!start.getBoundingBox().isInside(pos)) {
            return false;
        }
        for (var piece : start.getPieces()) {
            if (piece.getBoundingBox().isInside(pos) && piece instanceof TownPieces.Building building && building.building().house()) {
                return true;
            }
        }
        return false;
    }
}

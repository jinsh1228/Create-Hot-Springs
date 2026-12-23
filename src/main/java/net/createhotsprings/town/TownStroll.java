package net.createhotsprings.town;

import net.createhotsprings.registry.HSDecor;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Follow the stairs in both directions, choosing a fresh stretch of street after each stop. */
final class TownStroll {
    private TownStroll() {}

    // Resolve once from the current template, including for residents saved before outings existed.
    private static void findExit(ServerLevel world, BlockPos bed, CompoundTag plan) {
        var manager = world.structureManager();
        manager.getAllStructuresAt(bed).forEach((structure, starts) -> {
            if (structure instanceof OnsenTown) {
                manager.fillStartsForStructure(structure, starts, start -> {
                    for (var piece : start.getPieces()) {
                        if (piece instanceof TownPieces.Building inn && inn.getBoundingBox().isInside(bed)) {
                            plan.putLongArray("Exit", inn.exitRoute(bed));
                            return;
                        }
                    }
                });
            }
        });
    }

    static boolean tick(ServerLevel world, Villager v, BlockPos bed, CompoundTag plan, boolean outing) {
        if (!outing && !plan.contains("Step")) {
            return false;
        }
        if (!plan.contains("Exit")) {
            findExit(world, bed, plan);
            if (!plan.contains("Exit")) {
                plan.putLongArray("Exit", new long[0]);
            }
        }
        long[] path = plan.getLongArray("Exit");
        if (path.length == 0) {
            return false;
        }
        int step = plan.getInt("Step");
        if (outing && !plan.contains("Step")) {
            plan.remove("Visiting");
            plan.putInt("Step", 0);
        }
        // If the schedule changes in the middle of a flight of stairs, turn back
        // to the last point reached instead of insisting on the next one.
        if (!outing && !plan.getBoolean("Returning")) {
            plan.putBoolean("Returning", true);
            step = Math.max(0, step - 1);
            plan.putInt("Step", step);
        } else if (outing && plan.getBoolean("Returning")) {
            plan.remove("Returning");
            step = Math.min(path.length - 1, step + 1);
            plan.putInt("Step", step);
        }
        if (outing && step >= path.length) {
            wander(world, v, BlockPos.of(path[path.length - 1]), plan);
            return true;
        }
        plan.remove("Street");
        step = Math.min(step, path.length - 1);
        var target = BlockPos.of(path[step]);
        if (v.blockPosition().closerThan(target, 2)) {
            step += outing ? 1 : -1;
            if (step < 0) {
                plan.remove("Step");
                plan.remove("Returning");
                plan.remove("Resume");
                return false;
            }
            plan.putInt("Step", step);
            if (step == path.length) {
                return true;
            }
            target = BlockPos.of(path[step]);
        }
        if (world.hasChunkAt(target)) {
            TownResident.walk(v, target);
        }
        return true;
    }

    private static void wander(ServerLevel world, Villager v, BlockPos door, CompoundTag plan) {
        long now = world.getGameTime();
        if (plan.contains("Street")) {
            var goal = BlockPos.of(plan.getLong("Street"));
            if (v.blockPosition().closerThan(goal, 2)) {
                TownResident.stop(v);
                plan.remove("Street");
                plan.putLong("Resume", now + 30 + v.getRandom().nextInt(60));
                return;
            }
            if (now < plan.getLong("Resume") && world.hasChunkAt(goal)) {
                TownResident.walk(v, goal);
                return;
            }
            plan.remove("Street");
        }
        if (now < plan.getLong("Resume")) {
            return;
        }
        var random = v.getRandom();
        for (int i = 0; i < 40; i++) {
            var column = v.blockPosition().offset(random.nextInt(29) - 14, 0, random.nextInt(29) - 14);
            if (!world.hasChunkAt(column)) {
                continue;
            }
            var point = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            // A canopy or overhanging eave can be higher than the paving beneath it.
            if (point.getY() > column.getY() + 2) {
                point = column.above(2);
                while (point.getY() > column.getY() - 3 && world.isEmptyBlock(point.below())) {
                    point = point.below();
                }
            }
            if (!point.closerThan(door, 23) || point.closerThan(v.blockPosition(), 5)
                    || Math.abs(point.getY() - v.getBlockY()) > 7 || !world.isEmptyBlock(point)
                    || !world.isEmptyBlock(point.above())) {
                continue;
            }
            var floor = world.getBlockState(point.below());
            if (floor.is(HSDecor.get("polished_mikage_stone")) || floor.is(HSDecor.get("river_stones"))
                    || floor.is(HSDecor.get("mikage_stone")) || floor.is(Blocks.STONE_BRICKS)
                    || floor.is(Blocks.POLISHED_ANDESITE)) {
                var path = v.getNavigation().createPath(point, 0);
                if (path != null && path.canReach()) {
                    plan.putLong("Street", point.asLong());
                    plan.putLong("Resume", now + 220);
                    TownResident.walk(v, point);
                    return;
                }
                break;
            }
        }
        plan.putLong("Resume", now + 40);
    }
}

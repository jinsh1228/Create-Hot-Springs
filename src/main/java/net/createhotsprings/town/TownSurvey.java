package net.createhotsprings.town;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

/** Reads a town that already stands in a world, for the documentation's pictures and the tests. */
public final class TownSurvey {
    /** A building of the town. Its cells are those of the template. */
    public record Placed(TownBuilding building, BlockPos origin, Rotation rotation) {
        public BlockPos at(int x, int y, int z) {
            return origin.offset(new BlockPos(x, y, z).rotate(rotation));
        }
    }

    private TownSurvey() {
    }

    /** The town whose pieces cover a column. */
    public static Optional<StructureStart> find(ServerLevel level, BlockPos near) {
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var name : List.of("onsen_town", "hillside_town", "river_town")) {
            var town = structures.get(CreateHotSprings.id(name));
            for (var start : level.structureManager().startsForStructure(new net.minecraft.world.level.ChunkPos(near), structure -> structure == town)) {
                if (start.isValid()) {
                    return Optional.of(start);
                }
            }
        }
        return Optional.empty();
    }

    public static List<Placed> buildings(StructureStart start) {
        var out = new ArrayList<Placed>();
        for (var piece : start.getPieces()) {
            if (piece instanceof TownPieces.Building building) {
                out.add(new Placed(building.building(), building.templatePosition(), building.getRotation()));
            }
        }
        return out;
    }

    /** One line for every bath, tower and flow at an inlet, as they are now. Only loaded chunks are looked at. */
    public static List<String> report(ServerLevel level, StructureStart start) {
        var out = new ArrayList<String>();
        for (var placed : buildings(start)) {
            var size = placed.building().size;
            for (var inlet : placed.building().inlets) {
                var at = placed.at(inlet.x(), inlet.y(), inlet.z());
                if (level.hasChunkAt(at)) {
                    out.add(placed.building() + " inlet " + inlet.spring() + " " + at + " "
                        + (level.getBlockEntity(at) instanceof ChannelEntity channel ? "flow " + channel.flow() + " held " + channel.amount()
                            + " K " + channel.kelvin() : "is " + level.getBlockState(at)));
                }
            }
            if (placed.building() == TownBuilding.SPRING_TOWER) {
                var head = placed.at(4, 2, -1);
                for (int i = 0; i < 24 && level.hasChunkAt(head) && level.getBlockState(head).isAir(); i++) {
                    head = head.below();
                }
                out.add("SPRING_TOWER first trough " + (level.hasChunkAt(head) && level.getBlockEntity(head) instanceof ChannelEntity channel
                    ? channel.kelvin() + " flow " + channel.flow() : "is " + level.getBlockState(head)));
            }
            if (placed.building().house()) {
                var dark = new ArrayList<String>();
                for (var cell : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                    var at = placed.at(cell.getX(), cell.getY(), cell.getZ());
                    if (level.hasChunkAt(at) && dark(level, at, cell.getY() <= 3)) {
                        dark.add(cell.toShortString());
                    }
                }
                out.add(placed.building() + " dark " + dark.size() + " " + dark.subList(0, Math.min(6, dark.size())));
            }
            if (placed.building().inlets.isEmpty() && placed.building() != TownBuilding.SPRING_TOWER) {
                continue;
            }
            for (var cell : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(size.getX() - 1, 3, size.getZ() - 1))) {
                var at = placed.at(cell.getX(), cell.getY(), cell.getZ());
                if (level.hasChunkAt(at) && level.getBlockEntity(at) instanceof BathSpoutBlockEntity) {
                    // The troughs that end here hang above or beside the spout.
                    for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        for (int up = 0; up < 4; up++) {
                            if (level.getBlockEntity(at.relative(side).above(up)) instanceof ChannelEntity last && last.flow() > 0) {
                                out.add(placed.building() + " last trough of " + at + " K " + last.kelvin());
                            }
                        }
                    }
                }
                if (level.hasChunkAt(at) && level.getBlockEntity(at) instanceof BathSpoutBlockEntity bath) {
                    out.add(placed.building() + " bath " + at + " whole " + bath.shape().whole() + " water " + bath.water().amount() + " K "
                        + bath.water().kelvin() + " fed " + bath.townFed() + " spring "
                        + bath.water().mainSpring().map(spring -> spring.chunk().toString()).orElse("none"));
                }
            }
        }
        return out;
    }

    /** Whether the light and the room there let a monster appear at night, under a roof or, when asked for, on open ground. */
    public static boolean dark(ServerLevel level, BlockPos pos, boolean ground) {
        var below = pos.below();
        return level.getBrightness(LightLayer.BLOCK, pos) == 0 && level.getBlockState(below).isValidSpawn(level, below, EntityType.ZOMBIE)
            && empty(level, pos) && empty(level, pos.above())
            && (ground || level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 1)
            && level.noCollision(new AABB(pos).deflate(.24, 0, .24).setMaxY(pos.getY() + .52));
    }

    private static boolean empty(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return NaturalSpawner.isValidEmptySpawnBlock(level, pos, state, state.getFluidState(), EntityType.ZOMBIE);
    }
}

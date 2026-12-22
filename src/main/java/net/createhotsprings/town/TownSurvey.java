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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.StructureStart;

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
            if (placed.building().inlets.isEmpty() && placed.building() != TownBuilding.SPRING_TOWER) {
                continue;
            }
            for (var cell : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(size.getX() - 1, 3, size.getZ() - 1))) {
                var at = placed.at(cell.getX(), cell.getY(), cell.getZ());
                if (level.hasChunkAt(at) && level.getBlockEntity(at) instanceof BathSpoutBlockEntity bath) {
                    out.add(placed.building() + " bath " + at + " whole " + bath.shape().whole() + " water " + bath.water().amount() + " K "
                        + bath.water().kelvin() + " fed " + bath.townFed() + " spring "
                        + bath.water().mainSpring().map(spring -> spring.chunk().toString()).orElse("none"));
                }
            }
        }
        return out;
    }
}

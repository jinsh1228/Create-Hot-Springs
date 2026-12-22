package net.createhotsprings.town;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.createhotsprings.registry.HSDecor;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** The resident positions written on the guest beds by tools/generate_town.py. */
final class TownResidentSpawns {
    private TownResidentSpawns() {
    }

    static int capacity(TownBuilding building) {
        return switch (building) {
            case INN_PALACE -> 80;
            case INN_GRAND_A -> 42;
            case INN_GRAND_B -> 48;
            case INN_SPA_A -> 42;
            case INN_SPA_B -> 28;
            case INN_STREET_A, INN_STREET_B -> 20;
            case INN_GARDEN_A, INN_GARDEN_B -> 18;
            default -> 0;
        };
    }

    private static BlockPos world(BlockPos origin, BlockPos local, Rotation rotation) {
        return origin.offset(local.rotate(rotation));
    }

    static void place(StructureTemplate template, WorldGenLevel level, BlockPos origin, Rotation rotation,
            BoundingBox box, ChunkPos chunk, int guests) {
        if (guests == 0) {
            return;
        }
        // Read the immutable template coordinates even when the bed and spawn
        // straddle a chunk border. Never query the unfinished neighbouring chunk.
        for (var bed : template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), HSDecor.get("futon"))) {
            if (bed.nbt() == null) {
                continue;
            }
            var positions = bed.nbt().getList("town_resident", Tag.TAG_INT);
            if (positions.size() != 7 || positions.getInt(6) >= guests) {
                continue;
            }
            var spawn = world(origin, new BlockPos(positions.getInt(0), positions.getInt(1), positions.getInt(2)), rotation);
            if (!box.isInside(spawn) || !new ChunkPos(spawn).equals(chunk)) {
                continue;
            }
            var pillow = world(origin, bed.pos(), rotation);
            var bath = world(origin, new BlockPos(positions.getInt(3), positions.getInt(4), positions.getInt(5)), rotation);
            var villager = EntityType.VILLAGER.create(level.getLevel());
            if (villager != null) {
                villager.moveTo(spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, rotation.rotate(net.minecraft.core.Direction.NORTH).toYRot(), 0);
                TownResident.assign(villager, pillow, bath);
                level.addFreshEntity(villager);
            }
        }
    }
}

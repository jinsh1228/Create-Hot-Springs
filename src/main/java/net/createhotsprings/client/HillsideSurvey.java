package net.createhotsprings.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.town.HillsideTown;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;

/** Read-only, opt-in inspection of a naturally generated town during documentation capture. */
final class HillsideSurvey {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    private static BlockPos point(JsonArray p) {
        return new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
    }

    static void inspect(ServerLevel world, JsonObject spec) {
        var center = point(spec.getAsJsonArray("hillside"));
        var town = world.registryAccess().registryOrThrow(Registries.STRUCTURE).get(CreateHotSprings.id("hillside_town"));
        var start = world.structureManager().getStructureAt(center, town);
        if (!start.isValid()) {
            LOG.error("HILL: no natural start at {}", center);
            return;
        }
        var rotation = ((PoolElementStructurePiece) start.getPieces().getFirst()).getRotation();
        center = center.atY(start.getPieces().getFirst().getBoundingBox().minY());
        LOG.info("HILL: {} {} pieces={}", center, rotation, start.getPieces().size());
        if (spec.has("hillPath")) {
            int blocked = 0;
            for (var p : spec.getAsJsonArray("hillPath")) {
                var feet = center.offset(point(p.getAsJsonArray()).rotate(rotation));
                if (!world.hasChunkAt(feet) || !clear(world, feet) || !clear(world, feet.above())
                        || clear(world, feet.below())) {
                    LOG.warn("HILL: blocked or unsupported {} {}", feet, world.getBlockState(feet));
                    blocked++;
                }
            }
            LOG.info("HILL: {} path and door samples, {} blocked", spec.getAsJsonArray("hillPath").size(), blocked);
        }
        int brokenSteps = 0;
        for (int x : new int[]{-51, 0, 51}) {
            for (int row = 1; row <= 4; row++) {
                int feet = (3 - row) * 12;
                for (int dz = 0; dz <= 15; dz++) {
                    var pos = center.offset(new BlockPos(x, feet, row * 32 - 80 + dz).rotate(rotation));
                    if (!clear(world, pos) || !clear(world, pos.above()) || clear(world, pos.below())) {
                        brokenSteps++;
                    }
                    if (world.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.STONE_BRICK_STAIRS)) {
                        feet--;
                    }
                }
                if (feet != (2 - row) * 12) {
                    brokenSteps++;
                }
            }
        }
        LOG.info("HILL: broken steps {}", brokenSteps);
        int road = -24;
        for (int v = 68; v <= 80; v++) {
            var pos = center.offset(new BlockPos(0, road, v).rotate(rotation));
            if (!clear(world, pos)) {
                road++;
                pos = pos.above();
            } else if (clear(world, pos.below())) {
                road--;
                pos = pos.below();
            }
            if (!clear(world, pos) || !clear(world, pos.above()) || clear(world, pos.below())) {
                LOG.warn("HILL: blocked approach {}", pos);
            }
        }
        LOG.info("HILL: outside road rise {}", road + 24);
        int leaves = 0, flowing = 0, checks = 0, missing = 0, buried = 0, gaps = 0, unloaded = 0;
        for (int tx = 0; tx < 4; tx++) {
            for (int tz = 0; tz < 5; tz++) {
                var origin = HillsideTown.tileOrigin(center, tx, tz, rotation);
                var tile = world.getStructureManager().get(CreateHotSprings.id("hillside_town/" + tx + "_" + tz)).orElseThrow();
                var nbt = tile.save(new CompoundTag());
                var palette = nbt.getList("palette", Tag.TAG_COMPOUND);
                var blocks = nbt.getList("blocks", Tag.TAG_COMPOUND);
                for (int i = 0; i < blocks.size(); i++) {
                    var entry = blocks.getCompound(i);
                    var coords = entry.getList("pos", Tag.TAG_INT);
                    int y = coords.getInt(1);
                    var pos = origin.offset(new BlockPos(coords.getInt(0), y, coords.getInt(2)).rotate(rotation));
                    if (!world.hasChunkAt(pos)) {
                        unloaded++;
                        continue;
                    }
                    int u = tx * 32 + coords.getInt(0), v = tz * 32 + coords.getInt(2);
                    // Terrain blending intentionally replaces the outermost earth banks.
                    if (u < 6 || u > 121 || v >= 148 && Math.abs(u - 64) <= 4 || (v < 4 || v > 156) && Math.abs(u - 64) > 9) {
                        continue;
                    }
                    var name = palette.getCompound(entry.getInt("state")).getString("Name");
                    var state = world.getBlockState(pos);
                    checks++;
                    if (name.equals("minecraft:air")) {
                        if (state.is(net.minecraft.tags.BlockTags.LEAVES)) {
                            leaves++;
                        } else if (!state.isAir() && state.blocksMotion() && buried++ < 5) {
                            LOG.warn("HILL: intrusion {} {}", pos, state);
                        }
                    } else if (!name.equals("minecraft:structure_void") && state.isAir() && missing++ < 5) {
                        LOG.warn("HILL: missing {} {}", pos, name);
                    }
                    if (y == 0 && state.blocksMotion() && clear(world, pos.below())) {
                        gaps++;
                    }
                    if (name.endsWith(":flume") && world.getBlockEntity(pos) instanceof net.createhotsprings.flow.ChannelEntity channel
                            && channel.flow() > 0) {
                        flowing++;
                    }
                    if ((name.endsWith(":bath_spout") || name.endsWith(":spring_vent")) && world.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath) {
                        LOG.info("HILL: bath {} shape={} amount={}/{} K={}", pos, bath.shape().problem(),
                            bath.water().amount(), bath.capacity(), bath.water().kelvin());
                    }
                }
            }
        }
        LOG.info("HILL: extra leaves={}, flowing flumes={}/108", leaves, flowing);
        LOG.info("HILL: checks={} unloaded={} intrusions={} missing={} gapsBelowBase={}", checks, unloaded, buried, missing, gaps);
    }

    private static boolean clear(ServerLevel world, BlockPos pos) {
        return world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
    }
}

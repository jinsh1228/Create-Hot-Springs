package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Three independent gravity lines. Persist the survey in the piece so chunk order cannot change the layout. */
public final class TownPlan extends StructureProcessor {
    public static final DeferredRegister<StructureProcessorType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, CreateHotSprings.MOD_ID);
    private static final MapCodec<TownPlan> CODEC = Codec.LONG.listOf().fieldOf("lines").xmap(TownPlan::new, p -> p.lines);
    private static final Supplier<StructureProcessorType<TownPlan>> TYPE = TYPES.register("town_lines", () -> () -> CODEC);
    static final Supplier<StructureProcessorType<HillBorder>> BORDER = TYPES.register("hill_border", () -> () -> HillBorder.CODEC);

    private final List<Long> lines;

    public TownPlan(List<Long> lines) {
        if (lines.size() != 6) {
            throw new IllegalArgumentException("Three source and equipment pairs required");
        }
        this.lines = List.copyOf(lines);
    }

    /** A thermostatic heat exchanger at the end of each line, with no dilution of the mineral water. */
    public static double regulate(double kelvin) {
        return kelvin >= 311.15 && kelvin <= 315.15 ? kelvin : 313.15;
    }

    // 36 flumes split into six flights with a final two-block cascade. Rate at a full gate is 4 mB/t.
    public static int covers(double source, double ambient) {
        double best = Double.MAX_VALUE;
        int count = 0;
        for (int covered = 0; covered <= 36; covered++) {
            double k = arrival(source, ambient, covered);
            double error = Math.abs(k - 313.15);
            if (error < best) {
                best = error;
                count = covered;
            }
        }
        return count;
    }

    public static long equipment(double source, double ambient) {
        int lids = covers(source, ambient);
        return lids + (arrival(source, ambient, lids) < 311.15 ? 64L : 0L);
    }

    private static double arrival(double source, double ambient, int covered) {
        double k = source;
        for (int i = 0; i < 36; i++) {
            int drop = i == 35 ? 2 : (i % 6 == 5 ? 1 : 0);
            k = ChannelEntity.cooled(k, ambient, 4, drop, i >= covered);
        }
        return k;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TYPE.get();
    }

    @Override
    public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot, StructureBlockInfo original,
            StructureBlockInfo current, StructurePlaceSettings settings) {
        CompoundTag tag = current.nbt();
        if (tag == null || !tag.contains("town_line")) {
            return current;
        }
        tag = tag.copy();
        int lane = tag.getInt("town_line");
        long equipment = lines.get(2 * lane + 1);
        if (tag.contains("town_segment")) {
            tag.putBoolean("Covered", tag.getInt("town_segment") < (equipment & 63));
        }
        if (tag.contains("town_heat")) {
            return new StructureBlockInfo(current.pos(), (equipment >= 64 ? Blocks.MAGMA_BLOCK : Blocks.COPPER_BLOCK).defaultBlockState(), null);
        }
        if (tag.contains("town_intake")) {
            tag.putLong("town_supply", lines.get(2 * lane));
            var receiver = BlockPos.of(tag.getLong("town_offset")).rotate(settings.getRotation());
            tag.putLong("town_offset", receiver.asLong());
        }
        return new StructureBlockInfo(current.pos(), current.state(), tag);
    }
}

package net.createhotsprings.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Tells the spouts and vents of a building which springs of the town they carry, writes the analyses posted in it, and picks heaters for water that arrives cold. */
public final class TownLine extends StructureProcessor {
    public static final DeferredRegister<StructureProcessorType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, CreateHotSprings.MOD_ID);
    private static final MapCodec<TownLine> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.LONG.listOf().fieldOf("springs").forGetter(line -> line.springs),
        Codec.INT.listOf().fieldOf("numbers").forGetter(line -> line.numbers),
        Codec.INT.fieldOf("heated").forGetter(line -> line.heated)).apply(i, TownLine::new));
    private static final Supplier<StructureProcessorType<TownLine>> TYPE = TYPES.register("town_line", () -> () -> CODEC);

    /** Chunk and number in the town of the spring behind each of the building's three inlets. */
    private final List<Long> springs;
    private final List<Integer> numbers;
    /** One bit for each inlet whose water arrives too cold to bathe in. */
    private final int heated;

    public TownLine(List<Long> springs, List<Integer> numbers, int heated) {
        this.springs = List.copyOf(springs);
        this.numbers = List.copyOf(numbers);
        this.heated = heated;
    }

    /** A thermostatic heat exchanger under each spout, with no dilution of the mineral water. */
    public static double regulate(double kelvin) {
        return kelvin >= 311.15 && kelvin <= 315.15 ? kelvin : 313.15;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TYPE.get();
    }

    @Override
    public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot, StructureBlockInfo original,
            StructureBlockInfo current, StructurePlaceSettings settings) {
        var tag = current.nbt();
        if (tag == null) {
            return current;
        }
        if (tag.contains("town_resident")) {
            // Template-only metadata. Futons have no block entity.
            return new StructureBlockInfo(current.pos(), current.state(), null);
        }
        if (tag.contains("town_heat")) {
            boolean warm = (heated >> tag.getInt("town_spring") & 1) != 0;
            return new StructureBlockInfo(current.pos(), (warm ? Blocks.MAGMA_BLOCK : Blocks.COPPER_BLOCK).defaultBlockState(), null);
        }
        if (tag.contains("town_source")) {
            tag = tag.copy();
            // Intake one of the older towns also drew from a lake nearby. These towers always draw from the spring they are given.
            tag.putInt("town_intake", -2 - numbers.getFirst());
            tag.putLong("town_supply", springs.getFirst());
            return new StructureBlockInfo(current.pos(), current.state(), tag);
        }
        if (tag.contains("town_report")) {
            // Worked out from the seed again: this runs on the threads that make the world.
            var report = new CompoundTag();
            long chunk = springs.get(tag.getInt("town_spring"));
            if (level instanceof ServerLevelAccessor world) {
                SpringSources.generated(world.getLevel(), new ChunkPos(chunk)).map(SpringSource::data).ifPresent(spring ->
                    NoticeBoardBlockEntity.print(report, new SpringWaterReading(regulate(spring.sourceKelvin()), spring)));
            }
            return new StructureBlockInfo(current.pos(), current.state(), report);
        }
        if (tag.contains("town_flume")) {
            tag = tag.copy();
            tag.putLong("town_supply", springs.get(tag.getInt("town_spring")));
            return new StructureBlockInfo(current.pos(), current.state(), tag);
        }
        return current;
    }
}

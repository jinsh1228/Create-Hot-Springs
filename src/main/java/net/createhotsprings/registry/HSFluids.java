package net.createhotsprings.registry;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Hot spring water. The underground column is static. Only extracted water carries the site data.
 * Acidic springs retain a separate fluid ID.
 */
public final class HSFluids {
    public record Entry(String name, int color, DeferredHolder<FluidType, FluidType> type, DeferredHolder<Fluid, BaseFlowingFluid.Source> source,
        DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing) {
        public List<Fluid> forms() {
            return List.of(source.get(), flowing.get());
        }
    }

    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CreateHotSprings.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CreateHotSprings.MOD_ID);
    public static final Entry HOT_SPRING_WATER = liquid("hot_spring_water", 0xB0A8D8E8);
    public static final Entry ACIDIC_HOT_SPRING_WATER = liquid("acidic_hot_spring_water", 0xB0B8D8C0);

    private HSFluids() { }

    public static List<Entry> all() {
        return List.of(HOT_SPRING_WATER, ACIDIC_HOT_SPRING_WATER);
    }

    private static Entry liquid(String name, int color) {
        Entry[] entry = new Entry[1];
        var type = TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
            .descriptionId("fluid." + CreateHotSprings.MOD_ID + "." + name).density(1000).temperature(293).supportsBoating(false).canConvertToSource(false)
            // Stalactites under a spring shaft drip. A chance of 0 never fills a cauldron: only the particles are wanted.
            .addDripstoneDripping(0, net.minecraft.core.particles.ParticleTypes.DRIPPING_DRIPSTONE_WATER, net.minecraft.world.level.block.Blocks.WATER_CAULDRON, null)));
        DeferredHolder<Fluid, BaseFlowingFluid.Source> source = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(properties(entry[0])) {
            @Override
            public void tick(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.material.FluidState state) {
                if (!level.getBlockState(pos).is(HSBlocks.SPRING_COLUMN.get())) {
                    super.tick(level, pos, state);
                }
            }
        });
        var flowing = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(properties(entry[0])));
        entry[0] = new Entry(name, color, type, source, flowing);
        return entry[0];
    }

    private static BaseFlowingFluid.Properties properties(Entry entry) {
        return new BaseFlowingFluid.Properties(entry.type(), entry.source(), entry.flowing());
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}

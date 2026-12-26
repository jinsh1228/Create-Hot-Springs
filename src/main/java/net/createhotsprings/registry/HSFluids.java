package net.createhotsprings.registry;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.SpringDrag;
import net.createhotsprings.item.HotSpringBucketItem;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Hot spring water. The underground column and the hot rivers are static. Only extracted water carries the site data.
 * Acidic springs retain a separate fluid ID.
 */
public final class HSFluids {
    public record Entry(String name, int color, DeferredHolder<FluidType, FluidType> type, DeferredHolder<Fluid, BaseFlowingFluid.Source> source,
        DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing) {
        boolean is(Fluid fluid) {
            return fluid == source.get() || fluid == flowing.get();
        }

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

    /** Whether this is hot spring water, standing or flowing. */
    public static boolean spring(Fluid fluid) {
        return HOT_SPRING_WATER.is(fluid) || ACIDIC_HOT_SPRING_WATER.is(fluid);
    }

    public static boolean spring(FluidType type) {
        return type == HOT_SPRING_WATER.type().get() || type == ACIDIC_HOT_SPRING_WATER.type().get();
    }

    private static Entry liquid(String name, int color) {
        Entry[] entry = new Entry[1];
        DeferredHolder<FluidType, FluidType> type = TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
            .descriptionId("fluid." + CreateHotSprings.MOD_ID + "." + name).density(1000).temperature(293)
            // A boat floats and slows a fall as on water. Farmland drinks it, but not the acid one.
            .supportsBoating(true).canHydrate(!name.startsWith("acidic")).canConvertToSource(false).canExtinguish(true).fallDistanceModifier(0)
            // Stalactites under a spring shaft drip. A chance of 0 never fills a cauldron: only the particles are wanted.
            .addDripstoneDripping(0, net.minecraft.core.particles.ParticleTypes.DRIPPING_DRIPSTONE_WATER, net.minecraft.world.level.block.Blocks.WATER_CAULDRON, null)) {
            /** What is dropped into it goes down, as in a bath. */
            @Override
            public void setItemMovement(ItemEntity item) {
                var motion = item.getDeltaMovement();
                item.setDeltaMovement(motion.x * .99, SpringDrag.sinking(motion.y), motion.z * .99);
            }

            /** A tank fills a bucket with the water as it is; water without an analysis fills none. */
            @Override
            public ItemStack getBucket(FluidStack stack) {
                return HotSpringBucketItem.of(stack);
            }
        });
        DeferredHolder<Fluid, BaseFlowingFluid.Source> source = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(properties(entry[0])) {
            @Override
            public void tick(Level level, BlockPos pos, FluidState state) {
                if (!standing(level.getBlockState(pos))) {
                    super.tick(level, pos, state);
                }
            }
        });
        DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(properties(entry[0])) {
            @Override
            public void tick(Level level, BlockPos pos, FluidState state) {
                if (!standing(level.getBlockState(pos))) {
                    super.tick(level, pos, state);
                }
            }

            @Override
            public Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) {
                var block = level.getBlockState(pos);
                return HotStreamBlock.river(block) ? HotStreamBlock.current(block) : super.getFlow(level, pos, state);
            }
        });
        entry[0] = new Entry(name, color, type, source, flowing);
        return entry[0];
    }

    /** Water that a block of its own looks after: that of a shaft never moves, and that of a river spreads by {@link HotStreamBlock}. */
    private static boolean standing(BlockState state) {
        return state.is(HSBlocks.SPRING_COLUMN.get()) || state.is(HSBlocks.HOT_STREAM.get());
    }

    private static BaseFlowingFluid.Properties properties(Entry entry) {
        return new BaseFlowingFluid.Properties(entry.type(), entry.source(), entry.flowing()).bucket(() -> HSItems.HOT_SPRING_WATER_BUCKET.get());
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}

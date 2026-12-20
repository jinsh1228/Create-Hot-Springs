package net.createhotsprings.yubatake;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

import net.createhotsprings.Inspectable;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * One trough of a yubatake (DESIGN.md 7.1, 14). Each pass through a trough brings the water {@link #COOLING} of the way to the air
 * temperature (less under a roof, more in rain), lets some of its carbon dioxide and hydrogen sulfide go, oxidises some of its iron(II), and
 * leaves some of its sulfur on the boards as yunohana. Nothing is added to the water, so it is neither added water nor heated: water cooled
 * this way can still be 源泉かけ流し. The trough passes its water on to the front every tick.
 */
public class YubatakeBlockEntity extends BlockEntity implements Inspectable {
    /** Millibuckets a trough holds. */
    public static final int CAPACITY = 500;
    /** Share of the difference to the air temperature one trough takes away: ten troughs bring 98 °C water to about 45 °C in 15 °C air. */
    public static final double COOLING = 0.1;
    public static final double ROOFED_COOLING = 0.3;
    public static final double RAIN_COOLING = 1.5;
    /** Shares of the gases that leave, of the iron(II) that oxidises and of the sulfur that settles, per trough. */
    public static final double GAS_ESCAPE = 0.05;
    public static final double FERROUS_OXIDISED = 0.02;
    public static final double SULFUR_SETTLED = 0.03;
    /** mg of settled sulfur that make one yunohana, and the most a trough holds. */
    public static final double SULFUR_PER_YUNOHANA = 50;
    public static final int MAX_YUNOHANA = 16;
    /** Water this warm steams. */
    public static final double STEAM_KELVIN = 323.15;
    private static final double SULFUR_MOLAR_MASS = 32.06;
    private static final String KEY = CreateHotSprings.MOD_ID + ".yubatake.";

    private final IFluidHandler inlet = new Inlet();
    private final IFluidHandler outlet = new Outlet();
    private FluidStack held = FluidStack.EMPTY;
    /** mg of sulfur on the boards. */
    private double deposit;
    private boolean dirty;

    public YubatakeBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.YUBATAKE.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.YUBATAKE.get(), (trough, side) -> {
            var facing = trough.facing();
            if (side == facing) {
                return trough.outlet;
            }
            // The back, the sides (a trough turning a corner) and above.
            return side == Direction.DOWN ? null : trough.inlet;
        });
    }

    public Direction facing() {
        return getBlockState().getValue(YubatakeBlock.FACING);
    }

    private final net.createhotsprings.bath.BathWaterColor.Sample sample = new net.createhotsprings.bath.BathWaterColor.Sample();

    public int waterColor() {
        return sample.of(held);
    }

    public FluidStack held() {
        return held.copy();
    }

    /** What pipes fill at the back, the sides and above; Ponder scenes pour through it too. */
    public IFluidHandler inlet() {
        return inlet;
    }

    public int yunohana() {
        return (int) Math.min(MAX_YUNOHANA, Math.floor(deposit / SULFUR_PER_YUNOHANA));
    }

    /** Takes the whole yunohana off the boards; what is less than one stays. */
    public ItemStack takeYunohana() {
        int count = yunohana();
        deposit -= count * SULFUR_PER_YUNOHANA;
        changed();
        return new ItemStack(HSItems.YUNOHANA.get(), count);
    }

    /** Whether the water in the trough steams (clients know it from the last update). */
    public boolean steaming() {
        return !held.isEmpty() && WaterTemperature.kelvin(held) >= STEAM_KELVIN;
    }

    /** The air temperature over the trough and how fast it cools water here: open sky, roof and rain. */
    private double[] air() {
        if (level == null) {
            return new double[] {BathWater.PLAIN_WATER_SOURCE_KELVIN, COOLING};
        }
        var biome = level.getBiome(worldPosition).value();
        double ambient = BathHygiene.ambientKelvin(biome.getBaseTemperature());
        boolean open = level.canSeeSky(worldPosition.above());
        boolean rain = open && level.isRaining() && biome.getPrecipitationAt(worldPosition) == Biome.Precipitation.RAIN;
        double rate = COOLING * (open ? 1 : ROOFED_COOLING) * (rain ? RAIN_COOLING : 1);
        return new double[] {ambient, rate};
    }

    /** {@code stack} after a pass through this trough; the sulfur it leaves is added to the boards when {@code execute}. */
    public FluidStack pass(FluidStack stack, boolean execute) {
        var air = air();
        double kelvin = WaterTemperature.kelvin(stack);
        double ambient = Math.max(BathHygiene.MIN_KELVIN, air[0]);
        double cooled = kelvin > ambient ? ambient + (kelvin - ambient) * (1 - air[1]) : kelvin;
        var out = stack.copy();
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring != null) {
            var amounts = new EnumMap<Constituent, Float>(Constituent.class);
            amounts.putAll(spring.constituents());
            double settled = 0;
            for (var sulfur : new Constituent[] {Constituent.HYDROGEN_SULFIDE, Constituent.HYDROSULFIDE, Constituent.THIOSULFATE}) {
                double value = amounts.getOrDefault(sulfur, 0f);
                double leaves = value * SULFUR_SETTLED;
                settled += leaves * sulfurAtoms(sulfur) * SULFUR_MOLAR_MASS / sulfur.molarMass();
                value -= leaves;
                if (sulfur == Constituent.HYDROGEN_SULFIDE) {
                    value *= 1 - GAS_ESCAPE;
                }
                put(amounts, sulfur, value);
            }
            put(amounts, Constituent.CARBON_DIOXIDE, amounts.getOrDefault(Constituent.CARBON_DIOXIDE, 0f) * (1 - GAS_ESCAPE));
            double ferrous = amounts.getOrDefault(Constituent.FERROUS, 0f);
            put(amounts, Constituent.FERROUS, ferrous * (1 - FERROUS_OXIDISED));
            put(amounts, Constituent.FERRIC, amounts.getOrDefault(Constituent.FERRIC, 0f) + ferrous * FERROUS_OXIDISED);
            out.set(HSComponents.SPRING.get(), new SpringData(spring.dimension(), spring.chunkX(), spring.chunkZ(), spring.sourceKelvin(), spring.ph(),
                amounts));
            if (execute) {
                deposit = Math.min(MAX_YUNOHANA * SULFUR_PER_YUNOHANA, deposit + settled * stack.getAmount() / 1000.0);
            }
        }
        return WaterTemperature.with(out, Math.round(cooled * 10) / 10.0);
    }

    private static int sulfurAtoms(Constituent constituent) {
        return constituent == Constituent.THIOSULFATE ? 2 : 1;
    }

    private static void put(EnumMap<Constituent, Float> amounts, Constituent constituent, double value) {
        if (value > 1e-4) {
            amounts.put(constituent, (float) value);
        } else {
            amounts.remove(constituent);
        }
    }

    void serverTick() {
        if (level == null) {
            return;
        }
        if (!held.isEmpty()) {
            var next = level.getCapability(Capabilities.FluidHandler.BLOCK, worldPosition.relative(facing()), facing().getOpposite());
            if (next != null) {
                int moved = next.fill(held.copy(), IFluidHandler.FluidAction.EXECUTE);
                if (moved > 0) {
                    held.shrink(moved);
                    if (held.isEmpty()) {
                        held = FluidStack.EMPTY;
                    }
                    changed();
                }
            }
        }
        int stage = deposit <= 0 ? 0 : Math.min(3, 1 + yunohana() / 6);
        if (getBlockState().getValue(YubatakeBlock.DEPOSIT) != stage) {
            level.setBlock(worldPosition, getBlockState().setValue(YubatakeBlock.DEPOSIT, stage), 3);
        }
        if (dirty && level.getGameTime() % 10 == 0) {
            dirty = false;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!held.isEmpty()) {
            tag.put("held", held.save(registries));
        }
        tag.putDouble("deposit", deposit);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        held = tag.contains("held") ? FluidStack.parseOptional(registries, tag.getCompound("held")) : FluidStack.EMPTY;
        deposit = tag.getDouble("deposit");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "title")));
        if (held.isEmpty()) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "empty").withStyle(ChatFormatting.GRAY)));
        } else {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "water",
                String.format(Locale.ROOT, "%.1f", WaterTemperature.kelvin(held) - 273.15), held.getAmount(), CAPACITY)));
        }
        var air = air();
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "cooling", Math.round(air[1] * 100),
            String.format(Locale.ROOT, "%.1f", air[0] - 273.15)).withStyle(ChatFormatting.GRAY)));
        if (deposit > 0) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "yunohana", yunohana(), MAX_YUNOHANA)));
        }
        return true;
    }

    /** Takes hot spring water and plain water at the back and from above; each fill is one pass through the trough. */
    private final class Inlet implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return held.copy();
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            var incoming = BathWater.Incoming.of(stack);
            return incoming.isPresent() && !incoming.get().disinfectant();
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !isFluidValid(0, resource)) {
                return 0;
            }
            int amount = Math.min(resource.getAmount(), CAPACITY - held.getAmount());
            if (amount <= 0) {
                return 0;
            }
            var passed = pass(resource.copyWithAmount(amount), false);
            if (!held.isEmpty() && !FluidStack.isSameFluidSameComponents(held, passed)) {
                return 0;
            }
            if (action.execute()) {
                pass(resource.copyWithAmount(amount), true);
                if (held.isEmpty()) {
                    held = passed;
                } else {
                    held.grow(amount);
                }
                changed();
            }
            return amount;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }

    /** Lets a pump or pipe at the front draw the water. */
    private final class Outlet implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return held.copy();
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (held.isEmpty() || !FluidStack.isSameFluidSameComponents(held, resource)) {
                return FluidStack.EMPTY;
            }
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            int amount = Math.min(maxDrain, held.getAmount());
            if (amount <= 0) {
                return FluidStack.EMPTY;
            }
            var drained = held.copyWithAmount(amount);
            if (action.execute()) {
                held.shrink(amount);
                if (held.isEmpty()) {
                    held = FluidStack.EMPTY;
                }
                changed();
            }
            return drained;
        }
    }
}

package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringSource;
import net.createkombinat.api.fluid.FluidStates;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The water in a bath: how much, how warm, what is dissolved in it and which springs it came from. Water poured in mixes by amount, as
 * Kombinat mixes the state of two fluids: dissolved matter is averaged by weight and heat is kept (all water has the same specific heat).
 * Plain water dilutes the springs and is counted as the added-water share.
 */
public final class BathWater {
    /** The temperature plain water counts with when the mixed water's "source temperature" decides its class (15 °C, as groundwater). */
    public static final double PLAIN_WATER_SOURCE_KELVIN = 288.15;
    /** The water product of ions, which turns the net acidity back into a pH. */
    private static final double WATER_ION_PRODUCT = 1e-14;
    /** Springs listed by name, most first; smaller shares beyond these are folded into the largest. */
    private static final int MAX_SPRINGS = 8;

    /** A spring's share of the bath water, as a fraction of its amount. */
    public record Share(SpringData spring, double share) {
        static final Codec<Share> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            SpringData.CODEC.fieldOf("spring").forGetter(Share::spring),
            Codec.DOUBLE.fieldOf("share").forGetter(Share::share)
        ).apply(instance, Share::new));
    }

    /** What a stack poured in carries: the spring it came from (none for plain water) and its temperature. */
    public record Incoming(Optional<SpringData> spring, double kelvin) {
        /** Hot spring water with its spring, or plain water; anything else cannot go into a bath. */
        public static Optional<Incoming> of(FluidStack stack) {
            if (stack.isEmpty()) {
                return Optional.empty();
            }
            if (stack.getFluid().isSame(Fluids.WATER)) {
                return Optional.of(new Incoming(Optional.empty(), FluidStates.kelvin(stack)));
            }
            for (var fluid : HSFluids.all()) {
                if (stack.getFluid().isSame(fluid.source().get())) {
                    var spring = stack.get(HSComponents.SPRING.get());
                    return spring == null ? Optional.empty() : Optional.of(new Incoming(Optional.of(spring), FluidStates.kelvin(stack)));
                }
            }
            return Optional.empty();
        }
    }

    private int amount;
    private double kelvin = PLAIN_WATER_SOURCE_KELVIN;
    private final EnumMap<Constituent, Double> constituents = new EnumMap<>(Constituent.class);
    private final List<Share> springs = new ArrayList<>();
    /** [H⁺] − [OH⁻] in mol/L, which mixes linearly; plain water is 0. */
    private double acidity;

    public int amount() {
        return amount;
    }

    public double kelvin() {
        return kelvin;
    }

    public boolean isEmpty() {
        return amount <= 0;
    }

    /** mg (Bq for radon) per kilogram of the bath water. */
    public double amount(Constituent constituent) {
        return constituents.getOrDefault(constituent, 0.0);
    }

    public List<Share> springs() {
        return List.copyOf(springs);
    }

    /** The share of the water that is plain water poured into this bath. */
    public double addedWaterShare() {
        if (amount <= 0) {
            return 0;
        }
        double springShare = 0;
        for (var share : springs) {
            springShare += share.share();
        }
        return Math.max(0, 1 - springShare);
    }

    /** The spring with the largest share, which names the bath and must match a posted analysis. */
    public Optional<SpringData> mainSpring() {
        return springs.isEmpty() ? Optional.empty() : Optional.of(springs.getFirst().spring());
    }

    public double ph() {
        double hydrogen = (acidity + Math.sqrt(acidity * acidity + 4 * WATER_ION_PRODUCT)) / 2;
        return Math.clamp(-Math.log10(hydrogen), 0, 14);
    }

    /**
     * The bath water as an analysis would give it: the mixed constituents and pH, rising at the temperature its springs and the added water
     * rise at, named after its main spring. Empty when no spring water is in the bath.
     */
    public Optional<SpringData> analysis() {
        var main = mainSpring();
        if (main.isEmpty() || amount <= 0) {
            return Optional.empty();
        }
        double source = addedWaterShare() * PLAIN_WATER_SOURCE_KELVIN;
        for (var share : springs) {
            source += share.share() * share.spring().sourceKelvin();
        }
        var amounts = new EnumMap<Constituent, Float>(Constituent.class);
        constituents.forEach((constituent, value) -> amounts.put(constituent, value.floatValue()));
        var spring = main.get();
        return Optional.of(new SpringData(spring.dimension(), spring.chunkX(), spring.chunkZ(), (float) source, (float) ph(), amounts));
    }

    /**
     * Mixes {@code added} millibuckets in. The water is mixed first and what the bath cannot hold overflows from the mixture; the overflow
     * is returned.
     */
    public int add(Incoming incoming, int added, int capacity) {
        if (added <= 0) {
            return 0;
        }
        int total = amount + added;
        double weight = added / (double) total;
        kelvin = kelvin * (1 - weight) + incoming.kelvin() * weight;
        var spring = incoming.spring();
        for (var constituent : Constituent.values()) {
            double inside = amount(constituent) * (1 - weight) + spring.map(data -> data.amount(constituent)).orElse(0f) * weight;
            if (inside > 0) {
                constituents.put(constituent, inside);
            } else {
                constituents.remove(constituent);
            }
        }
        acidity = acidity * (1 - weight) + spring.map(data -> acidity(data.ph())).orElse(0.0) * weight;
        var shares = new ArrayList<Share>();
        boolean found = false;
        for (var share : springs) {
            double value = share.share() * (1 - weight);
            if (spring.isPresent() && sameSpring(share.spring(), spring.get())) {
                value += weight;
                found = true;
            }
            shares.add(new Share(share.spring(), value));
        }
        if (spring.isPresent() && !found) {
            shares.add(new Share(spring.get(), weight));
        }
        setShares(shares);
        amount = total;
        int overflow = Math.max(0, amount - Math.max(0, capacity));
        amount -= overflow;
        return overflow;
    }

    /** Takes up to {@code wanted} millibuckets out; the water left keeps its make-up. */
    public int remove(int wanted) {
        int removed = Math.clamp(wanted, 0, amount);
        amount -= removed;
        if (amount == 0) {
            clear();
        }
        return removed;
    }

    public void clear() {
        amount = 0;
        kelvin = PLAIN_WATER_SOURCE_KELVIN;
        constituents.clear();
        springs.clear();
        acidity = 0;
    }

    /**
     * {@code size} millibuckets of this water as a fluid stack for a pipe: hot spring water carrying the bath's analysis (acidic hot spring
     * water below pH 3), or plain water when no spring water is in it. Rounded so that water drained a moment apart stacks.
     */
    public FluidStack stack(int size) {
        if (size <= 0 || amount <= 0) {
            return FluidStack.EMPTY;
        }
        double rounded = Math.round(kelvin * 10) / 10.0;
        var analysis = analysis();
        if (analysis.isEmpty()) {
            var water = new FluidStack(Fluids.WATER, size);
            return FluidStates.with(water, rounded, FluidStates.pascal(water));
        }
        var fluid = analysis.get().ph() < SpringSource.ACIDIC_PH ? HSFluids.ACIDIC_HOT_SPRING_WATER : HSFluids.HOT_SPRING_WATER;
        var stack = new FluidStack(fluid.source().get(), size);
        stack.set(HSComponents.SPRING.get(), analysis.get());
        return FluidStates.with(stack, rounded, FluidStates.pascal(stack));
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("amount", amount);
        tag.putDouble("kelvin", kelvin);
        tag.putDouble("acidity", acidity);
        var dissolved = new CompoundTag();
        constituents.forEach((constituent, value) -> dissolved.putDouble(constituent.getSerializedName(), value));
        tag.put("constituents", dissolved);
        Share.CODEC.listOf().encodeStart(NbtOps.INSTANCE, springs).result().ifPresent(list -> tag.put("springs", list));
        return tag;
    }

    public void load(CompoundTag tag) {
        clear();
        amount = Math.max(0, tag.getInt("amount"));
        kelvin = tag.contains("kelvin") ? tag.getDouble("kelvin") : PLAIN_WATER_SOURCE_KELVIN;
        acidity = tag.getDouble("acidity");
        var dissolved = tag.getCompound("constituents");
        for (var constituent : Constituent.values()) {
            double value = dissolved.getDouble(constituent.getSerializedName());
            if (value > 0) {
                constituents.put(constituent, value);
            }
        }
        Share.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("springs")).result().ifPresent(this::setShares);
        if (amount == 0) {
            clear();
        }
    }

    private void setShares(List<Share> shares) {
        var sorted = new ArrayList<>(shares);
        sorted.removeIf(share -> share.share() <= 0);
        sorted.sort((a, b) -> Double.compare(b.share(), a.share()));
        while (sorted.size() > MAX_SPRINGS) {
            var last = sorted.removeLast();
            var first = sorted.getFirst();
            sorted.set(0, new Share(first.spring(), first.share() + last.share()));
        }
        springs.clear();
        springs.addAll(sorted);
    }

    /** One spring is one place; water drained from a bath carries the bath's mixed analysis under its main spring's place. */
    private static boolean sameSpring(SpringData a, SpringData b) {
        return a.dimension().equals(b.dimension()) && a.chunkX() == b.chunkX() && a.chunkZ() == b.chunkZ();
    }

    private static double acidity(double ph) {
        return Math.pow(10, -ph) - Math.pow(10, ph - 14);
    }

    /** For tests: the dissolved matter as it stands. */
    Map<Constituent, Double> constituents() {
        return Map.copyOf(constituents);
    }
}

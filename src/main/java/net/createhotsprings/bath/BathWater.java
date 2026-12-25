package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The water in a bath: how much, how warm, what is dissolved in it and which springs it came from. Water poured in mixes by amount:
 * dissolved matter is averaged by weight and heat is kept (all water has the same specific heat).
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

    /**
     * What a stack poured in carries: the spring it came from (none for plain water and disinfectant), its temperature, the share of it that
     * is added water and warmed water, whether it came out of a bath, its dirt, bacteria and chlorine, and what clouds it.
     */
    public record Incoming(Optional<SpringData> spring, double kelvin, double addedWater, double heated, boolean circulated, double dirt,
        double bacteria, double chlorine, boolean disinfectant, double additive, Cloud cloud) {
        public Incoming(Optional<SpringData> spring, double kelvin, double addedWater, double heated, boolean circulated, double dirt,
            double bacteria, double chlorine, boolean disinfectant, double additive) {
            this(spring, kelvin, addedWater, heated, circulated, dirt, bacteria, chlorine, disinfectant, additive, Cloud.NONE);
        }

        /** Hot spring water with its spring, plain water or a tagged disinfectant; anything else cannot go into a bath. */
        public static Optional<Incoming> of(FluidStack stack) {
            if (stack.isEmpty()) {
                return Optional.empty();
            }
            double kelvin = WaterTemperature.kelvin(stack);
            var treatment = stack.get(HSComponents.TREATMENT.get());
            if (stack.getFluid().isSame(Fluids.WATER)) {
                double heated = treatment == null ? (kelvin > PLAIN_WATER_HEATED_KELVIN ? 1 : 0) : rewarmed(treatment, kelvin);
                return Optional.of(carrying(Optional.empty(), kelvin, 1, heated, treatment));
            }
            if (stack.is(DISINFECTANTS)) {
                return Optional.of(new Incoming(Optional.empty(), kelvin, 1, 0, false, 0, 0, CHLORINE_PER_DISINFECTANT, true, 0));
            }
            var spring = stack.get(HSComponents.SPRING.get());
            if (spring == null || !HSFluids.spring(stack.getFluid())) {
                return Optional.empty();
            }
            // Warmer than the spring rises at, or than it left a bath at: someone heated it.
            double heated = treatment == null ? (kelvin > spring.sourceKelvin() + HEATED_MARGIN ? 1 : 0) : rewarmed(treatment, kelvin);
            return Optional.of(carrying(Optional.of(spring), kelvin, treatment == null ? 0 : treatment.addedWater(), heated, treatment));
        }

        private static double rewarmed(Treatment treatment, double kelvin) {
            return kelvin > treatment.kelvin() + HEATED_MARGIN ? 1 : treatment.heated();
        }

        private static Incoming carrying(Optional<SpringData> spring, double kelvin, double addedWater, double heated, Treatment treatment) {
            if (treatment == null) {
                return new Incoming(spring, kelvin, addedWater, heated, false, 0, 0, 0, false, 0);
            }
            // Water at 60 °C or more holds no live bacteria: circulating the bath water through a heater sterilises it.
            double bacteria = kelvin >= BathHygiene.STERILISING_KELVIN ? 0 : treatment.bacteria();
            return new Incoming(spring, kelvin, addedWater, heated, true, treatment.dirt(), bacteria, treatment.chlorine(), false,
                treatment.additive(), treatment.cloud());
        }
    }

    public static final TagKey<Fluid> DISINFECTANTS = TagKey.create(Registries.FLUID, CreateHotSprings.id("disinfectants"));
    /**
     * mg of available chlorine one millibucket of the solution adds to a kilogram of water per millibucket of it: the solution counts as
     * 0.1% available chlorine, so that a millibucket at a time doses a bath (a real 12% solution would need fractions of a millibucket).
     */
    public static final double CHLORINE_PER_DISINFECTANT = 1000;
    /** Plain water warmer than this (30 °C) counts as heated. */
    public static final double PLAIN_WATER_HEATED_KELVIN = 303.15;
    /** Hot spring water this much warmer than its spring rises at, or than it left a bath at, counts as heated. */
    public static final double HEATED_MARGIN = 0.5;

    private int amount;
    private double kelvin = PLAIN_WATER_SOURCE_KELVIN;
    private static final Constituent[] CONSTITUENTS = Constituent.values();
    /** By {@link Constituent#ordinal}; 0 for what is not in the water. */
    private final double[] constituents = new double[CONSTITUENTS.length];
    private final List<Share> springs = new ArrayList<>();
    /** [H⁺] − [OH⁻] in mol/L, which mixes linearly; plain water is 0. */
    private double acidity;
    /** Shares of the water that were warmed above their spring and that came back out of a bath. */
    private double heated;
    private double circulated;
    /** 0 to 100. */
    private double dirt;
    private double bacteria;
    /** Residual chlorine, mg/L. */
    private double chlorine;
    /** The share of the water that holds a bath additive (yunohana put in), which is posted as 入浴剤. */
    private double additive;
    /** What was stirred in to cloud it: its strength, and its colour times that strength, all of which mix linearly. */
    private double cloudiness;
    private double cloudRed;
    private double cloudGreen;
    private double cloudBlue;
    /** What {@link #cloud} gave last, until the water changes. */
    private Cloud cloud = Cloud.NONE;
    /** What {@link #analysis} gave last, until something it is made of changes. */
    private Optional<SpringData> analysis;
    private final BathWaterColor.Sample colour = new BathWaterColor.Sample();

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
        return constituents[constituent.ordinal()];
    }

    public double heatedShare() {
        return heated;
    }

    public double circulatedShare() {
        return circulated;
    }

    public double dirt() {
        return dirt;
    }

    public double bacteria() {
        return bacteria;
    }

    /** Residual chlorine, mg/L. */
    public double chlorine() {
        return chlorine;
    }

    public double additiveShare() {
        return additive;
    }

    /** The minerals stirred into the water, thinner the more fresh water has come in since. */
    public Cloud cloud() {
        if (cloud == null) {
            cloud = cloudiness > 0 ? Cloud.rounded(cloudiness, cloudRed / cloudiness, cloudGreen / cloudiness, cloudBlue / cloudiness) : Cloud.NONE;
        }
        return cloud;
    }

    /** Clouds the water with one piece of {@code mineral}, a bath additive. Returns false when it is as cloudy as it can be. */
    boolean addCloud(CloudyMineral mineral) {
        double added = Math.min(1 - cloudiness, amount <= 0 ? 0 : CloudyMineral.CLOUDED_PER_ITEM / amount);
        if (added < 1e-9) {
            return false;
        }
        cloudiness += added;
        cloudRed += added * (mineral.color() >> 16 & 255);
        cloudGreen += added * (mineral.color() >> 8 & 255);
        cloudBlue += added * (mineral.color() & 255);
        cloud = null;
        additive = 1;
        return true;
    }

    /** Mixes in water that makes up {@code weight} of the whole. */
    private void mixCloud(double weight, double strength, double red, double green, double blue) {
        if (cloudiness <= 0 && strength <= 0) {
            return;
        }
        cloudiness = cloudiness * (1 - weight) + strength * weight;
        cloudRed = cloudRed * (1 - weight) + red * weight;
        cloudGreen = cloudGreen * (1 - weight) + green * weight;
        cloudBlue = cloudBlue * (1 - weight) + blue * weight;
        if (cloudiness < 1e-4) {
            clearCloud();
        }
        cloud = null;
    }

    private void clearCloud() {
        cloudiness = 0;
        cloudRed = 0;
        cloudGreen = 0;
        cloudBlue = 0;
        cloud = Cloud.NONE;
    }

    /**
     * Stirs {@code sulfur} mg of yunohana's sulfur into the water, as thiosulfate: the whole bath now holds a bath additive. The water's amount
     * does not change (DESIGN.md 14).
     */
    public void addSulfur(double sulfur) {
        if (amount <= 0 || sulfur <= 0) {
            return;
        }
        double thiosulfate = sulfur * Constituent.THIOSULFATE.molarMass() / (2 * SULFUR_MOLAR_MASS);
        constituents[Constituent.THIOSULFATE.ordinal()] += thiosulfate * 1000.0 / amount;
        analysis = null;
        additive = 1;
    }

    private static final double SULFUR_MOLAR_MASS = 32.06;

    public BathHygiene.Quality quality() {
        return BathHygiene.Quality.of(dirt, bacteria);
    }

    /** The heat capacity of the water, J/K (4180 J/K per 1000 mB). */
    public double heatCapacity() {
        return amount * 4180.0 / 1000.0;
    }

    /** Adds heat (negative cools) and returns how much was moved; the water stays liquid, between 1 °C and 99 °C. */
    public double addHeat(double joules, boolean simulate) {
        double capacity = heatCapacity();
        if (capacity <= 0 || !Double.isFinite(joules)) {
            return 0;
        }
        double next = Math.clamp(kelvin + joules / capacity, BathHygiene.MIN_KELVIN, BathHygiene.MAX_KELVIN);
        double moved = (next - kelvin) * capacity;
        if (!simulate) {
            kelvin = next;
            if (moved > 0) {
                heated = 1;
            }
        }
        return moved;
    }

    void setKelvin(double kelvin) {
        this.kelvin = kelvin;
    }

    void setDirt(double dirt) {
        this.dirt = Math.clamp(dirt, 0, 100);
    }

    void setBacteria(double bacteria) {
        this.bacteria = Math.clamp(bacteria, 0, 100);
    }

    void setChlorine(double chlorine) {
        this.chlorine = Math.max(0, chlorine);
    }

    /** Multiplies the amount of {@code constituent} by {@code factor} (aging, reactions). */
    void scale(Constituent constituent, double factor) {
        double value = amount(constituent) * factor;
        double kept = value > 1e-6 ? value : 0;
        if (constituents[constituent.ordinal()] != kept) {
            constituents[constituent.ordinal()] = kept;
            analysis = null;
        }
    }

    /** Turns {@code share} of {@code from} into the same mass of {@code to} (iron(II) oxidising to iron(III)). */
    void convert(Constituent from, Constituent to, double share) {
        double moved = amount(from) * share;
        if (moved <= 0) {
            return;
        }
        scale(from, 1 - share);
        constituents[to.ordinal()] += moved;
        analysis = null;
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
        if (springs.isEmpty() || amount <= 0) {
            return Optional.empty();
        }
        if (analysis == null) {
            analysis = Optional.of(analyse());
        }
        return analysis;
    }

    /** The colour of the water, worked out anew only when its analysis, its quality or what clouds it has changed. */
    int colour() {
        return colour.of(analysis().orElse(null), quality(), cloud());
    }

    private SpringData analyse() {
        double source = addedWaterShare() * PLAIN_WATER_SOURCE_KELVIN;
        for (var share : springs) {
            source += share.share() * share.spring().sourceKelvin();
        }
        var amounts = new EnumMap<Constituent, Float>(Constituent.class);
        for (var constituent : CONSTITUENTS) {
            double value = constituents[constituent.ordinal()];
            if (value != 0) {
                amounts.put(constituent, (float) value);
            }
        }
        var spring = springs.getFirst().spring();
        return new SpringData(spring.dimension(), spring.chunkX(), spring.chunkZ(), (float) source, (float) ph(), amounts);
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
        analysis = null;
        var spring = incoming.spring();
        var data = spring.orElse(null);
        for (var constituent : CONSTITUENTS) {
            int index = constituent.ordinal();
            double inside = constituents[index] * (1 - weight) + (data == null ? 0f : data.amount(constituent)) * weight;
            constituents[index] = inside > 0 ? inside : 0;
        }
        acidity = acidity * (1 - weight) + (data == null ? 0.0 : acidity(data.ph())) * weight;
        heated = heated * (1 - weight) + incoming.heated() * weight;
        circulated = circulated * (1 - weight) + (incoming.circulated() ? 1 : 0) * weight;
        dirt = dirt * (1 - weight) + incoming.dirt() * weight;
        bacteria = bacteria * (1 - weight) + incoming.bacteria() * weight;
        chlorine = chlorine * (1 - weight) + incoming.chlorine() * weight;
        additive = additive * (1 - weight) + incoming.additive() * weight;
        var clouding = incoming.cloud();
        mixCloud(weight, clouding.strength(), clouding.strength() * clouding.red(), clouding.strength() * clouding.green(),
            clouding.strength() * clouding.blue());
        // Water drained from a bath comes back under its main spring's place, with the plain water that was added to it.
        double springWeight = weight * (1 - Math.clamp(incoming.addedWater(), 0, 1));
        var shares = new ArrayList<Share>();
        boolean found = false;
        for (var share : springs) {
            double value = share.share() * (1 - weight);
            if (spring.isPresent() && sameSpring(share.spring(), spring.get())) {
                value += springWeight;
                found = true;
            }
            shares.add(new Share(share.spring(), value));
        }
        if (spring.isPresent() && !found) {
            shares.add(new Share(spring.get(), springWeight));
        }
        setShares(shares);
        amount = total;
        int overflow = Math.max(0, amount - Math.max(0, capacity));
        amount -= overflow;
        return overflow;
    }

    /**
     * Mixes all of {@code other} in, leaving it as it was, and returns what {@code capacity} cannot hold. Two pools that become one do this:
     * the water has not been through a pipe, so nothing marks it as circulated.
     */
    int merge(BathWater other, int capacity) {
        if (other.amount <= 0) {
            return 0;
        }
        int total = amount + other.amount;
        double weight = other.amount / (double) total;
        double keep = 1 - weight;
        kelvin = kelvin * keep + other.kelvin * weight;
        for (int index = 0; index < constituents.length; index++) {
            constituents[index] = constituents[index] * keep + other.constituents[index] * weight;
        }
        acidity = acidity * keep + other.acidity * weight;
        heated = heated * keep + other.heated * weight;
        circulated = circulated * keep + other.circulated * weight;
        dirt = dirt * keep + other.dirt * weight;
        bacteria = bacteria * keep + other.bacteria * weight;
        chlorine = chlorine * keep + other.chlorine * weight;
        additive = additive * keep + other.additive * weight;
        mixCloud(weight, other.cloudiness, other.cloudRed, other.cloudGreen, other.cloudBlue);
        var shares = new ArrayList<Share>();
        for (var share : springs) {
            shares.add(new Share(share.spring(), share.share() * keep));
        }
        for (var share : other.springs) {
            double value = share.share() * weight;
            boolean found = false;
            for (int index = 0; index < shares.size() && !found; index++) {
                if (sameSpring(shares.get(index).spring(), share.spring())) {
                    shares.set(index, new Share(shares.get(index).spring(), shares.get(index).share() + value));
                    found = true;
                }
            }
            if (!found) {
                shares.add(new Share(share.spring(), value));
            }
        }
        setShares(shares);
        analysis = null;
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
        java.util.Arrays.fill(constituents, 0);
        springs.clear();
        analysis = null;
        acidity = 0;
        heated = 0;
        circulated = 0;
        dirt = 0;
        bacteria = 0;
        chlorine = 0;
        additive = 0;
        clearCloud();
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
        var treatment = Treatment.rounded(addedWaterShare(), heated, dirt, bacteria, chlorine, rounded, additive).withCloud(cloud());
        var analysis = analysis();
        if (analysis.isEmpty()) {
            var water = new FluidStack(Fluids.WATER, size);
            water.set(HSComponents.TREATMENT.get(), treatment);
            return WaterTemperature.with(water, rounded);
        }
        var fluid = analysis.get().ph() < SpringSource.ACIDIC_PH ? HSFluids.ACIDIC_HOT_SPRING_WATER : HSFluids.HOT_SPRING_WATER;
        var stack = new FluidStack(fluid.source().get(), size);
        stack.set(HSComponents.SPRING.get(), analysis.get());
        stack.set(HSComponents.TREATMENT.get(), treatment);
        return WaterTemperature.with(stack, rounded);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("amount", amount);
        tag.putDouble("kelvin", kelvin);
        tag.putDouble("acidity", acidity);
        tag.putDouble("heated", heated);
        tag.putDouble("circulated", circulated);
        tag.putDouble("dirt", dirt);
        tag.putDouble("bacteria", bacteria);
        tag.putDouble("chlorine", chlorine);
        tag.putDouble("additive", additive);
        if (cloudiness > 0) {
            tag.putDouble("cloudiness", cloudiness);
            tag.putDouble("cloud_red", cloudRed);
            tag.putDouble("cloud_green", cloudGreen);
            tag.putDouble("cloud_blue", cloudBlue);
        }
        var dissolved = new CompoundTag();
        for (var constituent : CONSTITUENTS) {
            double value = constituents[constituent.ordinal()];
            if (value != 0) {
                dissolved.putDouble(constituent.getSerializedName(), value);
            }
        }
        tag.put("constituents", dissolved);
        Share.CODEC.listOf().encodeStart(NbtOps.INSTANCE, springs).result().ifPresent(list -> tag.put("springs", list));
        return tag;
    }

    public void load(CompoundTag tag) {
        clear();
        amount = Math.max(0, tag.getInt("amount"));
        kelvin = tag.contains("kelvin") ? tag.getDouble("kelvin") : PLAIN_WATER_SOURCE_KELVIN;
        acidity = tag.getDouble("acidity");
        heated = tag.getDouble("heated");
        circulated = tag.getDouble("circulated");
        dirt = tag.getDouble("dirt");
        bacteria = tag.getDouble("bacteria");
        chlorine = tag.getDouble("chlorine");
        additive = tag.getDouble("additive");
        cloudiness = Math.clamp(tag.getDouble("cloudiness"), 0, 1);
        cloudRed = tag.getDouble("cloud_red");
        cloudGreen = tag.getDouble("cloud_green");
        cloudBlue = tag.getDouble("cloud_blue");
        cloud = null;
        var dissolved = tag.getCompound("constituents");
        for (var constituent : CONSTITUENTS) {
            double value = dissolved.getDouble(constituent.getSerializedName());
            constituents[constituent.ordinal()] = value > 0 ? value : 0;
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
        analysis = null;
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
        var present = new EnumMap<Constituent, Double>(Constituent.class);
        for (var constituent : CONSTITUENTS) {
            if (constituents[constituent.ordinal()] != 0) {
                present.put(constituent, constituents[constituent.ordinal()]);
            }
        }
        return present;
    }
}

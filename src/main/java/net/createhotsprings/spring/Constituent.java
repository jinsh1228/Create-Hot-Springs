package net.createhotsprings.spring;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * What a spring analysis lists, per kilogram of water: mg for ions, undissociated matter and dissolved gases, Bq for radon.
 * Molar mass (g/mol) and charge give the milli-equivalents the spring type and its name are worked out from.
 */
public enum Constituent implements StringRepresentable {
    SODIUM("sodium", Kind.CATION, 22.990, 1),
    POTASSIUM("potassium", Kind.CATION, 39.098, 1),
    CALCIUM("calcium", Kind.CATION, 40.078, 2),
    MAGNESIUM("magnesium", Kind.CATION, 24.305, 2),
    FERROUS("ferrous", Kind.CATION, 55.845, 2),
    FERRIC("ferric", Kind.CATION, 55.845, 3),
    ALUMINIUM("aluminium", Kind.CATION, 26.982, 3),
    HYDROGEN("hydrogen", Kind.CATION, 1.008, 1),
    CHLORIDE("chloride", Kind.ANION, 35.453, 1),
    HYDROGEN_CARBONATE("hydrogen_carbonate", Kind.ANION, 61.017, 1),
    SULFATE("sulfate", Kind.ANION, 96.06, 2),
    IODIDE("iodide", Kind.ANION, 126.904, 1),
    HYDROSULFIDE("hydrosulfide", Kind.ANION, 33.068, 1),
    THIOSULFATE("thiosulfate", Kind.ANION, 112.118, 2),
    METASILICIC_ACID("metasilicic_acid", Kind.UNDISSOCIATED, 78.099, 0),
    METABORIC_ACID("metaboric_acid", Kind.UNDISSOCIATED, 43.817, 0),
    CARBON_DIOXIDE("carbon_dioxide", Kind.GAS, 44.009, 0),
    HYDROGEN_SULFIDE("hydrogen_sulfide", Kind.GAS, 34.076, 0),
    RADON("radon", Kind.RADIOACTIVE, 222.0, 0);

    public enum Kind {
        CATION,
        ANION,
        UNDISSOCIATED,
        GAS,
        RADIOACTIVE
    }

    public static final Codec<Constituent> CODEC = StringRepresentable.fromEnum(Constituent::values);
    public static final StreamCodec<ByteBuf, Constituent> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(index -> values()[index], Constituent::ordinal);

    private final String name;
    private final Kind kind;
    private final double molarMass;
    private final int charge;

    Constituent(String name, Kind kind, double molarMass, int charge) {
        this.name = name;
        this.kind = kind;
        this.molarMass = molarMass;
        this.charge = charge;
    }

    public Kind kind() {
        return kind;
    }

    /** g/mol. */
    public double molarMass() {
        return molarMass;
    }

    public int charge() {
        return charge;
    }

    /** Milli-equivalents in {@code milligrams} of an ion; 0 for anything without a charge. */
    public double milliEquivalents(double milligrams) {
        return milligrams / molarMass * charge;
    }

    /** "mg" per kilogram, or "Bq" per kilogram for radon. */
    public String unit() {
        return kind == Kind.RADIOACTIVE ? "Bq" : "mg";
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}

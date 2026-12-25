package net.createhotsprings.bath;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringType;
import net.minecraft.network.chat.Component;

/** The kinds of yunohana, each the mineral that clouds certain springs in nature. */
public enum CloudyMineral {
    /** Dissolves in any water and makes a sulfur spring of it. */
    SULFUR(0xF4F3E5, EnumSet.allOf(SpringType.class)),
    IRON(0xB4632F, EnumSet.of(SpringType.IRON)),
    LIME(0xF2EEDC, EnumSet.of(SpringType.CHLORIDE, SpringType.HYDROGEN_CARBONATE, SpringType.SULFATE)),
    ALUM(0xCDE8D2, EnumSet.of(SpringType.ACIDIC)),
    SILICA(0xB6E0EC, EnumSet.of(SpringType.SIMPLE, SpringType.CARBON_DIOXIDE, SpringType.IODINE, SpringType.RADIOACTIVE));

    /** The millibuckets of water one of them would cloud through and through: four for a full 3×3 bath one block deep. */
    public static final double CLOUDED_PER_ITEM = 2250;

    private final int color;
    private final Set<SpringType> types;

    CloudyMineral(int color, Set<SpringType> types) {
        this.color = color;
        this.types = types;
    }

    public int color() {
        return color;
    }

    /** Whether it clouds this water. Plain water, without a spring in it, takes sulfur alone. */
    public boolean suits(BathWater water) {
        return this == SULFUR || water.analysis().map(SpringClassification::of).filter(this::suits).isPresent();
    }

    /** Whether a water of this analysis is one of the spring types it is for. */
    public boolean suits(SpringClassification spring) {
        return spring.types().stream().anyMatch(types::contains);
    }

    /** What the names of its item and blocks begin with: nothing for plain, sulfur yunohana. */
    public String prefix() {
        return this == SULFUR ? "" : name().toLowerCase(Locale.ROOT) + "_";
    }

    /** The spring types it is for, as a list to read. */
    public Component springs() {
        var names = Component.empty();
        for (var type : types) {
            if (!names.getSiblings().isEmpty()) {
                names.append(Component.translatable("japanese_hot_springs.bath.label.separator"));
            }
            names.append(type.displayName());
        }
        return names;
    }
}

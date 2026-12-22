package net.createhotsprings.bath;

import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.minecraft.nbt.CompoundTag;

/** Visual exposure only. Never subtract from the water or the collectible sulfur ledger. */
public final class MineralDeposit {
    private static final int[] COLORS = {0xBE6034, 0xF1CD55, 0xF8F2DD};
    private static final int[] THRESHOLDS = {2400, 12000, 36000};
    private final double[] exposure = new double[3];
    private int stage;
    private int color;

    public int stage() {
        return stage;
    }

    public int color() {
        return color;
    }

    public boolean expose(SpringData spring, int ticks) {
        if (spring == null || stage == 3) {
            return false;
        }
        return sample(spring.amount(Constituent.FERROUS) + spring.amount(Constituent.FERRIC),
            spring.amount(Constituent.HYDROGEN_SULFIDE), spring.amount(Constituent.HYDROSULFIDE),
            spring.amount(Constituent.THIOSULFATE), spring.amount(Constituent.CALCIUM),
            spring.amount(Constituent.HYDROGEN_CARBONATE), ticks);
    }

    public boolean expose(BathWater water, int ticks) {
        if (water.isEmpty() || stage == 3) {
            return false;
        }
        return sample(water.amount(Constituent.FERROUS) + water.amount(Constituent.FERRIC),
            water.amount(Constituent.HYDROGEN_SULFIDE), water.amount(Constituent.HYDROSULFIDE),
            water.amount(Constituent.THIOSULFATE), water.amount(Constituent.CALCIUM),
            water.amount(Constituent.HYDROGEN_CARBONATE), ticks);
    }

    private boolean sample(double iron, double gas, double sulfide, double thio, double calcium, double bicarbonate, int ticks) {
        double sulfur = 32.06 * (gas / Constituent.HYDROGEN_SULFIDE.molarMass()
            + sulfide / Constituent.HYDROSULFIDE.molarMass() + 2 * thio / Constituent.THIOSULFATE.molarMass());
        // Relative staining strengths, deliberately capped for mineral-rich springs.
        exposure[0] += ticks * Math.min(2, iron / 20);
        exposure[1] += ticks * Math.min(2, sulfur / 2);
        exposure[2] += ticks * Math.min(2, Math.min(calcium / 40, bicarbonate / 122));
        int strongest = exposure[0] >= exposure[1] ? 0 : 1;
        if (exposure[2] > exposure[strongest]) {
            strongest = 2;
        }
        if (exposure[strongest] < THRESHOLDS[stage]) {
            return false;
        }
        color = COLORS[strongest];
        stage++;
        return true;
    }

    public void save(CompoundTag tag) {
        if (stage == 0 && exposure[0] + exposure[1] + exposure[2] == 0) {
            return;
        }
        var data = new CompoundTag();
        data.putInt("Stage", stage);
        data.putInt("Color", color);
        data.putDouble("Iron", exposure[0]);
        data.putDouble("Sulfur", exposure[1]);
        data.putDouble("Calcite", exposure[2]);
        tag.put("MineralDeposit", data);
    }

    public void load(CompoundTag tag) {
        var data = tag.getCompound("MineralDeposit");
        stage = Math.clamp(data.getInt("Stage"), 0, 3);
        color = data.getInt("Color") & 0xffffff;
        exposure[0] = data.getDouble("Iron");
        exposure[1] = data.getDouble("Sulfur");
        exposure[2] = data.getDouble("Calcite");
    }
}

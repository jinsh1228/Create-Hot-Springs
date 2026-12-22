package net.createhotsprings.bath;

import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Visual exposure only. Never subtract from the water or the collectible sulfur ledger. */
public final class MineralDeposit {
    private static final int[] COLORS = {0xBE6034, 0xF1CD55, 0xF8F2DD};
    private static final int[] THRESHOLDS = {2400, 12000, 36000};
    /** Ten hours for each step, so that only water nearly free of minerals leaves its bed clean. */
    private static final int AGES = 720_000;
    private final double[] exposure = new double[3];
    private int stage;
    private int color;
    private float strength;

    public int stage() {
        return stage;
    }

    public int color() {
        return color;
    }

    public float strength() {
        return strength;
    }

    /** What a spring that has run over the same rock since long before the player came has left there. */
    public static MineralDeposit lasting(SpringData spring) {
        var deposit = new MineralDeposit();
        for (int i = 0; i < THRESHOLDS.length; i++) {
            deposit.expose(spring, AGES);
        }
        // Even clear water has built up a crust by then; cloudy water still marks its bed more heavily.
        deposit.strength = 0.6f + 0.4f * deposit.strength;
        return deposit;
    }

    /** Natural rock that a river has always run over. What a player builds there is new and stays clean; soil, snow and ice hold no scale. */
    public static boolean holds(BlockState state) {
        return (state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.COBBLESTONE))
            && !state.is(BlockTags.DIRT) && !state.is(BlockTags.ICE) && !state.is(BlockTags.SNOW) && state.canOcclude();
    }

    public boolean expose(SpringData spring, int ticks) {
        if (spring == null) {
            return false;
        }
        return sample(spring.amount(Constituent.FERROUS) + spring.amount(Constituent.FERRIC),
            spring.amount(Constituent.HYDROGEN_SULFIDE), spring.amount(Constituent.HYDROSULFIDE),
            spring.amount(Constituent.THIOSULFATE), spring.amount(Constituent.CALCIUM),
            spring.amount(Constituent.HYDROGEN_CARBONATE), ticks, BathWaterColor.turbidity(spring));
    }

    /** A successful flow may carry plain water without a spring analysis. */
    public boolean exposeFlow(SpringData spring, int ticks) {
        if (spring == null) {
            return sample(0, 0, 0, 0, 0, 0, ticks, 0);
        }
        return expose(spring, ticks);
    }

    public boolean expose(BathWater water, int ticks) {
        if (water.isEmpty()) {
            return false;
        }
        return sample(water.amount(Constituent.FERROUS) + water.amount(Constituent.FERRIC),
            water.amount(Constituent.HYDROGEN_SULFIDE), water.amount(Constituent.HYDROSULFIDE),
            water.amount(Constituent.THIOSULFATE), water.amount(Constituent.CALCIUM),
            water.amount(Constituent.HYDROGEN_CARBONATE), ticks, BathWaterColor.turbidity(water.mainSpring().orElse(null)));
    }

    private boolean sample(double iron, double gas, double sulfide, double thio, double calcium, double bicarbonate, int ticks, float turbidity) {
        boolean changed = stage > 0 && strength != turbidity;
        strength = turbidity;
        if (stage == 3) {
            return changed;
        }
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
            return changed;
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
        data.putFloat("Strength", strength);
        data.putDouble("Iron", exposure[0]);
        data.putDouble("Sulfur", exposure[1]);
        data.putDouble("Calcite", exposure[2]);
        tag.put("MineralDeposit", data);
    }

    public void load(CompoundTag tag) {
        var data = tag.getCompound("MineralDeposit");
        stage = Math.clamp(data.getInt("Stage"), 0, 3);
        color = data.getInt("Color") & 0xffffff;
        float stored = data.contains("Strength", Tag.TAG_ANY_NUMERIC) ? data.getFloat("Strength")
            : tag.contains("MineralDeposit", Tag.TAG_COMPOUND) ? 0.4f : 0f;
        strength = Float.isFinite(stored) ? Math.clamp(stored, 0f, 1f) : 0.4f;
        exposure[0] = data.getDouble("Iron");
        exposure[1] = data.getDouble("Sulfur");
        exposure[2] = data.getDouble("Calcite");
    }
}

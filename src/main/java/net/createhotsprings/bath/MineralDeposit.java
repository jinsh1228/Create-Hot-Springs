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
    private boolean ancient;

    public int stage() {
        return stage;
    }

    public int color() {
        return color;
    }

    public float strength() {
        return strength;
    }

    /** Whether the stain was there before anyone came, and no longer changes. */
    public boolean ancient() {
        return ancient;
    }

    /** A natural pool has stained its rim for ages: the heaviest scale from the start, in the colour of what its spring leaves most of. */
    public boolean settle(SpringData spring) {
        if (ancient || spring == null) {
            return false;
        }
        double[] rates = rates(spring.amount(Constituent.FERROUS) + spring.amount(Constituent.FERRIC),
            spring.amount(Constituent.HYDROGEN_SULFIDE), spring.amount(Constituent.HYDROSULFIDE),
            spring.amount(Constituent.THIOSULFATE), spring.amount(Constituent.CALCIUM), spring.amount(Constituent.HYDROGEN_CARBONATE));
        // Even the thinnest water leaves some white scale in that time.
        int strongest = rates[0] + rates[1] + rates[2] == 0 ? 2 : strongest(rates);
        ancient = true;
        stage = 3;
        strength = 1;
        color = COLORS[strongest];
        return true;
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
        if (ancient) {
            return false;
        }
        boolean changed = stage > 0 && strength != turbidity;
        strength = turbidity;
        if (stage == 3) {
            return changed;
        }
        double[] rates = rates(iron, gas, sulfide, thio, calcium, bicarbonate);
        for (int i = 0; i < exposure.length; i++) {
            // Deliberately capped for mineral-rich springs.
            exposure[i] += ticks * Math.min(2, rates[i]);
        }
        int strongest = strongest(exposure);
        if (exposure[strongest] < THRESHOLDS[stage]) {
            return changed;
        }
        color = COLORS[strongest];
        stage++;
        return true;
    }

    /** Takes the last stage off. What is left has to be exposed as long as before to build it up again; the crust of ages stays. */
    public boolean scrape() {
        if (ancient || stage == 0) {
            return false;
        }
        stage--;
        double left = stage == 0 ? 0 : THRESHOLDS[stage - 1];
        double most = exposure[strongest(exposure)];
        for (int i = 0; i < exposure.length; i++) {
            exposure[i] = most > 0 ? exposure[i] * Math.min(1, left / most) : 0;
        }
        return true;
    }

    /** Relative staining strengths of iron, sulfur and carbonate. */
    private static double[] rates(double iron, double gas, double sulfide, double thio, double calcium, double bicarbonate) {
        double sulfur = 32.06 * (gas / Constituent.HYDROGEN_SULFIDE.molarMass()
            + sulfide / Constituent.HYDROSULFIDE.molarMass() + 2 * thio / Constituent.THIOSULFATE.molarMass());
        return new double[] { iron / 20, sulfur / 2, Math.min(calcium / 40, bicarbonate / 122) };
    }

    private static int strongest(double[] amounts) {
        int strongest = amounts[0] >= amounts[1] ? 0 : 1;
        return amounts[2] > amounts[strongest] ? 2 : strongest;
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
        if (ancient) {
            data.putBoolean("Ancient", true);
        }
        tag.put("MineralDeposit", data);
    }

    public void load(CompoundTag tag) {
        var data = tag.getCompound("MineralDeposit");
        stage = Math.clamp(data.getInt("Stage"), 0, 3);
        color = data.getInt("Color") & 0xffffff;
        float stored = data.contains("Strength", Tag.TAG_ANY_NUMERIC) ? data.getFloat("Strength")
            : tag.contains("MineralDeposit", Tag.TAG_COMPOUND) ? 0.4f : 0f;
        strength = Float.isFinite(stored) ? Math.clamp(stored, 0f, 1f) : 0.4f;
        ancient = data.getBoolean("Ancient");
        exposure[0] = data.getDouble("Iron");
        exposure[1] = data.getDouble("Sulfur");
        exposure[2] = data.getDouble("Calcite");
    }
}

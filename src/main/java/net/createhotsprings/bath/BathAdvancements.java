package net.createhotsprings.bath;

import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.spring.SpringType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;

/** The advancements for where, how and with whom a bather soaks. Only a soak up to the shoulders counts, not a foot bath. */
public final class BathAdvancements {
    /** 湯治: full soaks on this many different in-game days. */
    public static final int TOJI_DAYS = 7;

    private BathAdvancements() { }

    /** {@code company}: an animal or a villager shares the bath. */
    public static void check(ServerLevel level, Player player, Bathing.Conditions conditions, boolean hinoki, boolean muddy, boolean company) {
        if (conditions.rotten()) {
            HSAdvancements.grant(player, "rotten_bath");
            return;
        }
        if (conditions.band() == Bathing.Band.SCALDING) {
            HSAdvancements.grant(player, "scalding_bath");
        }
        if (hinoki) {
            HSAdvancements.grant(player, "hinoki_bath");
        }
        if (muddy) {
            HSAdvancements.grant(player, "mud_bath");
        }
        if (company) {
            HSAdvancements.grant(player, "animal_bath");
        }
        if (conditions.healing()) {
            if (conditions.sourceFlowing()) {
                HSAdvancements.grant(player, "source_flow");
            }
            if (strong(conditions)) {
                HSAdvancements.grant(player, "strong_spring");
            }
            if (conditions.types().stream().filter(type -> type != SpringType.SIMPLE).count() >= 3) {
                HSAdvancements.grant(player, "multi_spring");
            }
        }
        var head = BlockPos.containing(player.getEyePosition());
        if (level.dimensionType().natural() && level.canSeeSky(head)) {
            boolean snowing = level.isRaining() && level.getBiome(head).value().getPrecipitationAt(head) == Biome.Precipitation.SNOW;
            if (snowing) {
                HSAdvancements.grant(player, "snow_bath");
            }
            long time = level.getDayTime() % 24000L;
            if (!level.isRaining() && time >= 13000 && time < 23000 && level.getMoonPhase() == 0) {
                HSAdvancements.grant(player, "moon_bath");
            }
        }
        if (player.getData(net.createhotsprings.registry.HSAttachments.BATHING).soakTicks() >= Bathing.FULL_SOAK
                && countDay(HSAdvancements.saved(player), level.getDayTime() / 24000L) >= TOJI_DAYS) {
            HSAdvancements.grant(player, "toji");
        }
    }

    /** Whether any type of the water is strong enough for level II. */
    public static boolean strong(Bathing.Conditions conditions) {
        return conditions.types().stream().anyMatch(type -> type != SpringType.SIMPLE && conditions.amplifier(type) > 0);
    }

    /** Counts {@code day} among the days with a full soak and returns how many there are; the same day counts once. */
    public static int countDay(net.minecraft.nbt.CompoundTag data, long day) {
        int days = data.getInt("toji_days");
        if (days == 0 || data.getLong("toji_last_day") != day) {
            days++;
            data.putInt("toji_days", days);
            data.putLong("toji_last_day", day);
        }
        return days;
    }
}

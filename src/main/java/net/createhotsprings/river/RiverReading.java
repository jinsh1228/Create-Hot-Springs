package net.createhotsprings.river;

import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringSurvey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * What the geothermal meter tells of the hot ground under rivers and lakes (川湯) and in sea caves: how the ground it points at reacts, and which way and how
 * far the nearest patch lies. It does not say how hot the water is.
 */
public record RiverReading(Reaction reaction, SpringSurvey.Heading heading, int distance, boolean cave) {
    /** Blocks within which a patch is told of. */
    public static final int RANGE = 128;
    private static final String KEY = CreateHotSprings.MOD_ID + ".meter.river.";

    public enum Reaction {
        /** Outside the patch. */
        AWAY("away"),
        /** Hot ground, but no water rises just here. */
        FAINT("faint"),
        /** Hot water rises if this column is dug away. */
        STRONG("strong"),
        /** On the land over a sea cave whose floor is hot. */
        OVER("over");

        private final String id;

        Reaction(String id) {
            this.id = id;
        }
    }

    public static Optional<RiverReading> read(ServerLevel level, BlockPos pos) {
        var here = RiverSprings.at(level, pos);
        if (here.isPresent()) {
            boolean cave = here.get().cave();
            var reaction = cave && pos.getY() > here.get().caveSea() + RiverPool.MAX_DEPTH ? Reaction.OVER
                : here.get().seeps(pos.getX(), pos.getZ()) ? Reaction.STRONG : Reaction.FAINT;
            return Optional.of(new RiverReading(reaction, SpringSurvey.Heading.HERE, 0, cave));
        }
        return RiverSprings.nearest(level, pos.getX(), pos.getZ()).map(field -> {
            int dx = field.x() - pos.getX();
            int dz = field.z() - pos.getZ();
            return new RiverReading(Reaction.AWAY, SpringSurvey.Heading.of(dx, dz), (int) Math.round(Math.hypot(dx, dz)), field.cave());
        }).filter(reading -> reading.distance() <= RANGE);
    }

    public Component message() {
        return Component.translatable(KEY + (cave ? "cave." : "") + reaction.id, heading.displayName(), Math.max(10, Math.round(distance / 10f) * 10));
    }
}

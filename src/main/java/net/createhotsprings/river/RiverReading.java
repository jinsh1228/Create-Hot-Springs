package net.createhotsprings.river;

import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringSurvey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * What the geothermal meter tells of the hot ground under rivers and lakes (川湯): how the ground it points at reacts, and which way and how
 * far the nearest patch lies. It does not say how hot the water is.
 */
public record RiverReading(Reaction reaction, SpringSurvey.Heading heading, int distance) {
    /** Blocks within which a patch is told of. */
    public static final int RANGE = 128;
    private static final String KEY = CreateHotSprings.MOD_ID + ".meter.river.";

    public enum Reaction {
        /** Outside the patch. */
        AWAY("away"),
        /** Hot ground, but no water rises just here. */
        FAINT("faint"),
        /** Hot water rises if this column is dug away. */
        STRONG("strong");

        private final String id;

        Reaction(String id) {
            this.id = id;
        }
    }

    public static Optional<RiverReading> read(ServerLevel level, BlockPos pos) {
        var here = RiverSprings.at(level, pos);
        if (here.isPresent()) {
            return Optional.of(new RiverReading(here.get().seeps(pos.getX(), pos.getZ()) ? Reaction.STRONG : Reaction.FAINT, SpringSurvey.Heading.HERE, 0));
        }
        return RiverSprings.nearest(level, pos.getX(), pos.getZ()).map(field -> {
            int dx = field.x() - pos.getX();
            int dz = field.z() - pos.getZ();
            return new RiverReading(Reaction.AWAY, SpringSurvey.Heading.of(dx, dz), (int) Math.round(Math.hypot(dx, dz)));
        }).filter(reading -> reading.distance() <= RANGE);
    }

    public Component message() {
        return Component.translatable(KEY + reaction.id, heading.displayName(), Math.max(10, Math.round(distance / 10f) * 10));
    }
}

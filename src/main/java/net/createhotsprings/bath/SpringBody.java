package net.createhotsprings.bath;

import net.minecraft.world.entity.Entity;

/**
 * What every entity remembers of hot spring water. The game only knows its own water, so a dip into a river, a bath or a lake of this mod would make
 * no splash. Implemented on {@link Entity} by a mixin.
 */
public interface SpringBody {
    /** Ticks after which a body that was not told to be in the water any more has left it. Baths tell it after the entities have moved. */
    int LEAVES = 2;

    /** The body is in hot spring water now. To be told every tick. It splashes as it gets in. */
    void japanese_hot_springs$touch(double surface);

    boolean japanese_hot_springs$wet();

    /** Whether its eyes are under the water too. */
    boolean japanese_hot_springs$submerged();

    static void touch(Entity entity, double surface) {
        ((SpringBody) entity).japanese_hot_springs$touch(surface);
    }

    /** Whether an entity is in the water of a hot river, a bath or a lake. */
    static boolean wet(Entity entity) {
        return ((SpringBody) entity).japanese_hot_springs$wet();
    }

    static boolean submerged(Entity entity) {
        return ((SpringBody) entity).japanese_hot_springs$submerged();
    }
}

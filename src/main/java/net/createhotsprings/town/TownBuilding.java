package net.createhotsprings.town;

import java.util.List;
import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;

/**
 * The building templates of {@code tools/generate_town.py}. Every template faces north. Its layer 0 lies underground and its layer 1 is the ground,
 * so a building whose ground is at y has its template at y - 1.
 */
public enum TownBuilding {
    INN_PALACE(49, 55, 50, 24, new Inlet(24, 5, 49, Direction.SOUTH, 7, 0, 15)),
    INN_GRAND_A(43, 45, 25, 21),
    INN_GRAND_B(37, 50, 25, 18),
    INN_STREET_A(31, 40, 25, 15),
    INN_STREET_B(31, 40, 25, 15),
    INN_GARDEN_A(40, 30, 48, 30, new Inlet(17, 4, 47, Direction.SOUTH, 7, 0, 15)),
    INN_GARDEN_B(40, 30, 48, 30, new Inlet(17, 4, 47, Direction.SOUTH, 7, 0, 15)),
    PUBLIC_BATH_A(47, 32, 40, 23, new Inlet(23, 3, 39, Direction.SOUTH, 1, 1, 8), new Inlet(25, 5, 39, Direction.SOUTH, 3, 0, 24)),
    PUBLIC_BATH_B(47, 32, 40, 23, new Inlet(23, 3, 39, Direction.SOUTH, 1, 1, 8), new Inlet(25, 5, 39, Direction.SOUTH, 3, 0, 24)),
    HILLSIDE_BATH(31, 28, 29, 15, new Inlet(15, 3, 28, Direction.SOUTH, 1, 1, 8), new Inlet(17, 4, 28, Direction.SOUTH, 4, 0, 18)),
    GRAND_BATH(51, 37, 55, 25,
        new Inlet(0, 5, 37, Direction.WEST, 1, 0, 22),
        new Inlet(50, 5, 37, Direction.EAST, 1, 0, 22),
        new Inlet(25, 2, 54, Direction.SOUTH, 7, 1, 7),
        new Inlet(27, 4, 54, Direction.SOUTH, 6, 2, 20)),
    FOOT_BATH(11, 14, 10, 5, new Inlet(0, 3, 0, Direction.NORTH, 2, 0, 9)),
    SHOP_SWEETS(13, 18, 12, 6),
    SHOP_GIFTS(13, 18, 12, 6),
    SHOP_NOODLES(13, 18, 12, 6),
    TEA_HOUSE(17, 14, 15, 8),
    KEEPER_HUT(11, 12, 12, 6),
    SHRINE(11, 14, 17, 5),
    SPRING_TOWER(9, 14, 9, 4),
    TOWN_GATE(13, 14, 5, 6),
    CHERRY_A(11, 13, 11, 5),
    CHERRY_B(11, 13, 11, 5),
    CHERRY_C(11, 13, 11, 5),
    PINE_A(9, 13, 9, 4),
    STREET_LAMP(1, 5, 1, 0),
    BENCH(5, 7, 3, 2);

    /**
     * Where water enters: a trough on the edge of the template, the side it opens to, how many troughs from there on lie level, the spring of the
     * town it should come from, and the troughs from there to the farthest bath.
     */
    public record Inlet(int x, int y, int z, Direction side, int run, int spring, int indoor) {}

    public final Vec3i size;
    /** The column of the entrance on the front row. */
    public final int door;
    public final List<Inlet> inlets;

    TownBuilding(int width, int height, int depth, int door, Inlet... inlets) {
        size = new Vec3i(width, height, depth);
        this.door = door;
        this.inlets = List.of(inlets);
    }

    public boolean bathhouse() {
        return this == PUBLIC_BATH_A || this == PUBLIC_BATH_B || this == HILLSIDE_BATH || this == GRAND_BATH;
    }

    public ResourceLocation template() {
        return CreateHotSprings.id("town/" + name().toLowerCase(java.util.Locale.ROOT));
    }
}

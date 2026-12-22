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
    INN_GRAND_A(43, 34, 23, 21),
    INN_GRAND_B(37, 38, 23, 18),
    INN_STREET_A(31, 34, 23, 15),
    INN_STREET_B(31, 30, 23, 15),
    INN_GARDEN_A(40, 26, 35, 30, new Inlet(13, 3, 0, Direction.NORTH, 2, 0, 10)),
    INN_GARDEN_B(40, 26, 35, 30, new Inlet(13, 3, 0, Direction.NORTH, 2, 0, 10)),
    PUBLIC_BATH_A(41, 27, 31, 21, new Inlet(21, 3, 30, Direction.SOUTH, 1, 1, 8), new Inlet(23, 4, 30, Direction.SOUTH, 7, 0, 21)),
    PUBLIC_BATH_B(41, 27, 31, 21, new Inlet(21, 3, 30, Direction.SOUTH, 1, 1, 8), new Inlet(23, 4, 30, Direction.SOUTH, 7, 0, 21)),
    GRAND_BATH(43, 34, 50, 21,
        new Inlet(0, 4, 32, Direction.WEST, 4, 0, 19),
        new Inlet(42, 4, 32, Direction.EAST, 4, 0, 19),
        new Inlet(21, 2, 49, Direction.SOUTH, 7, 1, 7),
        new Inlet(23, 4, 49, Direction.SOUTH, 4, 2, 18)),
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
        return this == PUBLIC_BATH_A || this == PUBLIC_BATH_B || this == GRAND_BATH;
    }

    public ResourceLocation template() {
        return CreateHotSprings.id("town/" + name().toLowerCase(java.util.Locale.ROOT));
    }
}

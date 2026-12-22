package net.createhotsprings.registry;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.createhotsprings.decor.ChochinBlock;
import net.createhotsprings.decor.DecorBlock;
import net.createhotsprings.decor.FaucetBlock;
import net.createhotsprings.decor.FutonBlock;
import net.createhotsprings.decor.LockerBlock;
import net.createhotsprings.decor.OnsenSignBlock;
import net.createhotsprings.decor.RidgeTileBlock;
import net.createhotsprings.decor.RyukyuTatamiBlock;
import net.createhotsprings.decor.SlidingDoorBlock;
import net.createhotsprings.decor.TatamiBlock;
import net.createhotsprings.decor.ZabutonBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Japanese building materials and furniture (和の建材). Their looks, recipes and names come from {@code art/japanese_materials/generate.py}. */
public final class HSDecor {
    /** What a material is for; the creative tab and the Ponder scenes go by these. */
    public enum Group { DOORS, TATAMI, ROOF, WALLS, LAMPS, ROOM, TILES, STONE, WASHROOM, SIGNS }

    private static final Map<String, DeferredBlock<Block>> ALL = new LinkedHashMap<>();
    private static final Map<Group, List<String>> GROUPS = new java.util.EnumMap<>(Group.class);
    private final DeferredRegister.Blocks blocks;
    private Group group;

    private HSDecor(DeferredRegister.Blocks blocks) {
        this.blocks = blocks;
    }

    /** Every material by its registry name, in the order of the creative tab. */
    public static Map<String, DeferredBlock<Block>> all() {
        return Collections.unmodifiableMap(ALL);
    }

    public static Block get(String name) {
        return ALL.get(name).get();
    }

    public static List<String> of(Group group) {
        return Collections.unmodifiableList(GROUPS.get(group));
    }

    static void register(DeferredRegister.Blocks blocks) {
        new HSDecor(blocks).everything();
    }

    private void everything() {
        group = Group.DOORS;
        for (var door : List.of("shoji_door", "fusuma", "pine_fusuma", "lattice_door", "sliding_door")) {
            add(door, SlidingDoorBlock::new, wood(MapColor.WOOD).strength(1.5f).noOcclusion().pushReaction(PushReaction.DESTROY));
        }
        for (var window : List.of("shoji_window", "lattice_window")) {
            decor(window, wood(MapColor.WOOD).strength(1), Block.box(0, 0, 7, 16, 16, 9));
        }

        group = Group.TATAMI;
        add("tatami", TatamiBlock::new, Properties.of().mapColor(MapColor.TERRACOTTA_LIGHT_GREEN).strength(.8f).sound(SoundType.GRASS).ignitedByLava());
        add("ryukyu_tatami", RyukyuTatamiBlock::new,
            Properties.of().mapColor(MapColor.TERRACOTTA_LIGHT_GREEN).strength(.8f).sound(SoundType.GRASS).ignitedByLava());

        group = Group.ROOF;
        for (var glaze : List.of("", "red_", "green_")) {
            var color = glaze.isEmpty() ? MapColor.COLOR_GRAY : glaze.equals("red_") ? MapColor.TERRACOTTA_RED : MapColor.WARPED_STEM;
            family(glaze + "roof_tiles", glaze + "roof_tile", stone(color, SoundType.DEEPSLATE_TILES));
            add(glaze + "ridge_tile", RidgeTileBlock::new, stone(color, SoundType.DEEPSLATE_TILES).noOcclusion());
            decor(glaze + "onigawara", stone(color, SoundType.DEEPSLATE_TILES), Shapes.or(Block.box(1, 0, 1, 15, 14, 4), Block.box(3, 0, 4, 13, 8, 16)));
        }

        group = Group.WALLS;
        family("shikkui", "shikkui", stone(MapColor.TERRACOTTA_WHITE, SoundType.CALCITE));
        add("namako_wall", Block::new, stone(MapColor.COLOR_GRAY, SoundType.DEEPSLATE_TILES));
        family("yakisugi", "yakisugi", Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2, 3).sound(SoundType.WOOD));

        group = Group.LAMPS;
        for (var color : List.of("red", "white")) {
            add(color + "_chochin", ChochinBlock::new, Properties.of().mapColor(color.equals("red") ? MapColor.COLOR_RED : MapColor.SNOW)
                .strength(.3f).sound(SoundType.BAMBOO).lightLevel(state -> 14).noOcclusion().ignitedByLava());
        }
        add("andon", properties -> new Block(properties) {
            private final VoxelShape outline = box(2, 0, 2, 14, 16, 14);

            @Override
            protected VoxelShape getShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
                    net.minecraft.core.BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
                return outline;
            }
        }, wood(MapColor.SAND).strength(.5f).lightLevel(state -> 13).noOcclusion());
        for (var color : List.of("red", "indigo")) {
            add(color + "_wagasa", properties -> new Block(properties) {
                private final VoxelShape outline = box(5, 0, 5, 11, 16, 11);

                @Override
                protected VoxelShape getShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
                        net.minecraft.core.BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
                    return outline;
                }
            }, wood(color.equals("red") ? MapColor.COLOR_RED : MapColor.COLOR_BLUE).strength(.5f).noOcclusion());
        }

        group = Group.ROOM;
        for (var color : List.of("crimson", "indigo", "mustard", "moss")) {
            add(color + "_zabuton", ZabutonBlock::new, cloth());
        }
        decor("chabudai", wood(MapColor.WOOD).strength(1), Shapes.or(Block.box(0, 6, 0, 16, 8.5, 16), Block.box(3, 0, 3, 13, 6, 13)));
        add("futon", FutonBlock::new, cloth().pushReaction(PushReaction.DESTROY));

        group = Group.TILES;
        for (var tile : List.of("hexagon_tile", "aqua_hexagon_tile", "rose_hexagon_tile", "mosaic_tile", "green_mosaic_tile", "rose_mosaic_tile")) {
            family(tile, tile, stone(MapColor.TERRACOTTA_WHITE, SoundType.STONE));
        }

        group = Group.STONE;
        add("natural_stone_bath_rim", Block::new, stone(MapColor.STONE, SoundType.STONE));
        add("mikage_bath_rim", Block::new, stone(MapColor.QUARTZ, SoundType.STONE));
        family("mikage_stone", "mikage_stone", stone(MapColor.QUARTZ, SoundType.STONE));
        family("polished_mikage_stone", "polished_mikage_stone", stone(MapColor.QUARTZ, SoundType.STONE));
        family("river_stones", "river_stone", stone(MapColor.STONE, SoundType.STONE));
        // Not a full cube: the sides of its upper stones would take the light of the blocks around it and turn black beside the ground.
        decor("bath_boulder", stone(MapColor.STONE, SoundType.STONE), Shapes.or(Block.box(0, 0, 0, 16, 13, 16), Block.box(1, 13, 2, 15, 16, 15)));

        group = Group.WASHROOM;
        decor("wash_mirror", Properties.of().mapColor(MapColor.METAL).strength(.5f).sound(SoundType.GLASS),
            Shapes.or(Block.box(0, 0, 15, 16, 16, 16), Block.box(0, 0, 12, 16, 1, 15)));
        add("wash_faucet", FaucetBlock::new, Properties.of().mapColor(MapColor.METAL).strength(1).sound(SoundType.COPPER).noOcclusion());
        add("clothes_locker", properties -> new LockerBlock(properties, 3), Properties.of().mapColor(MapColor.TERRACOTTA_CYAN).strength(2.5f).sound(SoundType.METAL));
        add("shoe_locker", properties -> new LockerBlock(properties, 2), wood(MapColor.WOOD).strength(2));

        group = Group.SIGNS;
        add("onsen_sign", OnsenSignBlock::new, sign());
        add("large_onsen_sign", OnsenSignBlock::new, sign());
    }

    private void add(String name, Function<Properties, ? extends Block> factory, Properties properties) {
        var block = blocks.<Block>register(name, () -> factory.apply(properties));
        ALL.put(name, block);
        GROUPS.computeIfAbsent(group, key -> new java.util.ArrayList<>()).add(name);
    }

    private void decor(String name, Properties properties, VoxelShape north) {
        add(name, given -> new DecorBlock(given, north), properties.noOcclusion());
    }

    /** A block with its stairs and its slab. */
    private void family(String base, String stem, Properties properties) {
        add(base, Block::new, properties);
        var block = ALL.get(base);
        add(stem + "_stairs", given -> new StairBlock(block.get().defaultBlockState(), given), properties);
        add(stem + "_slab", SlabBlock::new, properties);
    }

    private static Properties wood(MapColor color) {
        return Properties.of().mapColor(color).sound(SoundType.WOOD).ignitedByLava();
    }

    private static Properties stone(MapColor color, SoundType sound) {
        return Properties.of().mapColor(color).strength(1.5f, 6).sound(sound).requiresCorrectToolForDrops();
    }

    private static Properties cloth() {
        return Properties.of().mapColor(MapColor.COLOR_RED).strength(.2f).sound(SoundType.WOOL).noOcclusion().ignitedByLava();
    }

    private static Properties sign() {
        return Properties.of().mapColor(MapColor.SAND).strength(1).sound(SoundType.WOOD).noOcclusion().ignitedByLava()
            .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 10 : 0);
    }
}

package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathCoverBlock;
import net.createhotsprings.bath.BathDrainBlock;
import net.createhotsprings.bath.BathFilterBlock;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.yubatake.YubatakeBlock;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.well.WellheadBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateHotSprings.MOD_ID);

    public static final DeferredBlock<WellheadBlock> WELLHEAD = BLOCKS.register("wellhead", () -> new WellheadBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 6.0f).sound(SoundType.COPPER).requiresCorrectToolForDrops().noOcclusion()));

    public static final DeferredBlock<BathSpoutBlock> BATH_SPOUT = BLOCKS.register("bath_spout", () -> new BathSpoutBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    /** Placed only by the world generator, at natural pools; drops nothing. */
    public static final DeferredBlock<SpringVentBlock> SPRING_VENT = BLOCKS.register("spring_vent", () -> new SpringVentBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.TERRACOTTA_WHITE).strength(3.0f, 6.0f).sound(SoundType.CALCITE).requiresCorrectToolForDrops()));
    public static final DeferredBlock<BathDrainBlock> BATH_DRAIN = BLOCKS.register("bath_drain", () -> new BathDrainBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));

    public static final DeferredBlock<BathCoverBlock> BATH_COVER = BLOCKS.register("bath_cover", () -> new BathCoverBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).ignitedByLava()));
    public static final DeferredBlock<BathFilterBlock> BATH_FILTER = BLOCKS.register("bath_filter", () -> new BathFilterBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 6.0f).sound(SoundType.COPPER).requiresCorrectToolForDrops()));
    public static final DeferredBlock<NoticeBoardBlock> NOTICE_BOARD = BLOCKS.register("notice_board", () -> new NoticeBoardBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).noCollission().ignitedByLava()));
    public static final DeferredBlock<YubatakeBlock> YUBATAKE = BLOCKS.register("yubatake", () -> new YubatakeBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));

    private HSBlocks() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }
}

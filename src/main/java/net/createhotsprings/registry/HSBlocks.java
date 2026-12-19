package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathDrainBlock;
import net.createhotsprings.bath.BathSpoutBlock;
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
    public static final DeferredBlock<BathDrainBlock> BATH_DRAIN = BLOCKS.register("bath_drain", () -> new BathDrainBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));

    private HSBlocks() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }
}

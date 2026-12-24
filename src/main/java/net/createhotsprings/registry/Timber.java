package net.createhotsprings.registry;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Timber {
    private static final List<DeferredBlock<?>> ALL = new ArrayList<>();
    private final DeferredRegister.Blocks blocks;
    private final List<Runnable> fireRules = new ArrayList<>();

    private Timber(DeferredRegister.Blocks blocks) {
        this.blocks = blocks;
    }

    /** Every block of the timbers, a species at a time: the order of the creative tab. */
    static List<DeferredBlock<?>> all() {
        return java.util.Collections.unmodifiableList(ALL);
    }

    static void register(DeferredRegister.Blocks blocks, IEventBus bus) {
        var timber = new Timber(blocks);
        timber.species("sugi");
        timber.species("hinoki");
        timber.add("yuzu_log", () -> new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG)), 5, 5);
        timber.add("yuzu_leaves", () -> new net.createhotsprings.block.YuzuLeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES)), 30, 60);
        var id = CreateHotSprings.id("yuzu");
        var tree = new TreeGrower(id.toString(), Optional.empty(),
            Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, id)), Optional.empty());
        timber.add("yuzu_sapling", () -> new SaplingBlock(tree, Properties.ofFullCopy(Blocks.OAK_SAPLING)), 0, 0);
        bus.addListener((FMLCommonSetupEvent event) ->
            event.enqueueWork(() -> timber.fireRules.forEach(Runnable::run)));
    }

    private <T extends Block> DeferredBlock<T> add(String id, Supplier<T> factory, int spread, int burn) {
        var block = blocks.register(id, factory);
        HSItems.registry().registerSimpleBlockItem(block);
        ALL.add(block);
        if (burn > 0) {
            fireRules.add(() -> ((FireBlock) Blocks.FIRE).setFlammable(block.get(), spread, burn));
        }
        return block;
    }

    private void species(String name) {
        for (String suffix : List.of("_log", "_wood")) {
            var stripped = add("stripped_" + name + suffix,
                () -> new RotatedPillarBlock(Properties.ofFullCopy(Blocks.STRIPPED_SPRUCE_LOG)), 5, 5);
            add(name + suffix, () -> new RotatedPillarBlock(Properties.ofFullCopy(Blocks.SPRUCE_LOG)) {
                @Override
                public BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility ability, boolean simulate) {
                    if (ability == ItemAbilities.AXE_STRIP && context.getItemInHand().canPerformAction(ability)) {
                        return stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
                    }
                    return super.getToolModifiedState(state, context, ability, simulate);
                }
            }, 5, 5);
        }
        var planks = add(name + "_planks", () -> new Block(Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)), 5, 20);
        add(name + "_stairs", () -> new StairBlock(planks.get().defaultBlockState(),
            Properties.ofFullCopy(Blocks.SPRUCE_STAIRS)), 5, 20);
        add(name + "_slab", () -> new SlabBlock(Properties.ofFullCopy(Blocks.SPRUCE_SLAB)), 5, 20);
        add(name + "_leaves", () -> new LeavesBlock(Properties.ofFullCopy(Blocks.SPRUCE_LEAVES)), 30, 60);
        var id = CreateHotSprings.id(name);
        var tree = new TreeGrower(id.toString(), Optional.empty(),
            Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, id)), Optional.empty());
        add(name + "_sapling", () -> new SaplingBlock(tree, Properties.ofFullCopy(Blocks.SPRUCE_SAPLING)), 0, 0);
    }
}

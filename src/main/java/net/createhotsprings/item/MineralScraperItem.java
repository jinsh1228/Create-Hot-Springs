package net.createhotsprings.item;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Takes the crust that hot spring water left on flumes, outlets and baths off again, one of its three stages at a time. */
public class MineralScraperItem extends Item {
    private static final String KEY = "japanese_hot_springs.mineral_scraper.";
    /** How far from a hot river its rock is taken to be stained. */
    private static final int BANK = 2;

    public MineralScraperItem(Properties properties) {
        super(properties);
    }

    /** Before the block's own use, so that a flume or a spout does not take the click for something else. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var found = level.getBlockEntity(pos);
        if (found instanceof BathSpoutBlockEntity seep) {
            found = seep.lead();
        }
        var deposit = deposit(found);
        if (deposit == null) {
            found = stainedBath(level, pos);
            deposit = deposit(found);
        }
        if (deposit == null && !riverbank(level, pos)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            var player = context.getPlayer();
            String problem = problem(found, deposit);
            if (problem != null) {
                if (player != null) {
                    player.displayClientMessage(Component.translatable(KEY + problem), true);
                }
                return InteractionResult.CONSUME;
            }
            int color = deposit.color();
            deposit.scrape();
            found.setChanged();
            server.sendBlockUpdated(found.getBlockPos(), found.getBlockState(), found.getBlockState(), Block.UPDATE_CLIENTS);
            server.playSound(null, pos, HSSounds.SCRAPE.get(), SoundSource.BLOCKS, .7f, .8f + .2f * server.random.nextFloat());
            var at = context.getClickLocation();
            server.sendParticles(new DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), .8f), at.x, at.y, at.z, 10, .15, .08, .15, 0);
            if (player != null) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(context.getHand()));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean isValidRepairItem(ItemStack scraper, ItemStack material) {
        return material.is(Items.IRON_INGOT) || super.isValidRepairItem(scraper, material);
    }

    /** Why nothing comes off here, or null when something does. A river's rock has no deposit of its own. */
    private static String problem(BlockEntity holder, MineralDeposit deposit) {
        if (deposit == null || deposit.ancient()) {
            return "ancient";
        }
        if (holder instanceof ChannelEntity channel && channel.covered()) {
            return "covered";
        }
        return deposit.stage() == 0 ? "clean" : null;
    }

    private static MineralDeposit deposit(BlockEntity holder) {
        if (holder instanceof ChannelEntity channel) {
            return channel.deposit();
        }
        if (holder instanceof NozzleEntity nozzle && nozzle.kind() != NozzleBlock.Kind.SEAT) {
            return nozzle.deposit();
        }
        return holder instanceof BathSpoutBlockEntity bath ? bath.deposit() : null;
    }

    /** The bath whose crust shows on this block of its rim, its walls or its floor. Its spout may be several chunks away. */
    private static BathSpoutBlockEntity stainedBath(Level level, BlockPos pos) {
        int radius = AlpinePool.MAX_WIDTH / 16 + 1;
        var origin = new ChunkPos(pos);
        for (int x = origin.x - radius; x <= origin.x + radius; x++) {
            for (int z = origin.z - radius; z <= origin.z + radius; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity bath && bath.deposit().stage() > 0 && bath.shape().whole()
                        && bath.shape().bounds().inflate(1.5).contains(pos.getCenter()) && stained(bath, pos)) {
                        return bath;
                    }
                }
            }
        }
        return null;
    }

    private static boolean stained(BathSpoutBlockEntity bath, BlockPos pos) {
        var shape = bath.shape();
        if (shape.contains(pos.getX(), pos.getZ())) {
            return pos.getY() == shape.bottomY(pos) - 1;
        }
        for (var edge : bath.stainedEdges()) {
            var wall = edge.wall();
            if (wall.getX() != pos.getX() || wall.getZ() != pos.getZ() || pos.getY() > wall.getY()) {
                continue;
            }
            // Only the wall that faces the water, down to the floor; the outside corners have a crust on top alone.
            if (pos.getY() == wall.getY() || edge.other() == null && pos.getY() >= shape.bottomY(wall.relative(edge.side().getOpposite()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean riverbank(Level level, BlockPos pos) {
        if (!MineralDeposit.holds(level.getBlockState(pos))) {
            return false;
        }
        for (var near : BlockPos.betweenClosed(pos.offset(-BANK, -BANK, -BANK), pos.offset(BANK, BANK, BANK))) {
            if (level.hasChunkAt(near) && level.getBlockState(near).is(HSBlocks.HOT_STREAM.get())) {
                return true;
            }
        }
        return false;
    }
}

package net.createhotsprings.town;

import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public final class Yumori {
    private Yumori() {
    }

    public static void work(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager worker) || worker.tickCount % 60 != 0
                || !(worker.level() instanceof ServerLevel level) || worker.isSleeping() || worker.isTrading()
                || worker.getVillagerData().getProfession() != BantoTrades.YUMORI.get()) {
            return;
        }
        long time = level.getDayTime() % 24000L;
        if (time < 2000 || time >= 9000) {
            return;
        }
        GlobalPos job = worker.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        if (job != null && job.dimension().equals(level.dimension()) && worker.blockPosition().closerThan(job.pos(), 6)
                && harvest(level, job.pos())) {
            worker.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            level.playSound(null, job.pos(), SoundEvents.COMPOSTER_EMPTY, SoundSource.BLOCKS, .45f, 1.2f);
        }
    }

    /** Work from the station. Scan loaded block entities only and never force a distant chunk to load. */
    public static boolean harvest(ServerLevel level, BlockPos station) {
        if (!level.getBlockState(station).is(HSBlocks.FURNISHINGS.get(BathFurniture.Kind.YUMORI_BASKET).get())
                || !(level.getBlockEntity(station) instanceof BasketEntity basket)) {
            return false;
        }
        ChannelEntity fullest = null;
        for (int x = (station.getX() - 32) >> 4; x <= (station.getX() + 32) >> 4; x++) {
            for (int z = (station.getZ() - 32) >> 4; z <= (station.getZ() + 32) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof ChannelEntity flume && !flume.isRemoved() && station.distSqr(flume.getBlockPos()) <= 1024
                            && flume.yunohana() > (fullest == null ? 0 : fullest.yunohana())) {
                        fullest = flume;
                    }
                }
            }
        }
        if (fullest == null) {
            return false;
        }
        // Everything goes into the basket or nothing does.
        var contents = new SimpleContainer(basket.getContainerSize());
        for (int i = 0; i < basket.getContainerSize(); i++) {
            contents.setItem(i, basket.getItem(i).copy());
        }
        for (var kind : fullest.harvest()) {
            if (!contents.addItem(kind).isEmpty()) {
                return false;
            }
        }
        fullest.takeYunohana();
        for (int i = 0; i < basket.getContainerSize(); i++) {
            basket.setItem(i, contents.getItem(i));
        }
        basket.setChanged();
        return true;
    }
}

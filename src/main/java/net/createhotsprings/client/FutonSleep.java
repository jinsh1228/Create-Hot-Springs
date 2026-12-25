package net.createhotsprings.client;

import net.createhotsprings.decor.FutonBlock;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Draws a sleeper inside a futon. The game lays every sleeper at the height of a bed's mattress, which leaves them on top of the quilt, so
 * the body is drawn lower, under the raised quilt of the occupied futon model.
 */
final class FutonSleep {
    /** From the height of a bed to that of a futon. The occupied futon models in art/japanese_materials are made for it. */
    private static final float SINK = 5 / 16f;
    /** Toward the pillow, or the feet of a sleeper come out of the end of the quilt. */
    private static final float TUCK = .5f / 16;

    private FutonSleep() { }

    static void register() {
        // Last, so that the pose is pushed only for a sleeper who is drawn.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FutonSleep::sink);
        NeoForge.EVENT_BUS.addListener(FutonSleep::rise);
    }

    private static boolean inFuton(LivingEntity entity) {
        return entity.isSleeping()
                && entity.getSleepingPos().map(pos -> entity.level().getBlockState(pos).getBlock() instanceof FutonBlock).orElse(false);
    }

    private static void sink(RenderLivingEvent.Pre<?, ?> event) {
        if (!inFuton(event.getEntity())) {
            return;
        }
        event.getPoseStack().pushPose();
        var head = event.getEntity().getBedOrientation();
        event.getPoseStack().translate(head.getStepX() * TUCK, -SINK, head.getStepZ() * TUCK);
        arms(event, false);
    }

    private static void rise(RenderLivingEvent.Post<?, ?> event) {
        if (!inFuton(event.getEntity())) {
            return;
        }
        event.getPoseStack().popPose();
        arms(event, true);
    }

    /** A villager's folded arms stand out from the chest further than the quilt reaches, so they are put away under it. */
    private static void arms(RenderLivingEvent<?, ?> event, boolean shown) {
        if (event.getRenderer().getModel() instanceof VillagerModel<?> villager) {
            villager.root().getChild("arms").visible = shown;
        }
    }
}

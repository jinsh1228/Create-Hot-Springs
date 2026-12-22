package net.createhotsprings.client;

import com.mojang.math.Axis;
import net.createhotsprings.sauna.SeatEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Lays a player who rests on a stone bath along the slab, whichever way they look. */
final class LyingPose {
    private LyingPose() { }

    static void register() {
        // Last, so that the pose is pushed only for a player who is drawn.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LyingPose::turn);
        NeoForge.EVENT_BUS.addListener(LyingPose::turnBack);
        NeoForge.EVENT_BUS.addListener(LyingPose::nameTag);
    }

    /** The turn that lays the head along the seat, or NaN for anyone who does not lie. A sleeper without a bed is drawn with the head to the west. */
    private static float angle(Entity entity) {
        return entity.getVehicle() instanceof SeatEntity seat && seat.lying() ? 90 - seat.getYRot() : Float.NaN;
    }

    private static void turn(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        float turn = angle(player);
        if (Float.isNaN(turn)) {
            return;
        }
        float body = player.getVehicle().getYRot() + 180;
        float head = body + Mth.clamp(Mth.wrapDegrees(player.yHeadRot - body), -40, 40);
        player.yBodyRot = body;
        player.yBodyRotO = body;
        player.yHeadRot = head;
        player.yHeadRotO = head;
        event.getPoseStack().pushPose();
        event.getPoseStack().mulPose(Axis.YP.rotationDegrees(turn));
    }

    private static void turnBack(RenderPlayerEvent.Post event) {
        if (!Float.isNaN(angle(event.getEntity()))) {
            event.getPoseStack().popPose();
        }
    }

    /** The name faces the camera, so it does not turn with the body. */
    private static void nameTag(RenderNameTagEvent event) {
        float turn = angle(event.getEntity());
        if (!Float.isNaN(turn)) {
            event.getPoseStack().mulPose(Axis.YP.rotationDegrees(-turn));
        }
    }
}

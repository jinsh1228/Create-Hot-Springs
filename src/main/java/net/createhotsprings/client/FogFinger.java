package net.createhotsprings.client;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.createhotsprings.bath.PaneSketch;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.network.PaneSketchPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Draws on fogged windows while an empty hand holds the use key: the finger follows the view, frame by frame. */
final class FogFinger {
    private static boolean drawing;
    /** The square touched in the last frame, unless the finger has left the glass since. */
    private static SteamRoom.Pane last;
    private static int across;
    private static int up;
    /** What has been wiped since the last tick. */
    private static final Map<SteamRoom.Pane, IntArrayList> STROKES = new LinkedHashMap<>();

    private FogFinger() {
    }

    static void register(IEventBus bus) {
        bus.addListener(FogFinger::use);
        bus.addListener(FogFinger::frame);
        bus.addListener(FogFinger::tick);
    }

    /** The fogged glass in view within reach, or null. */
    private static BlockHitResult glass(Minecraft mc) {
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && IndoorSteam.fogged(hit.getBlockPos(), hit.getDirection()) ? hit : null;
    }

    private static void use(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        if (!event.isUseItem() || mc.player == null) {
            return;
        }
        if (drawing) {
            // The key is still down: nothing else is used, even where the view has left the glass.
            event.setSwingHand(false);
            event.setCanceled(true);
        } else if (mc.player.getMainHandItem().isEmpty() && !mc.player.isSpectator() && glass(mc) != null) {
            drawing = true;
            last = null;
            event.setCanceled(true);
        }
    }

    private static void frame(RenderFrameEvent.Post event) {
        if (!drawing) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.options.keyUse.isDown() || !mc.player.getMainHandItem().isEmpty()) {
            drawing = false;
            last = null;
            return;
        }
        var hit = glass(mc);
        if (hit == null) {
            last = null;
            return;
        }
        var side = hit.getDirection();
        var pane = new SteamRoom.Pane(hit.getBlockPos(), side);
        int a = PaneSketch.across(side, hit.getLocation());
        int b = PaneSketch.up(side, hit.getLocation());
        boolean joined = last != null && last.side() == side
            && last.pos().get(side.getAxis()) == pane.pos().get(side.getAxis());
        if (joined && a == across && b == up) {
            return;
        }
        PaneSketch.stroke(joined ? across : a, joined ? up : b, a, b, (x, y) -> {
            var on = new SteamRoom.Pane(PaneSketch.pane(pane.pos(), side, x, y), side);
            int square = PaneSketch.square(x, y);
            if (IndoorSteam.wipe(on, square)) {
                STROKES.computeIfAbsent(on, key -> new IntArrayList()).add(square);
            }
        });
        last = pane;
        across = a;
        up = b;
    }

    private static void tick(ClientTickEvent.Post event) {
        if (STROKES.isEmpty()) {
            return;
        }
        if (Minecraft.getInstance().getConnection() != null) {
            STROKES.forEach((pane, squares) -> {
                for (int from = 0; from < squares.size(); from += PaneSketchPayload.MOST) {
                    PacketDistributor.sendToServer(new PaneSketchPayload(pane.pos(), pane.side(),
                        List.copyOf(squares.subList(from, Math.min(squares.size(), from + PaneSketchPayload.MOST)))));
                }
            });
        }
        STROKES.clear();
    }

    /** Another player has drawn. */
    static void receive(PaneSketchPayload stroke) {
        if (!stroke.valid()) {
            return;
        }
        var pane = new SteamRoom.Pane(stroke.pane(), stroke.side());
        for (int square : stroke.squares()) {
            IndoorSteam.wipe(pane, square);
        }
    }
}

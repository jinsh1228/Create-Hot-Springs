package net.createhotsprings.client;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.createhotsprings.flow.AcousticTrace;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class SpringRoom {
    private static final int COUNT = 24;
    private final Probe[] probes = new Probe[COUNT];
    private int next;
    private int remaining;
    private int sampled;
    private Vec3 centre;
    private Response response = Response.OPEN;

    record Response(float send, float decay, float brightness, float delay, float enclosure) {
        static final Response OPEN = new Response(0, .25f, .5f, .006f, 0);
    }

    private static final class Probe {
        final Vec3 offset;
        final LongOpenHashSet sections = new LongOpenHashSet();
        AcousticTrace.Path hit;
        boolean dirty = true;

        Probe(int i) {
            int axis = i / 2;
            double angle = (axis < 4 ? axis : axis - 3.5) * Math.PI / 4;
            double slope = axis < 4 ? 0 : axis % 2 == 0 ? .6 : 1.9;
            offset = new Vec3(Math.cos(angle), slope, Math.sin(angle)).normalize().scale(i % 2 == 0 ? 32 : -32);
        }
    }

    SpringRoom() {
        for (int i = 0; i < COUNT; i++) {
            probes[i] = new Probe(i);
        }
        remaining = COUNT;
    }

    Response response() {
        return response;
    }

    void invalidate(LongOpenHashSet changed) {
        for (var probe : probes) {
            if (!probe.dirty && SpringAudio.intersects(probe.sections, changed)) {
                probe.dirty = true;
                remaining++;
            }
        }
    }

    void listen(AcousticTrace trace, Vec3 ear) {
        if (centre == null || centre.distanceToSqr(ear) > 1 && (remaining == 0 || sampled == 0)) {
            centre = ear;
            remaining = COUNT;
            for (var probe : probes) {
                probe.dirty = true;
            }
        }
        if (remaining == 0) {
            return;
        }
        for (int i = 0; i < 4 && remaining > 0 && trace.raysLeft() > 0 && trace.cellsLeft() > 0; i++) {
            while (!probes[next].dirty) {
                next = (next + 1) % COUNT;
            }
            var probe = probes[next];
            probe.sections.clear();
            trace.watch(probe.sections);
            probe.hit = trace.trace(centre, centre.add(probe.offset), true);
            if (probe.hit == null && trace.cellsLeft() == 0) {
                return;
            }
            probe.dirty = false;
            next = (next + 1) % COUNT;
            remaining--;
            sampled++;
        }
        if (remaining == 0 || sampled >= COUNT) {
            sampled = 0;
            response = estimate();
        }
    }

    private Response estimate() {
        int walls = 0;
        int sides = 0;
        float distance = 0;
        float span = 0;
        float width = 0;
        int pairs = 0;
        int across = 0;
        float reflection = 0;
        float sideReturn = 0;
        float sideDistance = 0;
        for (int i = 0; i < COUNT; i++) {
            var hit = probes[i].hit;
            if (hit == null || hit.reflection() == 0) {
                continue;
            }
            walls++;
            if (i < 8) {
                sides++;
                float strength = hit.reflection() * hit.reflection() * (1 - (float) hit.middle() / 32);
                sideReturn += strength;
                sideDistance += strength * (float) hit.middle();
            }
            distance += (float) hit.middle();
            reflection += hit.reflection();
            if (i % 2 == 1) {
                var opposite = probes[i - 1].hit;
                if (opposite != null && opposite.reflection() > 0) {
                    float length = (float) (hit.middle() + opposite.middle());
                    pairs++;
                    span += length;
                    if (i < 8) {
                        across++;
                        width += length;
                    }
                }
            }
        }
        float closed = Mth.clamp((walls / (float) COUNT - .38f) / .62f, 0, 1) * (.25f + .75f * sides / 8);
        if (closed < .04f && sideReturn < .35f) {
            return Response.OPEN;
        }
        float hard = reflection / walls;
        float size = pairs == 0 ? distance / walls : span / (2 * pairs);
        float delay = (across == 0 ? size * 2 : width / across) / 343;
        float decay = .2f + closed * hard * hard * (.42f + .24f * size);
        float send = closed * (.3f + .7f * hard);
        // A single rock face can reflect sound even when the sky and the opposite side are open.
        float cliff = Math.min(.18f, .08f * sideReturn);
        if (cliff > send) {
            delay = Mth.lerp(1 - send / cliff, delay, 2 * sideDistance / (sideReturn * 343));
            send = cliff;
        }
        return new Response(send, Math.min(3, decay), .22f + .67f * hard,
            Mth.clamp(delay, .006f, .06f), closed);
    }
}

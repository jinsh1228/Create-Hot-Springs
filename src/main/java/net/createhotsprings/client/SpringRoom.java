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

    record Response(float send, float decay, float brightness, float delay) {
        static final Response OPEN = new Response(0, .25f, .5f, .006f);
    }

    private static final class Probe {
        final Vec3 offset;
        final LongOpenHashSet sections = new LongOpenHashSet();
        AcousticTrace.Path hit;
        boolean dirty = true;

        Probe(int i) {
            int band = i / 8;
            double angle = (i % 8 + band * .33) * Math.PI / 4;
            double slope = band == 0 ? 0 : (band == 1 ? 1 : -1) * (i % 2 == 0 ? .6 : 1.9);
            offset = new Vec3(Math.cos(angle), slope, Math.sin(angle)).normalize().scale(32);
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
        float nearest = 32;
        float reflection = 0;
        for (int i = 0; i < COUNT; i++) {
            var hit = probes[i].hit;
            if (hit != null && hit.reflection() > 0) {
                walls++;
                if (i < 8) {
                    sides++;
                }
                distance += (float) hit.middle();
                nearest = Math.min(nearest, (float) hit.middle());
                reflection += hit.reflection();
            }
        }
        float closed = Mth.clamp((walls / (float) COUNT - .38f) / .62f, 0, 1) * (.25f + .75f * sides / 8);
        if (closed < .04f) {
            return Response.OPEN;
        }
        float hard = reflection / walls;
        float size = distance / walls;
        float decay = .22f + closed * hard * hard * (.42f + .24f * size);
        return new Response(closed * (.3f + .7f * hard), Math.min(3, decay), .28f + .64f * hard,
            Mth.clamp(nearest * .0058f, .004f, .06f));
    }
}

package net.createhotsprings.river;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Shares out work on the shape of the ground between a few threads of its own. The caller works too, so it never waits for a thread that is not
 * free. The work must not wait for anything itself, least of all for a chunk: then nothing here can hold up the generation of a world.
 */
public final class Together {
    private static final int HELPERS = Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 1, 6);
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(HELPERS, HELPERS, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
        var thread = new Thread(task, "Hot spring terrain " + NAMES.incrementAndGet());
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });

    static {
        POOL.allowCoreThreadTimeOut(true);
    }

    private Together() { }

    /** Does every piece of work from 0 on once. Each thread asks {@code worker} for tools of its own, which need not be safe to share. */
    public static void each(int count, Supplier<IntConsumer> worker) {
        var next = new AtomicInteger();
        Runnable work = () -> {
            // A helper that comes too late does not even fetch its tools.
            int at = next.getAndIncrement();
            if (at >= count) {
                return;
            }
            var tool = worker.get();
            for (; at < count; at = next.getAndIncrement()) {
                tool.accept(at);
            }
        };
        var helpers = new ArrayList<CompletableFuture<Void>>();
        for (int i = 0; i < Math.min(HELPERS, count - 1); i++) {
            helpers.add(CompletableFuture.runAsync(work, POOL));
        }
        work.run();
        helpers.forEach(CompletableFuture::join);
    }
}

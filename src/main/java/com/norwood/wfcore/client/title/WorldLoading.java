package com.norwood.wfcore.client.title;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import net.minecraft.client.Minecraft;

import com.norwood.wfcore.mixin.MinecraftFrameInvoker;

/** Menu keeps drawing while a singleplayer world opens. */
public final class WorldLoading {
    /** Main thread tasks between two frames, ns. */
    private static final long TASKS = 4_000_000;

    private WorldLoading() {
    }

    /**
     * Data packs off the render thread, as in {@code /reload} and on a dedicated server.
     *
     * @param load takes the executor of the apply stage
     */
    public static <R> CompletableFuture<R> start(Function<Executor, CompletableFuture<R>> load) {
        ExecutorService thread = Executors.newSingleThreadExecutor(task -> {
            Thread worker = new Thread(task, "WFCore world data");
            worker.setDaemon(true);
            return worker;
        });
        CompletableFuture<R> loaded = CompletableFuture.supplyAsync(() -> load.apply(thread), thread).thenCompose(Function.identity());
        loaded.whenComplete((result, error) -> thread.shutdown());
        return loaded;
    }

    public static void await(Minecraft mc, BooleanSupplier done) {
        while (!done.getAsBoolean()) {
            long due = System.nanoTime() + TASKS;
            mc.managedBlock(() -> done.getAsBoolean() || System.nanoTime() >= due);
            frame(mc);
        }
    }

    /** No client tick, no tasks. */
    public static void frame(Minecraft mc) {
        ((MinecraftFrameInvoker) mc).wfcore$runTick(false);
    }
}

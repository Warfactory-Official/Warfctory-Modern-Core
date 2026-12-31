package com.norwood.wfcore.client.render.mask;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import com.norwood.wfcore.WFCore;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * Client-side render mask: the set of structure block positions a machine's GLTF model visually
 * replaces, hidden from the chunk meshers so only the model is seen. Ported from the 1.12.2 coremod's
 * {@code wfcore.api.util.RenderMaskManager}.
 * <p>
 * The masked set is published as an immutable snapshot behind a {@code volatile} reference so the
 * Sodium chunk-build worker threads can read it safely while the main thread mutates it (the
 * 1.12.2 version was main-thread only and relied on the single-threaded chunk builder). The per-machine
 * mapping is only ever touched on the render/main thread.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class RenderMaskManager {

    private RenderMaskManager() {}

    /**
     * Mask changes asked for off the main thread. Flywheel runs a visual's frame plan on its task
     * executor, so {@link com.norwood.wfcore.client.render.gltf.GemRenderMachineVisual} cannot touch the
     * map or the level renderer itself; it posts here instead and the request is applied on the next
     * client tick. The hidden set arrives as a
     * supplier so the structure walk that produces it also runs on the main thread.
     */
    private record Request(BlockPos controllerPos, @Nullable Supplier<Collection<BlockPos>> hidden) {}

    private static final Queue<Request> PENDING = new ConcurrentLinkedQueue<>();

    public static void requestMask(BlockPos controllerPos, Supplier<Collection<BlockPos>> hidden) {
        PENDING.add(new Request(controllerPos.immutable(), hidden));
    }

    public static void requestUnmask(BlockPos controllerPos) {
        PENDING.add(new Request(controllerPos.immutable(), null));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) {
            clear();
            return;
        }
        Request request;
        while ((request = PENDING.poll()) != null) {
            if (request.hidden() == null) {
                removeDisableModel(request.controllerPos());
            } else {
                addDisableModel(request.controllerPos(), request.hidden().get());
            }
        }
        rebuildStale(Minecraft.getInstance());
    }

    /** Immutable snapshot of all masked positions; replaced wholesale on every change. */
    private static volatile Set<BlockPos> modelDisabled = Set.of();
    /** controller position -> the positions it masks. Main/render thread only. */
    private static final Map<BlockPos, Collection<BlockPos>> multiDisabled = new HashMap<>();

    private static LongSet maskedSections = LongSets.EMPTY_SET;

    /** Sections that hold masked blocks; a new set after every change. Main/render thread only. */
    public static LongSet getMaskedSections() {
        return maskedSections;
    }

    public static boolean isControllerMasked(BlockPos controllerPos) {
        return multiDisabled.containsKey(controllerPos);
    }

    /** Controller positions of every currently formed, on-screen animated machine (render/main thread only). */
    public static Set<BlockPos> getMaskedControllers() {
        return multiDisabled.keySet();
    }

    public static void addDisableModel(BlockPos controllerPos, Collection<BlockPos> poses) {
        if (poses == null) {
            return;
        }
        // Tracked even when poses is empty: controllers whose model doesn't hide any structure blocks (e.g.
        // the drill rig) must still register here so they show up in getMaskedControllers(), which the
        // model-transform debugger and isControllerMasked() rely on to know a machine is currently rendering.
        multiDisabled.put(controllerPos, poses);
        rebuildSnapshot();
        updateRenderChunk(poses);
    }

    public static void removeDisableModel(BlockPos controllerPos) {
        Collection<BlockPos> poses = multiDisabled.remove(controllerPos);
        if (poses == null) {
            return;
        }
        rebuildSnapshot();
        updateRenderChunk(poses);
    }

    /** Reads the published snapshot; safe to call from chunk-build worker threads. */
    public static boolean isModelDisabledRaw(BlockPos pos) {
        return modelDisabled.contains(pos);
    }

    public static void clear() {
        PENDING.clear();
        STALE.clear();
        multiDisabled.clear();
        modelDisabled = Set.of();
        maskedSections = LongSets.EMPTY_SET;
    }

    private static void rebuildSnapshot() {
        Set<BlockPos> next = new HashSet<>();
        for (Collection<BlockPos> poses : multiDisabled.values()) {
            next.addAll(poses);
        }
        modelDisabled = next; // publish; never mutated after this point
        LongOpenHashSet sections = new LongOpenHashSet();
        for (BlockPos pos : next) sections.add(SectionPos.asLong(pos));
        maskedSections = sections;
    }

    /** Sections whose mesh may predate the mask. Main/render thread only. */
    private static final Set<SectionPos> STALE = new HashSet<>();

    private static void updateRenderChunk(Collection<BlockPos> poses) {
        for (BlockPos pos : poses) {
            STALE.add(SectionPos.of(pos));
            for (Direction side : Direction.values()) STALE.add(SectionPos.of(pos.relative(side)));
        }
    }

    /** Sodium drops a rebuild asked for during a section's first build, so each waits for that to end. */
    private static void rebuildStale(Minecraft mc) {
        STALE.removeIf(section -> {
            if (!mc.level.hasChunk(section.x(), section.z())) return true;
            if (!mc.levelRenderer.isSectionCompiled(section.origin())) return false;
            mc.levelRenderer.setSectionDirty(section.x(), section.y(), section.z());
            return true;
        });
    }
}

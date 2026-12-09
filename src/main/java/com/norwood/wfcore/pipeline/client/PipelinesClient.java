package com.norwood.wfcore.pipeline.client;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pipeline.PipeAnchorBlockEntity;
import com.norwood.wfcore.pipeline.PipeLinking;
import com.norwood.wfcore.pipeline.PipeProbe;
import com.norwood.wfcore.pipeline.PipeSpanIndex;
import com.norwood.wfcore.pipeline.Pipelines;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.engine_room.flywheel.lib.visualization.VisualizationHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class PipelinesClient {

    /** Turn overhang cap, x radius; sharper joints stay open. */
    private static final double MAX_OVERHANG = 2;

    private static final Map<Level, Runs> RUNS = new HashMap<>();

    private static final class Runs {

        final Map<PipeSpanIndex.Link, PipeRunVisual.Run> byLink = new HashMap<>();
        final Map<BlockPos, List<PipeSpanIndex.Link>> byEnd = new HashMap<>();

        List<PipeSpanIndex.Link> at(BlockPos end) {
            return byEnd.getOrDefault(end, List.of());
        }
    }

    private PipelinesClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            PipeProbe.registerClient();
            SimpleBlockEntityVisualizer.builder(Pipelines.ANCHOR_BE.get())
                    .factory(PipeAnchorVisual::new)
                    .skipVanillaRender(be -> true)
                    .apply();
        });
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> GTMaterials.Steel.getMaterialARGB(), Pipelines.ANCHOR.get());
    }

    public static void refresh(PipeAnchorBlockEntity be) {
        VisualizationHelper.queueUpdate(be);
    }

    /** Client index entry added (or re-added). */
    public static void runAdded(Level level, PipeSpanIndex.Link key, PipeSpanIndex.Entry entry) {
        VisualizationManager vm = VisualizationManager.get(level);
        if (vm == null) return;
        Runs rs = RUNS.computeIfAbsent(level, l -> new Runs());
        PipeRunVisual.Run old = rs.byLink.get(key);
        if (old != null && old.entry().equals(entry)) return;
        if (old != null) {
            vm.effects().queueRemove(old);
            unlink(rs, key, old.entry());
        }
        rs.byEnd.computeIfAbsent(entry.a(), p -> new ArrayList<>()).add(key);
        rs.byEnd.computeIfAbsent(entry.b(), p -> new ArrayList<>()).add(key);
        rs.byLink.put(key, null);
        place(level, vm, rs, key, entry);
        rejoin(level, vm, rs, entry.a(), key);
        rejoin(level, vm, rs, entry.b(), key);
    }

    public static void runRemoved(Level level, PipeSpanIndex.Link key) {
        Runs rs = RUNS.get(level);
        PipeRunVisual.Run old = rs == null ? null : rs.byLink.remove(key);
        if (old == null) return;
        unlink(rs, key, old.entry());
        VisualizationManager vm = VisualizationManager.get(level);
        if (vm == null) return;
        vm.effects().queueRemove(old);
        rejoin(level, vm, rs, old.entry().a(), key);
        rejoin(level, vm, rs, old.entry().b(), key);
    }

    private static void unlink(Runs rs, PipeSpanIndex.Link key, PipeSpanIndex.Entry e) {
        for (BlockPos p : new BlockPos[] { e.a(), e.b() }) {
            List<PipeSpanIndex.Link> l = rs.byEnd.get(p);
            l.remove(key);
            if (l.isEmpty()) rs.byEnd.remove(p);
        }
    }

    /** Re-place runs sharing {@code end}: their overhang depends on {@code changed}. */
    private static void rejoin(Level level, VisualizationManager vm, Runs rs, BlockPos end, PipeSpanIndex.Link changed) {
        for (PipeSpanIndex.Link l : List.copyOf(rs.at(end))) {
            if (!l.equals(changed)) place(level, vm, rs, l, rs.byLink.get(l).entry());
        }
    }

    private static void place(Level level, VisualizationManager vm, Runs rs, PipeSpanIndex.Link key,
                              PipeSpanIndex.Entry e) {
        PipeRunVisual.Run run = new PipeRunVisual.Run(level, e, overhang(level, rs, key, e, true),
                overhang(level, rs, key, e, false));
        PipeRunVisual.Run old = rs.byLink.put(key, run);
        if (run.equals(old)) return;
        if (old != null) vm.effects().queueRemove(old);
        vm.effects().queueAdd(run);
    }

    /**
     * Length past the shared mount that closes the outer corner of the sharpest turn there:
     * r * tan(turn/2) = r * cot(angle/2). GT-pipe end: other leg = GT's connection stub.
     */
    private static float overhang(Level level, Runs rs, PipeSpanIndex.Link key, PipeSpanIndex.Entry e, boolean atA) {
        BlockPos end = atA ? e.a() : e.b();
        Vec3 out = away(e, atA);
        if (level.getBlockState(end).getBlock() instanceof FluidPipeBlock) {
            Vec3 stub = Vec3.atLowerCornerOf(PipeLinking.face(end, atA ? e.b() : e.a()).getNormal()).reverse();
            return (float) (e.radius() * cot(out.dot(stub)));
        }
        double cot = 0;
        for (PipeSpanIndex.Link l : rs.at(end)) {
            if (l.equals(key)) continue;
            PipeSpanIndex.Entry o = rs.byLink.get(l).entry();
            cot = Math.max(cot, cot(out.dot(away(o, o.a().equals(end)))));
        }
        return (float) (e.radius() * cot);
    }

    /** cot(angle/2) from cos(angle), capped. */
    private static double cot(double cos) {
        double c = Math.min(cos, 1 - 1e-9);
        return Math.min(Math.sqrt((1 + c) / (1 - c)), MAX_OVERHANG);
    }

    private static Vec3 away(PipeSpanIndex.Entry e, boolean fromA) {
        return (fromA ? e.to().subtract(e.from()) : e.from().subtract(e.to())).normalize();
    }

    public static void forget(Level level) {
        RUNS.remove(level);
    }
}

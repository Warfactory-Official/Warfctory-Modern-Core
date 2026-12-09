package com.norwood.wfcore.pipeline.client;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.pipeline.PipeLinking;
import com.norwood.wfcore.pipeline.PipeSpanIndex;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.Effect;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visual.LightUpdatedVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.visual.AbstractVisual;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * One run: {@code length} segments (= virtual pipe blocks) + both caps, GT material tint.
 * GT-pipe end => drawn from its run face centre; GT draws the connection stub up to it.
 * Gap: picking / clearance use centre -> centre (<= 0.5 m off near a GT end).
 * Gap: far end's chunk absent on the client => treated as anchor until the run is re-added.
 */
final class PipeRunVisual extends AbstractVisual implements EffectVisual<PipeRunVisual.Run>, LightUpdatedVisual {

    /** {@code overA/B}: length drawn past that end's mount (corner fill); > 0 => no cap (coplanar with the joined wall). */
    record Run(Level level, PipeSpanIndex.Entry entry, float overA, float overB) implements Effect {

        @Override
        public Level level() {
            return level;
        }

        @Override
        public EffectVisual<?> visualize(VisualizationContext ctx, float partialTick) {
            return new PipeRunVisual(ctx, this, partialTick);
        }
    }

    private final List<TransformedInstance> parts = new ArrayList<>();
    private final List<BlockPos> lightAt = new ArrayList<>();

    PipeRunVisual(VisualizationContext ctx, Run run, float partialTick) {
        super(ctx, run.level, partialTick);
        PipeSpanIndex.Entry e = run.entry;
        FluidPipeBlock pipe = e.pipe();
        Model side = PipeBeamModels.side(pipe), cap = PipeBeamModels.cap(pipe);
        float t = pipe.pipeType.getThickness();
        Vec3i o = renderOrigin();
        Vec3 from = mount(e.a(), e.b(), e.from()), d = mount(e.b(), e.a(), e.to()).subtract(from);
        float length = (float) d.length();
        Vector3f f = new Vector3f((float) d.x, (float) d.y, (float) d.z).div(length);
        Vector3f x = new Vector3f(0, 1, 0).cross(f);
        if (x.lengthSquared() < 1e-6f) x.set(1, 0, 0);
        x.normalize();
        Vector3f y = new Vector3f(f).cross(x);
        Matrix4f basis = new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, f.x, f.y, f.z, 0, 0, 0, 0, 1);
        float s0 = -run.overA, s1 = length + run.overB;
        int n = PipeLinking.length(e.a(), e.b());
        float seg = (s1 - s0) / n;
        float cx = (float) (from.x - o.getX()), cy = (float) (from.y - o.getY()), cz = (float) (from.z - o.getZ());
        for (int k = 0; k < n; k++) {
            float at = s0 + seg * k;
            add(side, new Matrix4f().translation(cx + f.x * at, cy + f.y * at, cz + f.z * at)
                    .mul(basis).scale(t, t, seg), BlockPos.containing(from.add(d.scale((k + 0.5) / n))));
        }
        if (run.overA == 0) {
            add(cap, new Matrix4f().translation(cx + f.x * s0, cy + f.y * s0, cz + f.z * s0).mul(basis)
                    .scale(t, t, 1), e.a());
        }
        if (run.overB == 0) add(cap, new Matrix4f().translation(cx + f.x * s1, cy + f.y * s1, cz + f.z * s1).mul(basis)
                .rotateY(Mth.PI).scale(t, t, 1), e.b());
        int argb = pipe.material.getMaterialARGB();
        for (TransformedInstance i : parts) i.colorArgb(argb);
        updateLight(partialTick);
    }

    private Vec3 mount(BlockPos end, BlockPos other, Vec3 centre) {
        if (!(level.getBlockState(end).getBlock() instanceof FluidPipeBlock)) return centre;
        return centre.add(Vec3.atLowerCornerOf(PipeLinking.face(end, other).getNormal()).scale(0.5));
    }

    private void add(Model model, Matrix4f transform, BlockPos light) {
        TransformedInstance i = instancerProvider().instancer(InstanceTypes.TRANSFORMED, model).createInstance();
        i.setTransform(transform);
        parts.add(i);
        lightAt.add(light);
    }

    @Override
    public void setSectionCollector(SectionCollector collector) {
        LongOpenHashSet sections = new LongOpenHashSet();
        for (BlockPos p : lightAt) sections.add(SectionPos.asLong(p));
        collector.sections(sections);
    }

    @Override
    public void updateLight(float partialTick) {
        for (int i = 0; i < parts.size(); i++) {
            TransformedInstance s = parts.get(i);
            s.light(LevelRenderer.getLightColor(level, lightAt.get(i)));
            s.setChanged();
        }
    }

    @Override
    protected void _delete() {
        for (TransformedInstance i : parts) i.delete();
        parts.clear();
        lightAt.clear();
    }
}

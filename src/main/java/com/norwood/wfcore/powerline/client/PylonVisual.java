package com.norwood.wfcore.powerline.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.PowerlineBlock;
import com.norwood.wfcore.powerline.PylonBlockEntity;
import com.norwood.wfcore.powerline.Span;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfAnimation;
import com.wf.gemrender.render.GemRenderInstance;
import com.wf.gemrender.render.GemRenderInstanceTypes;
import com.wf.gemrender.render.PoseCache;
import com.wf.gemrender.render.PoseLod;
import com.wf.gemrender.rope.GemRenderRopeTypes;
import com.wf.gemrender.rope.RopeInstance;
import com.wf.gemrender.rope.RopeModels;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.SimpleDynamicVisual;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Ropes drawn by the owner end only. */
final class PylonVisual extends AbstractBlockEntityVisual<PylonBlockEntity> implements SimpleDynamicVisual {

    private static final ResourceLocation WIRE = WFCore.id("textures/powerline/wire.png");
    private static final int INSULATION_ARGB = 0xFF404040;
    private static final int HOT_ARGB = 0xFFFF5A1E;

    private final ModelCache.Handle<GemRenderGltfModel> handle;
    private final Matrix4f pose = new Matrix4f();
    private record Strand(RopeInstance rope, Span span) {}

    private final List<Strand> ropes = new ArrayList<>();
    private GemRenderGltfModel model;
    private GemRenderInstance body;

    PylonVisual(VisualizationContext ctx, PylonBlockEntity be, float partialTick) {
        super(ctx, be, partialTick);
        this.handle = PylonModels.handle(be.kind());
        PowerlineBlock block = (PowerlineBlock) blockState.getBlock();
        if (block.kind.connector()) {
            Direction f = block.facing(blockState);
            pose.translation(visualPos.getX() + 0.5f, visualPos.getY() + 0.5f, visualPos.getZ() + 0.5f)
                    .rotate(new Quaternionf().rotationTo(0, 1, 0, f.getStepX(), f.getStepY(), f.getStepZ()))
                    .translate(0, -0.5f, 0);
        } else {
            pose.translation(visualPos.getX() + 0.5f, visualPos.getY(), visualPos.getZ() + 0.5f)
                    .rotateY(block.yaw(blockState) * Mth.HALF_PI / 2);
        }
        buildRopes();
    }

    @Override
    public void beginFrame(Context ctx) {
        GemRenderGltfModel m = handle.get();
        if (m == null) return;
        if (body == null || model != m) {
            if (body != null) body.delete();
            model = m;
            body = instancerProvider().instancer(GemRenderInstanceTypes.SKINNED, m.model()).createInstance();
            body.colorArgb(0xFFFFFFFF);
            body.pose.set(pose);
            body.light(computePackedLight());
            body.setChanged();
        }
        int lod = PoseLod.getInstance().levelAt(pos.distToCenterSqr(ctx.camera().getPosition()));
        PoseCache.Pose posed = PoseCache.getInstance()
                .pose(m.layout(), m.bounds(), m.morphs(), (GltfAnimation) null, 0f, lod);
        if (body.boneBase != posed.boneBase() || body.morphBase != posed.morphBase()
                || !body.boneSphere.equals(posed.sphere())) {
            body.boneBase = posed.boneBase();
            body.morphBase = posed.morphBase();
            body.boneSphere.set(posed.sphere());
            body.setChanged();
        }
    }

    @Override
    public void update(float partialTick) {
        deleteRopes();
        buildRopes();
    }

    private void buildRopes() {
        for (Span span : blockEntity.spans()) {
            if (!Span.owner(pos, span.other)) continue;
            Model model = RopeModels.solid(WIRE, 16, 4);
            float[] e = span.ends;
            RopeInstance rope = instancerProvider().instancer(GemRenderRopeTypes.ROPE, model).createInstance();
            rope.between(visualPos.getX() + e[0], visualPos.getY() + e[1], visualPos.getZ() + e[2],
                            visualPos.getX() + e[3], visualPos.getY() + e[4], visualPos.getZ() + e[5])
                    .sag(span.sag())
                    .radius(0.035f + span.wire.pipeType.getThickness() * 0.06f)
                    .tiling(Math.max(1, span.length * 2))
                    .colorArgb(colour(span));
            light(rope, span);
            rope.refresh().setChanged();
            ropes.add(new Strand(rope, span));
        }
    }

    private void light(RopeInstance rope, Span span) {
        float[] e = span.ends;
        rope.light(LevelRenderer.getLightColor(level,
                BlockPos.containing(pos.getX() + e[0], pos.getY() + e[1], pos.getZ() + e[2])));
        rope.lightB(LevelRenderer.getLightColor(level,
                BlockPos.containing(pos.getX() + e[3], pos.getY() + e[4], pos.getZ() + e[5])));
    }

    private static int colour(Span span) {
        int base = span.insulated() ? INSULATION_ARGB : 0xFF000000 | span.wire.material.getMaterialRGB();
        float heat = Mth.clamp((span.temperature() - 293f) / (3000f - 293f), 0f, 1f);
        return heat <= 0 ? base : lerpArgb(base, HOT_ARGB, heat);
    }

    private static int lerpArgb(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF);
        int g = (int) Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF);
        int bl = (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    @Override
    public void updateLight(float partialTick) {
        if (body != null) {
            body.light(computePackedLight());
            body.setChanged();
        }
        for (Strand s : ropes) {
            light(s.rope, s.span);
            s.rope.setChanged();
        }
    }

    private void deleteRopes() {
        for (Strand s : ropes) s.rope.delete();
        ropes.clear();
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {}

    @Override
    protected void _delete() {
        if (body != null) body.delete();
        deleteRopes();
    }
}

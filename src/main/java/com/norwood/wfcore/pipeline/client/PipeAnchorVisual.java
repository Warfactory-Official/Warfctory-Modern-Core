package com.norwood.wfcore.pipeline.client;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pipeline.PipeAnchorBlock;
import com.norwood.wfcore.pipeline.PipeAnchorBlockEntity;
import com.wf.gemrender.asset.GemRenderModels;
import com.wf.gemrender.asset.ModelCache;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfAnimation;
import com.wf.gemrender.render.GemRenderInstance;
import com.wf.gemrender.render.GemRenderInstanceTypes;
import com.wf.gemrender.render.PoseCache;
import com.wf.gemrender.render.PoseLod;
import com.wf.gemrender.rig.RigBuilder;
import com.wf.gemrender.rig.RigGeometry;
import com.wf.gemrender.rig.WavefrontObj;
import com.wf.gemrender.rope.GemRenderRopeTypes;
import com.wf.gemrender.rope.RopeInstance;
import com.wf.gemrender.rope.RopeModels;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.SimpleDynamicVisual;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** NTM anchor body; spans = straight ropes in GT pipe side textures, drawn by the owner end. */
final class PipeAnchorVisual extends AbstractBlockEntityVisual<PipeAnchorBlockEntity> implements SimpleDynamicVisual {

    private static final int SHUT_ARGB = 0xFFFF7060;
    private static ModelCache.Handle<GemRenderGltfModel> handle;

    private final Matrix4f pose = new Matrix4f();
    private final List<RopeInstance> pipes = new ArrayList<>();
    private final List<BlockPos> ends = new ArrayList<>();
    private GemRenderGltfModel model;
    private GemRenderInstance body;

    PipeAnchorVisual(VisualizationContext ctx, PipeAnchorBlockEntity be, float partialTick) {
        super(ctx, be, partialTick);
        Direction f = blockState.getValue(PipeAnchorBlock.FACING);
        pose.translation(visualPos.getX() + 0.5f, visualPos.getY() + 0.5f, visualPos.getZ() + 0.5f)
                .rotate(new Quaternionf().rotationTo(0, 1, 0, f.getStepX(), f.getStepY(), f.getStepZ()))
                .translate(0, -0.5f, 0);
        buildPipes();
    }

    static synchronized void declare() {
        if (handle == null) handle = GemRenderModels.built(WFCore.id("rig/pipeline/pipe_anchor"), id -> build());
    }

    private static GemRenderGltfModel build() throws Exception {
        Map<String, RigGeometry> groups = WavefrontObj.load(WFCore.id("models/pipeline/pipe_anchor.obj"));
        RigBuilder rig = new RigBuilder("pipeline/pipe_anchor");
        int root = rig.bone("root", RigBuilder.ROOT, 0, 0, 0);
        rig.table();
        rig.attach(root, groups, "Anchor");
        return rig.build(SimpleMaterial.builder().texture(WFCore.id("textures/pipeline/pipe_anchor.png"))
                .mipmap(false).build(), Map.of());
    }

    @Override
    public void beginFrame(Context ctx) {
        GemRenderGltfModel m = handle.get();
        if (m == null) return;
        if (body == null || model != m) {
            if (body != null) body.delete();
            model = m;
            body = instancerProvider().instancer(GemRenderInstanceTypes.SKINNED, m.model()).createInstance();
            body.pose.set(pose);
            body.light(computePackedLight());
            tint();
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

    private void tint() {
        body.colorArgb(blockEntity.getBlockState().getValue(PipeAnchorBlock.SHUT) ? SHUT_ARGB : 0xFFFFFFFF);
        body.setChanged();
    }

    @Override
    public void update(float partialTick) {
        if (body != null) tint();
        deletePipes();
        buildPipes();
    }

    private void buildPipes() {
        FluidPipeBlock pipe = blockEntity.pipe();
        if (pipe == null) return;
        ResourceLocation texture = texture(pipe);
        int argb = 0xFF000000 | pipe.material.getMaterialRGB();
        float radius = pipe.pipeType.getThickness() / 2f;
        for (BlockPos other : blockEntity.ownedSpanEnds()) {
            float dx = other.getX() - pos.getX(), dy = other.getY() - pos.getY(), dz = other.getZ() - pos.getZ();
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            RopeInstance rope = instancerProvider()
                    .instancer(GemRenderRopeTypes.ROPE, RopeModels.solid(texture, 2, 12)).createInstance();
            float cx = visualPos.getX() + 0.5f, cy = visualPos.getY() + 0.5f, cz = visualPos.getZ() + 0.5f;
            rope.between(cx, cy, cz, cx + dx, cy + dy, cz + dz)
                    .sag(0)
                    .radius(radius)
                    .tiling(Math.max(1, Math.round(length / (radius * 2 * Mth.PI))))
                    .colorArgb(argb);
            light(rope, other);
            rope.refresh().setChanged();
            pipes.add(rope);
            ends.add(other);
        }
    }

    private static ResourceLocation texture(FluidPipeBlock pipe) {
        int channels = pipe.pipeType.channels;
        String side = channels == 9 ? "pipe_non_side" : channels == 4 ? "pipe_quad_side"
                : pipe.material.hasProperty(PropertyKey.WOOD) ? "pipe_side_wood" : "pipe_side";
        return ResourceLocation.fromNamespaceAndPath("gtceu", "textures/block/pipe/" + side + ".png");
    }

    private void light(RopeInstance rope, BlockPos other) {
        rope.light(LevelRenderer.getLightColor(level, pos));
        rope.lightB(LevelRenderer.getLightColor(level, other));
    }

    @Override
    public void updateLight(float partialTick) {
        if (body != null) {
            body.light(computePackedLight());
            body.setChanged();
        }
        for (int i = 0; i < pipes.size(); i++) {
            light(pipes.get(i), ends.get(i));
            pipes.get(i).setChanged();
        }
    }

    private void deletePipes() {
        for (RopeInstance r : pipes) r.delete();
        pipes.clear();
        ends.clear();
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {}

    @Override
    protected void _delete() {
        if (body != null) body.delete();
        deletePipes();
    }
}

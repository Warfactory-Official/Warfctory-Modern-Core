package com.norwood.wfcore.pipeline.client;

import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.pipelike.fluidpipe.FluidPipeType;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import com.norwood.wfcore.pipeline.PipeAnchorBlock;
import com.norwood.wfcore.pipeline.PipeAnchorBlockEntity;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Body = GT huge steel pipe flange, {@link PipeAnchorBlock#DEPTH} off back face; SHUT => GT shutter over the opening. */
final class PipeAnchorVisual extends AbstractBlockEntityVisual<PipeAnchorBlockEntity> {

    static final FluidPipeType BODY = FluidPipeType.HUGE;

    private final Matrix4f pose = new Matrix4f();
    private final List<TransformedInstance> body = new ArrayList<>();
    @Nullable
    private TransformedInstance shutter;

    PipeAnchorVisual(VisualizationContext ctx, PipeAnchorBlockEntity be, float partialTick) {
        super(ctx, be, partialTick);
        Direction f = blockState.getValue(PipeAnchorBlock.FACING);
        float t = BODY.getThickness(), len = PipeAnchorBlock.DEPTH;
        pose.translation(visualPos.getX() + 0.5f, visualPos.getY() + 0.5f, visualPos.getZ() + 0.5f)
                .rotate(new Quaternionf().rotationTo(0, 0, 1, f.getStepX(), f.getStepY(), f.getStepZ()))
                .translate(0, 0, -0.5f);
        TransformedInstance side = instancerProvider().instancer(InstanceTypes.TRANSFORMED,
                PipeBeamModels.side(BODY, false)).createInstance();
        side.setTransform(new Matrix4f(pose).scale(t, t, len));
        TransformedInstance cap = instancerProvider().instancer(InstanceTypes.TRANSFORMED,
                PipeBeamModels.cap(BODY, false)).createInstance();
        cap.setTransform(new Matrix4f(pose).translate(0, 0, len).rotateY(Mth.PI).scale(t, t, 1));
        body.add(side);
        body.add(cap);
        for (TransformedInstance i : body) i.colorArgb(GTMaterials.Steel.getMaterialARGB());
        lightBody();
        shutter();
    }

    private void shutter() {
        boolean shut = blockEntity.getBlockState().getValue(PipeAnchorBlock.SHUT);
        if (shut == (shutter != null)) return;
        if (!shut) {
            shutter.delete();
            shutter = null;
            return;
        }
        float t = BODY.getThickness();
        shutter = instancerProvider().instancer(InstanceTypes.TRANSFORMED, PipeBeamModels.restrictorCap(t))
                .createInstance();
        shutter.setTransform(new Matrix4f(pose).translate(0, 0, PipeAnchorBlock.DEPTH + PipeBeamModels.RESTRICTOR_INFLATE)
                .rotateY(Mth.PI).scale(t, t, 1));
        shutter.light(computePackedLight());
        shutter.setChanged();
    }

    private void lightBody() {
        int light = computePackedLight();
        for (TransformedInstance i : body) {
            i.light(light);
            i.setChanged();
        }
        if (shutter != null) {
            shutter.light(light);
            shutter.setChanged();
        }
    }

    @Override
    public void update(float partialTick) {
        shutter();
    }

    @Override
    public void updateLight(float partialTick) {
        lightBody();
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {}

    @Override
    protected void _delete() {
        for (TransformedInstance i : body) i.delete();
        if (shutter != null) shutter.delete();
    }
}

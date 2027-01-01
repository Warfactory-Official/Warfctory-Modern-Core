package com.norwood.wfcore.client.render.assembly;

import net.minecraft.resources.ResourceLocation;

import com.wf.combinedassault.render.gem.shard.ShardCloud;
import com.wf.combinedassault.render.gem.shard.ShardCut;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.GltfPose;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.texture.VariantUv;
import com.wf.wflib.missile.api.client.MissileRigs;
import com.wf.wflib.view.api.client.Rig;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * A missile's airframe in plates, wings folded. Render thread. CA present only.
 *
 * <p>TODO prototype: no arms, seams, primer, sound; the cutter is CombinedAssault's.
 */
final class MissileBuild {

    /** {@link MissileRigs}' root bone; rotors and wings hang on it. */
    static final String BODY = "body";
    private static final int REVERSE = 0xFF8C8C8C;

    /** What a cut comes to; {@code middle}: of its bounds; {@code length}: tail to nose. */
    record Cut(ShardCut shards, MissilePlan plan, Vector3f middle, float length) {}

    private final ResourceLocation airframe;
    private @Nullable CompletableFuture<Cut> cutting;
    private @Nullable Cut cut;
    private @Nullable ShardCloud cloud;

    MissileBuild(ResourceLocation airframe) {
        this.airframe = airframe;
    }

    /** Advances loading; true once {@link #draw} works. */
    boolean ready(Executor background) {
        if (cloud != null) {
            return true;
        }
        if (cutting == null) {
            Rig rig = MissileRigs.missile(airframe);
            if (rig != null) {
                cutting = CompletableFuture.supplyAsync(() -> cut(rig.model(), folded(rig)), background);
            }
            return false;
        }
        if (!cutting.isDone()) {
            return false;
        }
        cut = cutting.join();
        if (cut == null || !ShardCloud.ready(cut.shards)) {
            return false;
        }
        cloud = new ShardCloud(cut.shards);
        return true;
    }

    private static Matrix4f[] folded(Rig rig) {
        GemRenderGltfModel model = rig.model();
        Matrix4f[] pose = model.restPalette();
        if (rig.stow() != null) {
            GltfPose.evaluate(model.layout(), rig.stow().clip(), rig.stow().timeAt(0), pose);
        }
        return pose;
    }

    /** Any thread. */
    static @Nullable Cut cut(GemRenderGltfModel model, Matrix4f[] pose) {
        int body = model.layout().nodeTable().slotOfName(BODY);
        int[] whole = new int[pose.length];
        Arrays.setAll(whole, joint -> joint == body ? 0 : joint + 1);
        ShardCut shards = ShardCut.parts(model, pose, model.restPalette(), whole, REVERSE);
        if (shards == null) {
            return null;
        }
        Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE);
        for (Vector3f[] skin : shards.touch.points) {
            for (Vector3f p : skin) {
                lo.min(p);
                hi.max(p);
            }
        }
        Vector3f middle = lo.add(hi, new Vector3f()).div(2);
        boolean[] fitted = new boolean[shards.shards.length];
        for (int i = 0; i < fitted.length; i++) {
            fitted[i] = shards.joints[i] != body;
        }
        MissilePlan plan = new MissilePlan(Arrays.stream(shards.shards).map(ShardCut.Shard::centre).toArray(Vector3f[]::new),
                fitted, middle, MissilePlan.CLEAR - (hi.x - lo.x) / 2);
        return new Cut(shards, plan, middle, hi.y - lo.y);
    }

    /** @param at airframe about its middle -> pass space */
    void draw(float progress, Matrix4f at, int light) {
        if (cloud != null) {
            cloud.draw((i, out) -> cut.plan.place(i, cut.shards.shards[i].centre(), progress, out),
                    new Matrix4f(at).translate(-cut.middle.x, -cut.middle.y, -cut.middle.z), light, VariantUv.NONE, Paint.NONE);
        }
    }

    void release() {
        if (cut != null) {
            ShardCloud.release(cut.shards);
        }
        cut = null;
        cloud = null;
        cutting = null;
    }
}

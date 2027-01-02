package com.norwood.wfcore.client.render.assembly;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.norwood.wfcore.common.machine.MissileBuildingStructure;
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
 * <p>TODO prototype: no seams, primer, sound; the cutter is CombinedAssault's.
 */
final class MissileBuild {

    /** {@link MissileRigs}' root bone; rotors and wings hang on it. */
    static final String BODY = "body";
    private static final int REVERSE = 0xFF8C8C8C;

    /** Half an airframe's width from which on it lies clear of the walkway instead of in the middle. */
    private static final float WINGED = 2.4F;
    /** Its axis above the hall's bottom. */
    static final float HEIGHT = 3;
    /** Half the crane's magnet. */
    private static final float MAGNET = 0.3F;

    /**
     * What a cut comes to; {@code lying}: model -> hall coordinates, nose down the hall, -z up; {@code top}: of the skin over its
     * middle, hall coordinates.
     */
    record Cut(ShardCut shards, MissilePlan plan, Matrix4f lying, Vector3f top) {}

    private final ResourceLocation airframe;
    private final int ticks;
    private @Nullable CompletableFuture<Cut> cutting;
    private @Nullable Cut cut;
    private @Nullable ShardCloud cloud;

    /** @param ticks the build takes */
    MissileBuild(ResourceLocation airframe, int ticks) {
        this.airframe = airframe;
        this.ticks = ticks;
    }

    /** Advances loading; true once {@link #draw} works. */
    boolean ready(Executor background) {
        if (cloud != null) {
            return true;
        }
        if (cutting == null) {
            Rig rig = MissileRigs.missile(airframe);
            if (rig != null) {
                cutting = CompletableFuture.supplyAsync(() -> cut(rig.model(), folded(rig), ticks), background);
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
    static @Nullable Cut cut(GemRenderGltfModel model, Matrix4f[] pose, int ticks) {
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
        float half = (hi.x - lo.x) / 2;
        Vector3f axis = new Vector3f(half > WINGED ? MissilePlan.MID - 0.5F : MissilePlan.MID, HEIGHT, MissileBuildingStructure.LENGTH / 2F);
        Matrix4f lying = new Matrix4f().translation(axis).rotateX(Mth.HALF_PI).translate(-middle.x, -middle.y, -middle.z);
        int n = shards.shards.length;
        boolean[] fitted = new boolean[n];
        Vector3f[][] skin = new Vector3f[n][];
        for (int i = 0; i < n; i++) {
            fitted[i] = shards.joints[i] != body;
            skin[i] = Arrays.stream(shards.touch.points[i]).map(p -> lying.transformPosition(new Vector3f(p))).toArray(Vector3f[]::new);
        }
        // May be under the axis: that is the middle of body and fins. Wider where the plates there are large and have no point under the magnet.
        Vector3f top = new Vector3f(axis.x, 0, axis.z);
        for (float reach = MAGNET; top.y == 0; reach += 0.1F) {
            if (reach > HEIGHT) {
                top.y = HEIGHT;
            }
            for (Vector3f[] part : skin) {
                for (Vector3f p : part) {
                    if (Math.abs(p.x - axis.x) < MAGNET && Math.abs(p.z - axis.z) < reach && p.y > axis.y - HEIGHT / 4) {
                        top.y = Math.max(top.y, p.y);
                    }
                }
            }
        }
        return new Cut(shards, new MissilePlan(skin, fitted, axis, half, ticks), lying, top);
    }

    /** Null = not {@link #ready} yet. */
    @Nullable MissilePlan plan() {
        return cloud == null ? null : cut.plan;
    }

    /** Where the magnet holds it; null = not {@link #ready} yet. */
    @Nullable Vector3f top() {
        return cloud == null ? null : cut.top;
    }

    /** @param hall hall coordinates -> pass space */
    void draw(float progress, Matrix4f hall, int light) {
        if (cloud != null) {
            cloud.draw((i, out) -> cut.plan.place(i, progress, out).mul(cut.lying).translate(cut.shards.shards[i].centre()), hall, light,
                    VariantUv.NONE, Paint.NONE);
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

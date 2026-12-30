package com.norwood.wfcore.power.solaris.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.solaris.MirrorBlock;
import com.norwood.wfcore.power.solaris.MirrorBlockEntity;
import com.norwood.wfcore.power.solaris.SolarisMachine;
import com.norwood.wfcore.power.solaris.Sun;
import org.joml.Matrix4f;

/** Halfway between sun and tower; lies flat without either. */
class MirrorRenderer implements BlockEntityRenderer<MirrorBlockEntity> {

    private static final int WHITE = 0xFFFFFFFF;
    private static final Vec3 FLAT = new Vec3(0.02, 1, 0).normalize();
    private static final double TURN_PER_TICK = 0.03;
    private static final float PIVOT = 0.92F, OVER_PIVOT = 0.07F;

    MirrorRenderer(BlockEntityRendererProvider.Context context) {}

    private static Vec3 wanted(MirrorBlockEntity mirror, float partialTick) {
        Level level = mirror.getLevel();
        Vec3 sun = Sun.direction(level.getSunAngle(partialTick));
        if (sun.y <= 0 || mirror.target() == null || !(level.getBlockEntity(mirror.target()) instanceof SolarisMachine tower) || !tower.isFormed()) return FLAT;
        Vec3 eye = mirror.getBlockPos().getBottomCenter().add(0, MirrorBlock.GLASS, 0);
        return tower.target(eye).subtract(eye).normalize().add(sun).normalize();
    }

    @Override
    public void render(MirrorBlockEntity mirror, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = SolarisClient.KIT.parts();
        if (kit == null) return;
        double time = mirror.getLevel().getGameTime() + partialTick;
        Vec3 goal = wanted(mirror, partialTick);
        if (mirror.facing == null) mirror.facing = goal;
        else {
            double gap = goal.distanceTo(mirror.facing), step = Mth.clamp(time - mirror.turned, 0, 20) * TURN_PER_TICK;
            mirror.facing = gap <= step ? goal : mirror.facing.lerp(goal, step / gap).normalize();
        }
        mirror.turned = time;
        Vec3 n = mirror.facing;
        Matrix4f foot = new Matrix4f(pose.last().pose()).translate(0.5F, 0, 0.5F);
        kit.draw(kit.part("post"), foot, light, WHITE);
        foot.rotateY((float) Math.atan2(n.x, n.z));
        kit.draw(kit.part("yoke"), foot, light, WHITE);
        kit.draw(kit.part("mirror"), foot.translate(0, PIVOT, 0).rotateX((float) Math.acos(Mth.clamp(n.y, -1, 1))).translate(0, OVER_PIVOT, 0), light, WHITE);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(MirrorBlockEntity mirror) {
        return new AABB(mirror.getBlockPos()).inflate(1);
    }
}

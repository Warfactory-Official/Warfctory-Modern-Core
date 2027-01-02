package com.norwood.wfcore.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.client.render.assembly.SiloCrane;
import com.norwood.wfcore.common.machine.MissileLauncherMachine;
import com.norwood.wfcore.common.machine.SiloLift;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.wf.wflib.fx.api.FlywheelEffectManager;
import com.wf.wflib.missile.api.client.MissileItemRenderer;
import com.wf.wflib.missile.api.client.ModModels;
import com.wf.wflib.missile.api.MissileItem;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * The missile on the silo's launch pad at its true size and, with CombinedAssault, the crane on the rim that lowers it in
 * ({@link SiloCrane}). On fire the model streaks up from the pad to the spawn height over
 * {@link MissileLauncherMachine#ANIM_TICKS} ticks, then hides while the real entity flies and the silo reloads. Only while formed.
 */
public class MissileLauncherRenderer implements BlockEntityRenderer<MissileLauncherMachine> {

    /** Height of a missile without a model of its own, in blocks (the item renderer fits it to 1 block). */
    private static final float MISSILE_HEIGHT = 6.0f;

    public MissileLauncherRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(MissileLauncherMachine machine, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int light, int overlay) {
        Level level = machine.getLevel();
        if (level == null || !machine.isFormed()) {
            return;
        }
        BlockPos pad = machine.launchPadPos(), ctrl = machine.getBlockPos();
        // Light at the controller is that inside a casing; over the rim it is the sky's.
        int packedLight = LevelRenderer.getLightColor(level, pad.above((int) SiloLift.RIM + 1));

        pose.pushPose();
        pose.translate(pad.getX() - ctrl.getX() + 0.5, pad.getY() - ctrl.getY(), pad.getZ() - ctrl.getZ() + 0.5);
        Matrix4f hanging = null;
        if (VehicleGate.isLoaded()) {
            SiloCrane crane = SiloCrane.of(machine);
            crane.draw(machine, new Matrix4f(pose.last().pose()), partialTick, packedLight);
            hanging = crane.hanging(partialTick);
        }
        missile(machine, level, pad, hanging, partialTick, pose, buffer, packedLight, overlay);
        pose.popPose();
    }

    private static void missile(MissileLauncherMachine machine, Level level, BlockPos pad, @Nullable Matrix4f hanging, float partialTick,
                                PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        int cd = machine.getCooldown();
        ItemStack stack;
        float up = 0; // tail over the pad's top
        if (cd > 0) {
            float elapsed = (MissileLauncherMachine.LAUNCH_COOLDOWN - cd) + partialTick; // ticks since fire
            if (elapsed > MissileLauncherMachine.ANIM_TICKS) {
                return; // missile has left the silo; pad is empty until reload finishes
            }
            hanging = null;
            stack = machine.getLaunchedStack();
            up = Mth.clamp(elapsed / MissileLauncherMachine.ANIM_TICKS, 0f, 1f) *
                    (MissileLauncherMachine.MUZZLE_HEIGHT - MissileLauncherMachine.BASE_LIFT);
            // Rocket exhaust from the tail as it climbs: WFLib' real Flywheel trail when the backend
            // is on (kicked off here, then tick-driven by MissileLaunchTrail), else vanilla particles.
            if (FlywheelEffectManager.isAvailable(level)) {
                MissileLaunchTrail.ensure(machine);
            } else {
                emitExhaust(level, pad.getX() + 0.5, pad.getY() + MissileLauncherMachine.BASE_LIFT + up, pad.getZ() + 0.5);
            }
        } else if (machine.loadingTick() >= 0) {
            if (machine.loadingTick() < SiloLift.TAKE || machine.loadingBack()) {
                return; // still the transporter's
            }
            stack = machine.getLoadingStack();
        } else {
            // At rest: the one in the silo, else the one selected from the linked factories.
            stack = machine.getDisplayStack();
        }
        if (!(stack.getItem() instanceof MissileItem item)) {
            return;
        }
        if (!ModModels.baked(item.modelId())) {
            if (hanging == null) {
                pose.pushPose();
                pose.translate(0, SiloLift.PAD + up, 0);
                pose.scale(MISSILE_HEIGHT, MISSILE_HEIGHT, MISSILE_HEIGHT);
                // MissileItemRenderer centres the model at (0.5, 0, 0.5) of its unit cube.
                pose.translate(-0.5, 0.0, -0.5);
                MissileItemRenderer.instance().renderByItem(stack, ItemDisplayContext.FIXED, pose, buffer, light, overlay);
                pose.popPose();
            }
            return;
        }
        ModModels.RenderModel model = ModModels.render(item.modelId());
        Matrix4f at = hanging != null ? hanging : SiloLift.standing((float) model.length(), machine.craneHome(), up);
        pose.pushPose();
        pose.mulPose(at);
        // Models stand on their tail, nose +y.
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-model.center().x, -model.center().y, -model.center().z);
        Minecraft.getInstance().getItemRenderer().renderModelLists(model.baked(), stack, light, OverlayTexture.NO_OVERLAY, pose,
                buffer.getBuffer(Sheets.cutoutBlockSheet()));
        pose.popPose();
    }

    /**
     * Emits rocket exhaust — a hot flame core + smoke plume — streaming down from the tail (the model's
     * base). Uses vanilla FLAME/LARGE_SMOKE rather than WFLib' {@code rocket_flame}: that trail
     * particle lives ~300 ticks (fine for a fast missile that leaves it far behind, but it piles up and
     * lingers on a near-stationary silo launch). Called per render frame during the rise, so keep the
     * per-call count low — it still reads as a continuous plume at any framerate.
     */
    private static void emitExhaust(Level level, double x, double y, double z) {
        var rng = level.random;
        for (int i = 0; i < 2; i++) {
            double sx = x + (rng.nextDouble() - 0.5) * 0.5;
            double sz = z + (rng.nextDouble() - 0.5) * 0.5;
            // Downward + slight outward spray from the nozzle.
            level.addParticle(ParticleTypes.FLAME, sx, y - 0.2, sz,
                    (rng.nextDouble() - 0.5) * 0.03, -0.25 - rng.nextDouble() * 0.15, (rng.nextDouble() - 0.5) * 0.03);
        }
        level.addParticle(ParticleTypes.LARGE_SMOKE, x + (rng.nextDouble() - 0.5) * 0.6, y - 0.6,
                z + (rng.nextDouble() - 0.5) * 0.6, 0.0, -0.1, 0.0);
    }

    /** Keep rendering even when the controller block itself is off-screen (the missile towers above it). */
    @Override
    public boolean shouldRenderOffScreen(MissileLauncherMachine be) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(MissileLauncherMachine machine) {
        return machine.getRenderBounds();
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}

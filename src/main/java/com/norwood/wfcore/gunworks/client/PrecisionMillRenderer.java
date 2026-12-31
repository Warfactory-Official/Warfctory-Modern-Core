package com.norwood.wfcore.gunworks.client;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.gunworks.PrecisionCycle;
import com.norwood.wfcore.gunworks.PrecisionMillMachine;
import com.norwood.wfcore.gunworks.Toolpath;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public class PrecisionMillRenderer extends GunworksRenderer<PrecisionMillMachine> {

    private static final MonitorDisplay<PrecisionMillMachine> DISPLAY = MillDisplay.of("precision_mill", PrecisionMillMachine.class);
    private static final Vector3f PIVOT = new Vector3f(0, 2.05F, 1.5F);
    private static final float[] COLUMNS = { -0.72F, -0.24F, 0.24F, 0.72F };
    private static final Workpiece.Blank BLANK = new Workpiece.Blank(0.107F, 0.065F, 0.055F, 0.045F, 96);
    private static final int LAMPS = 12;
    private static final float ROW = 0.2F, CUTTER = 0.014F, CLEAR = 0.32F, HEAD_Y = 3.15F, SLIDE = 2.4F, TURN = 1.7F;

    public PrecisionMillRenderer(BlockEntityRendererProvider.Context context) {
        super("precision_mill", DISPLAY, PrecisionMillMachine.MONITOR_SIDE,
                PrecisionMillMachine.MONITOR_UP, PrecisionMillMachine.MONITOR_BACK, 6, 6);
    }

    @Override
    int light(PrecisionMillMachine mill, int found) {
        return mill.isRunning() ? LightTexture.pack(Math.max(LAMPS, LightTexture.block(found)), LightTexture.sky(found)) : found;
    }

    /** Foot of a piece on the cradle. */
    private static Vector3f piece(int index) {
        return new Vector3f(COLUMNS[index % COLUMNS.length], 0, index < COLUMNS.length ? -ROW : ROW);
    }

    private static Vector3f over(int index, Workpiece work, float cut, float tilt) {
        Toolpath path = PrecisionCycle.PATH;
        return piece(index).add(path.along(cut) * BLANK.x(), work.tip(path, cut, CUTTER), path.across(cut) * BLANK.z()).rotateX(tilt).add(PIVOT);
    }

    private static Vector3f tip(Workpiece work, float job) {
        int piece = PrecisionCycle.piece(job);
        float tilt = PrecisionCycle.tilt(job);
        Vector3f at = over(piece, work, PrecisionCycle.cut(piece, job), tilt);
        Vector3f from = piece == 0 ? new Vector3f(at) : over(piece - 1, work, 1, tilt);
        return from.lerp(at, PrecisionCycle.arrival(job)).add(0, CLEAR * PrecisionCycle.lift(job), 0);
    }

    /** Tip of the cutter while it cuts. */
    public static Vec3 tip(PrecisionMillMachine mill, float job) {
        Vector3f at = tip(Workpiece.of(mill.getMaking(), BLANK), job).rotateY((180 - mill.getFrontFacing().toYRot()) * Mth.DEG_TO_RAD);
        return Vec3.atBottomCenterOf(mill.getBlockPos()).add(at.x, at.y, at.z);
    }

    @Override
    boolean pose(PrecisionMillMachine mill, float partialTick, String node, Matrix4f at) {
        float job = mill.getJob(partialTick);
        boolean loaded = mill.isRunning() || job > 0;
        Vector3f tip = tip(Workpiece.of(mill.getMaking(), BLANK), job);
        switch (node) {
            case "door" -> at.translate(-SLIDE * (loaded ? PrecisionCycle.door(job) : 1), 0, 0);
            case "cradle" -> at.rotateX(loaded ? PrecisionCycle.tilt(job) : 0);
            case "wheel" -> at.rotateZ(Mth.TWO_PI * PrecisionCycle.tools(job));
            case "head" -> at.translate(tip.x, HEAD_Y, tip.z);
            case "quill" -> at.translate(tip);
            case "cutter" -> at.translate(tip).rotateY(-TURN * mill.getTurned(partialTick));
            case "jet" -> {
                at.translate(tip);
                return mill.isRunning() && PrecisionCycle.isCutting(job);
            }
            case "lit", "green" -> {
                return mill.isRunning();
            }
            case "amber" -> {
                return !mill.isRunning() && mill.getWear() >= 0;
            }
            case "red" -> {
                return mill.getWear() < 0;
            }
            default -> {}
        }
        return true;
    }

    @Override
    void more(PrecisionMillMachine mill, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float job = mill.getJob(partialTick);
        if (mill.isRunning() || job > 0) {
            Workpiece work = Workpiece.of(mill.getMaking(), BLANK);
            Matrix4f cradle = new Matrix4f(pose.last().pose()).translate(PIVOT).rotateX(PrecisionCycle.tilt(job));
            for (int i = 0; i < PrecisionCycle.PIECES; i++) {
                work.draw(PrecisionCycle.PATH, PrecisionCycle.cut(i, job), new Matrix4f(cradle).translate(piece(i)), light);
            }
        }
    }
}

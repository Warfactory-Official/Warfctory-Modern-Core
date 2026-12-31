package com.norwood.wfcore.gunworks.client;

import java.util.List;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.gunworks.GunTableMachine;
import com.norwood.wfcore.screen.client.Panel;
import com.wf.wflib.carry.api.client.CarryLook;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Guns true size: pulled apart at the first station, whole after the last, then onto the wall. */
public class GunTableRenderer extends GunworksRenderer<GunTableMachine> {

    private static final MonitorDisplay<GunTableMachine> DISPLAY = new MonitorDisplay<>("gun_table", GunTableMachine.class, GunTableRenderer::paint);
    private static final ResourceLocation APART = ResourceLocation.fromNamespaceAndPath("mineassault", "apart");
    private static final float[] STATIONS = { 2.2F, 0.3F, -1.6F }, OPEN = { 0.35F, 0.22F, 0.1F, 0 };
    /** Fists lie 3 cm above the underside, forks end 6 cm below the line of the guns. */
    private static final float DEEP = 0.03F;
    private static final float STEP = 1.9F, LANE = 0.15F, GUN_Y = 1.5F, SUNK = 0.5F;
    private static final float RISEN = 0.08F, HELD = 0.18F, LEFT = 0.82F, MOVES = 0.86F, LONGEST = 0.55F;
    private static final float WALL_X = -1.6F, WALL_STEP = 1.08F, WALL_Y = 1.98F, WALL_ROW = 0.42F, WALL_Z = 1.37F;
    private static final int WALL_COLUMNS = 5;
    private static final float ARM_SIDE = 0.62F, ARM_Y = 1.04F, ARM_Z = 0.98F, UPPER = 0.5F, FORE = 0.46F, HAND = 0.2F, SHOULDER = 0.2F;
    private static final Vector3f RESTING = new Vector3f(0, 1.72F, 0.62F);

    public GunTableRenderer(BlockEntityRendererProvider.Context context) {
        super("gun_table", DISPLAY, GunTableMachine.MONITOR_SIDE,
                GunTableMachine.MONITOR_UP, GunTableMachine.MONITOR_BACK, 5, 4);
    }

    private static float clock(GunTableMachine table, float partialTick) {
        return table.getLine().getClock(table, partialTick);
    }

    private static float open(int station, float clock) {
        return Mth.lerp(ease(clock, HELD, GunTableMachine.CLOSED), OPEN[station], OPEN[station + 1]);
    }

    /** Of the i-th newest gun on the wall; -1 = still at the last station. */
    private static Vector3f slot(int index) {
        if (index < 0) {
            return new Vector3f(STATIONS[2], GUN_Y, LANE);
        }
        int row = index / WALL_COLUMNS, column = index % WALL_COLUMNS;
        return new Vector3f(WALL_X + WALL_STEP * (row % 2 == 0 ? column : WALL_COLUMNS - 1 - column), WALL_Y + WALL_ROW * row, WALL_Z);
    }

    private static Vector3f place(int station, float clock) {
        float moved = ease(clock, MOVES, 1);
        return station == GunTableMachine.STATIONS - 1 ? slot(-1).lerp(slot(0), moved).add(0, 0.2F * Mth.sin(Mth.PI * moved), 0) :
                new Vector3f(STATIONS[station] - STEP * moved, station == 0 ? GUN_Y - SUNK * (1 - ease(clock, 0, RISEN)) : GUN_Y, LANE);
    }

    @Nullable
    private static CarryLook.Load look(ItemStack stack) {
        if (!stack.isEmpty()) {
            for (CarryLook look : CarryLook.LOOKS.values()) {
                CarryLook.Load load = look.load(stack);
                if (load != null) {
                    return load;
                }
            }
        }
        return null;
    }

    @Override
    boolean pose(GunTableMachine table, float partialTick, String node, Matrix4f at) {
        float clock = clock(table, partialTick);
        if (node.startsWith("pallet")) {
            int station = node.charAt(6) - '0';
            float moved = ease(clock, MOVES, 1);
            boolean last = station == GunTableMachine.STATIONS - 1;
            at.translate(STATIONS[station] - (last ? 0 : STEP * moved),
                    -SUNK * (last ? moved : station == 0 ? 1 - ease(clock, 0, RISEN) : 0), 0);
        } else if (node.startsWith("arm")) {
            arm(table, clock, node.charAt(3) - '0', node.substring(5), at);
        } else if (node.equals("lit")) {
            return table.isRunning();
        }
        return true;
    }

    private static void arm(GunTableMachine table, float clock, int index, String part, Matrix4f at) {
        int station = index / 2, side = index % 2 == 0 ? 1 : -1;
        boolean last = station == GunTableMachine.STATIONS - 1;
        Vector3f base = new Vector3f(STATIONS[station] + side * ARM_SIDE, ARM_Y, ARM_Z);
        Vector3f tip = new Vector3f(RESTING).add(base.x, 0, 0);
        CarryLook.Load load = look(table.getLine().at(station));
        if (load != null) {
            float half = Math.min(LONGEST, Math.abs(load.front().z() - load.rear().z()) / 2) * (1 + open(station, clock));
            Vector3f hold = place(station, clock).add(side * half, 0.02F, 0);
            float held = ease(clock, GunTableMachine.REACH, HELD) * (last ? 1 - ease(clock, 0.97F, 1) : 1 - ease(clock, GunTableMachine.LETS_GO, LEFT));
            tip.lerp(hold, held).add(0, 0.12F * Mth.sin(Mth.PI * held), 0);
        }
        float x = tip.x - base.x, z = tip.z - base.z, reach = Mth.sqrt(x * x + z * z), rise = tip.y + HAND - base.y - SHOULDER;
        float far = Math.min(Mth.sqrt(reach * reach + rise * rise), UPPER + FORE - 0.002F), up = (float) Mth.atan2(rise, reach);
        float shoulder = up + (float) Math.acos(Math.clamp((UPPER * UPPER + far * far - FORE * FORE) / (2 * UPPER * far), -1, 1));
        float elbowY = SHOULDER + UPPER * Mth.sin(shoulder), elbowZ = UPPER * Mth.cos(shoulder);
        float wristY = SHOULDER + far * Mth.sin(up), wristZ = far * Mth.cos(up);
        at.translation(base).rotateY((float) Mth.atan2(x, z));
        switch (part) {
            case "upper" -> at.translate(0, SHOULDER, 0).rotateX(Mth.HALF_PI - shoulder);
            case "fore" -> at.translate(0, elbowY, elbowZ).rotateX(Mth.HALF_PI - (float) Mth.atan2(wristY - elbowY, wristZ - elbowZ));
            case "hand" -> at.translate(0, wristY - HAND, wristZ);
            default -> {}
        }
    }

    @Override
    void more(GunTableMachine table, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float clock = clock(table, partialTick);
        for (int station = 0; station < GunTableMachine.STATIONS; station++) {
            gun(apart(table.getLine().at(station), open(station, clock)), place(station, clock), pose, buffers, light);
        }
        List<ItemStack> wall = table.getWall();
        float moved = table.getLine().at(GunTableMachine.STATIONS - 1).isEmpty() ? 0 : ease(clock, MOVES, 1);
        for (int i = 0; i < wall.size(); i++) {
            float room = i == GunTableMachine.RACK - 1 ? 0 : moved;
            gun(wall.get(wall.size() - 1 - i), slot(i).lerp(slot(i + 1), room), pose, buffers, light);
        }
    }

    @SuppressWarnings("unchecked")
    private static ItemStack apart(ItemStack gun, float share) {
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(APART);
        if (gun.isEmpty() || share <= 0 || type.isEmpty()) {
            return gun;
        }
        ItemStack open = gun.copy();
        open.set((DataComponentType<Float>) type.get(), share);
        return open;
    }

    /** Muzzle +X, in the forks at {@code at}. */
    private static void gun(ItemStack gun, Vector3f at, PoseStack pose, MultiBufferSource buffers, int light) {
        CarryLook.Load load = look(gun);
        if (load == null) {
            return;
        }
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.translate(-load.front().x(), -DEEP - load.front().y(), -(load.front().z() + load.rear().z()) / 2);
        load.body().draw(pose, buffers, light, false);
        pose.popPose();
    }

    private static void paint(Panel panel, GunTableMachine table) {
        panel.well(4, 15, 120, 84);
        panel.text(8, 19, table.getMaking().isEmpty() ? "--" : table.getMaking().getHoverName().getString(), 14, Panel.CYAN);
        for (int station = 0; station < STATIONS.length; station++) {
            boolean busy = !table.getLine().at(station).isEmpty();
            int y = 33 + station * 22;
            panel.fill(8, y, 18, 18, busy ? Panel.CYAN : Panel.OFF);
            panel.fill(9, y + 1, 16, 16, busy ? table.isRunning() ? Panel.GREEN : Panel.NAVY : Panel.BLACK);
            panel.text(13, y + 5, Integer.toString(station + 1), busy ? Panel.WHITE : Panel.OFF);
            panel.bar(32, y + 4, 84, 10, busy ? clock(table, 0) : 0, Panel.FILL);
        }
        MonitorDisplay.outer(panel, "wfcore.mill.screen.quality", table.getQuality(), MonitorDisplay.POOR, Panel.AMBER);
        MonitorDisplay.state(panel, table.isRunning() ? "wfcore.gun_table.screen.running" : "wfcore.mill.screen.idle", table.isRunning() ? Panel.GREEN : Panel.GREY);
    }
}

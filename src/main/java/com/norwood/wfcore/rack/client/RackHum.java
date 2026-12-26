package com.norwood.wfcore.rack.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.rack.RackMotion;
import com.norwood.wfcore.rack.ServerRackMachine;

/** One hum a row, from the point of it nearest the camera. */
public final class RackHum extends AbstractTickableSoundInstance {

    private static final double RANGE = 14;
    private static final float FADE = 0.02F, QUIET = 0.12F, LOUD = 0.4F;

    private final ServerRackMachine first;

    private RackHum(ServerRackMachine first) {
        super(WFSounds.RACK_RUN.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.first = first;
        looping = true;
        volume = FADE;
        aim();
    }

    /** Unless {@code rack} is not the first of its row, or the row is still or far. */
    public static void start(ServerRackMachine rack) {
        if (speed(rack) > 0) {
            rack.motion.humming = true;
            Minecraft.getInstance().getSoundManager().play(new RackHum(rack));
        }
    }

    private static Vec3 nearest(ServerRackMachine first) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 from = first.getBlockPos().below().getCenter(), along = first.getRow().getLast().getBlockPos().below().getCenter().subtract(from);
        double length = along.lengthSqr();
        return length == 0 ? from : from.add(along.scale(Math.clamp(camera.subtract(from).dot(along) / length, 0, 1)));
    }

    private static float speed(ServerRackMachine first) {
        if (first.isRemoved() || !first.isFormed()) {
            return 0;
        }
        List<ServerRackMachine> row = first.getRow();
        if (row.getFirst() != first ||
                !nearest(first).closerThan(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), RANGE)) {
            return 0;
        }
        float speed = 0;
        for (ServerRackMachine rack : row) {
            speed = Math.max(speed, RackMotion.fanSpeed(rack));
        }
        return speed;
    }

    private void aim() {
        Vec3 at = nearest(first);
        x = at.x;
        y = at.y;
        z = at.z;
    }

    @Override
    public void tick() {
        float speed = speed(first), wanted = speed == 0 ? 0 : QUIET + (LOUD - QUIET) * speed;
        volume += Math.clamp(wanted - volume, -FADE, FADE);
        if (volume <= 0) {
            first.motion.humming = false;
            stop();
            return;
        }
        if (speed > 0) {
            pitch = 0.85F + 0.3F * speed;
            aim();
        }
    }
}

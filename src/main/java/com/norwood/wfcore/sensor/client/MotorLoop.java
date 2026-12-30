package com.norwood.wfcore.sensor.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

/** The sound of a moving part, as loud as it is fast. */
public final class MotorLoop extends AbstractTickableSoundInstance {

    private static final float FADE = 0.05F, SLOWEST = 0.8F;
    private static final List<MotorLoop> LOOPS = new ArrayList<>();

    private final MetaMachine machine;
    private final float loudest, carry;
    private final double reach;
    private final DoubleSupplier speed;

    private MotorLoop(MetaMachine machine, SoundEvent sound, BlockPos at, float loudest, DoubleSupplier speed) {
        super(sound, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.machine = machine;
        this.loudest = Math.min(1, loudest);
        carry = Math.max(1, loudest);
        reach = sound.getRange(loudest) * 2;
        this.speed = speed;
        looping = true;
        volume = FADE;
        pitch = SLOWEST;
        x = at.getX() + 0.5;
        y = at.getY() + 0.5;
        z = at.getZ() + 0.5;
    }

    /**
     * Every client tick.
     *
     * @param up      blocks from the controller
     * @param back    blocks behind the controller
     * @param loudest above 1 carries further, not louder
     * @param speed   0 .. 1
     */
    public static void keep(MetaMachine machine, SoundEvent sound, int up, int back, float loudest, DoubleSupplier speed) {
        keep(machine, sound, machine.getBlockPos().above(up).relative(machine.getFrontFacing().getOpposite(), back), loudest, speed);
    }

    /** Every client tick. */
    public static void keep(MetaMachine machine, SoundEvent sound, BlockPos at, float loudest, DoubleSupplier speed) {
        if (!isWhole(machine) || speed.getAsDouble() <= 0) {
            return;
        }
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        LOOPS.removeIf(loop -> !sounds.isActive(loop));
        for (MotorLoop loop : LOOPS) {
            if (loop.machine == machine && loop.getLocation().equals(sound.getLocation())) {
                return;
            }
        }
        MotorLoop loop = new MotorLoop(machine, sound, at, loudest, speed);
        if (loop.isNear()) {
            LOOPS.add(loop);
            sounds.play(loop);
        }
    }

    private static boolean isWhole(MetaMachine machine) {
        return !machine.isRemoved() && (!(machine instanceof MultiblockControllerMachine multiblock) || multiblock.isFormed());
    }

    private boolean isNear() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().closerThan(new Vec3(x, y, z), reach);
    }

    /** The engine takes the range from the volume a sound starts with, here near 0. */
    @Override
    public WeighedSoundEvents resolve(SoundManager sounds) {
        WeighedSoundEvents events = super.resolve(sounds);
        sound = new Sound(sound.getLocation(), sound.getVolume(), sound.getPitch(), sound.getWeight(), sound.getType(),
                sound.shouldStream(), sound.shouldPreload(), Math.round(sound.getAttenuationDistance() * carry));
        return events;
    }

    @Override
    public void tick() {
        float now = !isWhole(machine) || !isNear() ? 0 : (float) speed.getAsDouble();
        volume += Math.clamp(loudest * now - volume, -FADE, FADE);
        pitch = SLOWEST + (1 - SLOWEST) * now;
        if (volume <= 0) {
            stop();
        }
    }
}

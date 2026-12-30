package com.norwood.wfcore.power.steam_turbine.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.power.client.Vapour;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineMachine;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineSize;
import com.wf.wflib.fx.api.FlywheelEffectManager;

/** Steam carried round by the rotors behind the glass; only a vented turbine lets it out. */
public final class SteamMist {

    private static final int WHITE = 0xE8EEF2, MOST = 32, BLOWN = 6;
    private static final double RANGE = 96;
    /** Of the glass' radius: where a wisp starts, where it ends, its size. */
    private static final double INNER = 0.7, OUTER = 0.92, WISP = 0.26;
    /** Blocks a horizontal push of 1 block/s carries before the drag ends it, inverted. */
    private static final double PUSH = 2.1;
    /** Radius of the glass and half the room between the ring frames, per stage. */
    private static final double[][] SMALL = { { 0.81, 0.4 }, { 0.95, 0.5 } }, LARGE = { { 1.05, 0.85 }, { 1.4, 0.85 }, { 1.8, 1.35 }, { 2.25, 1.75 } };

    private SteamMist() {}

    /**
     * Every client tick with steam in the turbine.
     *
     * @param shaft unit vector along the rotors
     * @param speed 1 = rated
     */
    public static void keep(SteamTurbineMachine machine, Vec3 shaft, double speed, boolean venting) {
        Minecraft mc = Minecraft.getInstance();
        SteamTurbineSize size = machine.size();
        RandomSource random = machine.getLevel().random;
        Vec3 at = machine.rotorAt(size.stages - 1);
        if (mc.options.particles().get() == ParticleStatus.MINIMAL || !FlywheelEffectManager.isAvailable(machine.getLevel()) ||
                mc.gameRenderer.getMainCamera().getPosition().distanceTo(at) > RANGE) return;
        double[][] rooms = size == SteamTurbineSize.LARGE ? LARGE : SMALL;
        Vapour steam = Vapour.of(machine, machine.getLevel(), at, WHITE, MOST + BLOWN);
        Vec3 side = new Vec3(-shaft.z, 0, shaft.x);
        for (int stage = 0; stage < size.stages; stage++) {
            double glass = rooms[stage][0], room = rooms[stage][1] - glass * WISP / 2;
            for (double wisps = (2.5 + 3 * room) * Math.min(1, 0.4 + speed) + random.nextDouble(); wisps >= 1; wisps--) {
                double from = glass * Mth.lerp(Math.sqrt(random.nextDouble()), INNER, 0.86);
                double turn = Math.PI * (1.2 * random.nextDouble() - 0.1), carry = Math.sqrt(Mth.square(glass * OUTER) - from * from) * Math.min(1, speed);
                double out = Math.cos(turn), up = Math.sin(turn);
                int life = 20 + random.nextInt(20);
                Vec3 start = machine.rotorAt(stage).add(shaft.scale(room * (2 * random.nextDouble() - 1))).add(side.scale(from * out)).add(0, from * up, 0);
                steam.puff(start, side.scale(up * carry * PUSH).add(0, -out * carry * 20 / life, 0), life, (float) (glass * WISP));
            }
        }
        if (!venting) return;
        boolean large = size == SteamTurbineSize.LARGE;
        for (int i = 0; i < (large ? 4 : 2); i++) {
            Vec3 blow = new Vec3(random.nextGaussian() * 0.5, 5 + 3 * random.nextDouble(), random.nextGaussian() * 0.5);
            steam.puff(at.add(0, rooms[size.stages - 1][0], 0), blow, 25 + random.nextInt(25), large ? 0.9F : 0.5F);
        }
    }
}

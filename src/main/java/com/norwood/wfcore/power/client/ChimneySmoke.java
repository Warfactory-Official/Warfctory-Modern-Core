package com.norwood.wfcore.power.client;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.power.heat.RoomSmoke;
import com.wf.wflib.fx.api.FlywheelEffectManager;

/** Slow smoke out of an open top or below a roof. For looks only, it is no gas. */
public final class ChimneySmoke {

    public static final int COAL = 0x3B3734, FUMES = 0x8A8A8A;
    private static final double RANGE = 96;
    private static final int ROOM = Integer.MIN_VALUE, CLEAR = 10, SHORTEST = 6, THICKEST = 5;
    /** Blocks of a room that get one puff a tick. */
    private static final float SPARSE = 100;

    private record Mouth(MetaMachine machine, int index) {}

    private ChimneySmoke() {}

    /**
     * Every client tick the top smokes.
     *
     * @param index    tells the tops of one machine apart
     * @param reach    half width of the opening
     * @param strength 0 to 1
     */
    public static void keep(MetaMachine machine, int index, Vec3 at, double reach, float strength, int shade) {
        Level level = machine.getLevel();
        RandomSource random = level.random;
        if (random.nextFloat() > 0.1F + 0.3F * strength || hidden(level, at)) return;
        double speed = 1.1 + 0.9 * strength;
        int life = Math.min(70 + random.nextInt(30), (int) (20 * clear(level, at) / speed));
        if (life < SHORTEST) return;
        Vapour.of(new Mouth(machine, index), level, at, shade, 1)
                .puff(at.add(random.triangle(0, reach), 0, random.triangle(0, reach)),
                        new Vec3(0.35 + 0.15 * random.nextGaussian(), speed, 0.15 * random.nextGaussian()), life, 0.5F + (float) reach);
    }

    /** Every client tick smoke hangs in a room. */
    public static void fill(MetaMachine machine, RoomSmoke smoke) {
        Level level = machine.getLevel();
        Vec3 at = machine.getBlockPos().getCenter();
        if (smoke.level() <= 0 || smoke.cells().length == 0 || hidden(level, at)) return;
        RandomSource random = level.random;
        float puffs = Math.min(THICKEST, smoke.cells().length / SPARSE);
        int count = (int) puffs + (random.nextFloat() < puffs % 1 ? 1 : 0);
        for (int i = 0; i < count; i++) {
            Vec3 from = BlockPos.of(smoke.cells()[random.nextInt(smoke.cells().length)]).getCenter();
            if (from.y < smoke.floor()) continue;
            Vapour.of(new Mouth(machine, ROOM), level, at, COAL, THICKEST + 1)
                    .puff(from, new Vec3(0.08 * random.nextGaussian(), 0.02, 0.08 * random.nextGaussian()), 70 + random.nextInt(30), 1);
        }
    }

    private static boolean hidden(Level level, Vec3 at) {
        Minecraft game = Minecraft.getInstance();
        return !FlywheelEffectManager.isAvailable(level) || game.options.particles().get() == ParticleStatus.MINIMAL ||
                !game.gameRenderer.getMainCamera().getPosition().closerThan(at, RANGE);
    }

    /** Blocks up to the next ceiling. */
    private static double clear(Level level, Vec3 at) {
        BlockPos.MutableBlockPos up = BlockPos.containing(at).mutable();
        for (int i = 0; i < CLEAR; i++, up.move(0, 1, 0)) {
            if (level.getBlockState(up).isCollisionShapeFullBlock(level, up)) return Math.max(0, up.getY() - at.y);
        }
        return CLEAR;
    }
}

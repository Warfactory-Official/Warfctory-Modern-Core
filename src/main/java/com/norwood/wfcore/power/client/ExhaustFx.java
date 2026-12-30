package com.norwood.wfcore.power.client;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.fire.api.FireType;
import com.wf.wflib.fire.api.client.Flames;
import com.wf.wflib.fx.api.FlywheelEffectManager;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Flame and smoke at the mouth of an exhaust, for as long as its machine keeps it. */
public final class ExhaustFx implements Flames.Source {

    private static final double FLAME_RANGE = 128, SMOKE_RANGE = 96;
    /** Flames a tick at full strength per block of half width, and the most of one mouth. */
    private static final float DENSITY = 5;
    private static final int MOST = 24, GONE = 3, SMOKES = 10;
    private static final FireType PLAIN = FireType.NORMAL,
            BLUE = FireType.builder(WFCore.id("exhaust_blue")).flames(0x5C8CFF, true).build();
    private static final Map<MetaMachine, ExhaustFx> LIVE = new HashMap<>();

    private final MetaMachine machine;
    private final Vec3 at, way;
    private final float reach;
    private final FireType type;
    private float flame;
    private long kept;
    private float smokeOwed, flameOwed;
    private ExhaustFx core;

    private ExhaustFx(MetaMachine machine, Vec3 at, Vec3 way, float reach, FireType type) {
        this.machine = machine;
        this.at = at;
        this.way = way;
        this.reach = reach;
        this.type = type;
    }

    /**
     * Every client tick the exhaust blows.
     *
     * @param way   unit vector
     * @param reach half width of the mouth
     * @param flame 0 = none, 1 = full load
     * @param smoke puffs a tick per block of half width
     * @param shade RGB of the smoke
     * @param jet   steady with a blue root, else ragged
     */
    public static void keep(MetaMachine machine, Vec3 at, Vec3 way, float reach, float flame, float smoke, int shade, boolean jet) {
        Level level = machine.getLevel();
        double far = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at);
        if (far > FLAME_RANGE) return;
        sweep(level);
        ExhaustFx fx = LIVE.get(machine);
        if (fx == null || !fx.at.equals(at)) {
            fx = new ExhaustFx(machine, at, way, reach, PLAIN);
            if (jet) fx.core = new ExhaustFx(machine, at, way, reach * 0.6F, BLUE);
            LIVE.put(machine, fx);
            fx.start(level);
            if (jet) fx.core.start(level);
        }
        fx.feed(level, flame);
        if (jet) fx.core.feed(level, flame * 0.7F);
        if (far < SMOKE_RANGE) fx.smoke(level.random, flame, smoke, shade);
    }

    private static void sweep(Level level) {
        for (Iterator<ExhaustFx> all = LIVE.values().iterator(); all.hasNext();) {
            ExhaustFx fx = all.next();
            if (fx.machine.getLevel() != level || !fx.alive()) all.remove();
        }
    }

    private void start(Level level) {
        kept = level.getGameTime();
        Flames.spawn(level, type, at, MOST, this);
    }

    private void feed(Level level, float strength) {
        kept = level.getGameTime();
        flame = strength;
    }

    @Override
    public boolean alive() {
        Level level = machine.getLevel();
        return level != null && !machine.isRemoved() && level.getGameTime() - kept < GONE;
    }

    @Override
    public void emit(Flames.Sink sink) {
        if (flame <= 0) return;
        RandomSource random = machine.getLevel().random;
        boolean root = type == BLUE;
        flameOwed = Math.min(MOST, flameOwed + (2 + DENSITY * reach) * Math.min(1.2F, flame));
        for (; flameOwed >= 1; flameOwed--) {
            Vec3 from = spot(random, reach);
            double inner = 1 - from.distanceTo(at) / (reach * 1.5);
            double speed = (root ? 3 : 4 + 7 * inner) * (0.4 + 0.45 * reach) * flame;
            Vec3 go = way.scale(speed).add(random.nextGaussian() * 0.35, random.nextGaussian() * 0.35, random.nextGaussian() * 0.35);
            float life = (root ? 0.12F : 0.2F + 0.35F * (float) inner * random.nextFloat()) * (0.7F + 0.3F * flame);
            sink.flame(from.x, from.y, from.z, go.x, go.y, go.z, life, (0.35F + 0.45F * reach) * (0.7F + 0.5F * random.nextFloat()));
        }
    }

    private Vec3 spot(RandomSource random, float reach) {
        Vec3 off = new Vec3(random.triangle(0, reach), random.triangle(0, reach), random.triangle(0, reach));
        return at.add(off.subtract(way.scale(off.dot(way))));
    }

    private void smoke(RandomSource random, float flame, float rate, int shade) {
        if (!FlywheelEffectManager.isAvailable(machine.getLevel()) || Minecraft.getInstance().options.particles().get() == ParticleStatus.MINIMAL) return;
        Vapour vapour = Vapour.of(machine, machine.getLevel(), at, shade, SMOKES);
        smokeOwed = Math.min(SMOKES, smokeOwed + 3 * rate * (0.6F + reach));
        for (; smokeOwed >= 1; smokeOwed--) {
            Vec3 from = spot(random, reach).add(way.scale(0.3 + 2.5 * (0.4 + 0.45 * reach) * flame));
            vapour.puff(from, way.scale(2 + 3 * flame).add(0, 0.8, 0), 50 + random.nextInt(50), 0.8F + 1.1F * reach);
        }
    }
}

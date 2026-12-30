package com.norwood.wfcore.power.client;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.wf.gemrender.particle.GemRenderParticleTypes;
import com.wf.gemrender.particle.ParticleEmitter;
import com.wf.gemrender.particle.ParticleModels;
import com.wf.gemrender.particle.ParticlePool;
import com.wf.wflib.fx.api.FlywheelEffectManager;
import com.wf.wflib.fx.api.ParticleLight;
import com.wf.wflib.fx.api.WFFlywheelEffect;
import com.wf.wflib.fx.api.WFParticleStyles;
import com.wf.wflib.fx.api.WFParticleTextures;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visual.AbstractVisual;

import java.util.HashMap;
import java.util.Map;

/** Smoke or steam of one colour from one place, blended independent of order with flames and other vapour. */
public final class Vapour implements WFFlywheelEffect {

    private static final int LONGEST = 100, FORGOTTEN = 40;
    private static final Map<Object, Vapour> LIVE = new HashMap<>();

    private final Level level;
    private final int perTick;
    private final int rgb;
    private final ParticleEmitter emitter;
    private int idle, spent;

    private Vapour(Level level, Vec3 at, int rgb, int perTick) {
        this.level = level;
        this.rgb = rgb;
        this.perTick = perTick;
        int light = ParticleLight.surface(level, at.x, at.y + 1, at.z);
        emitter = ParticleEmitter.create(WFParticleStyles.mist(rgb, LightTexture.block(light), LightTexture.sky(light)), perTick * LONGEST, at.x, at.y, at.z);
    }

    /** The one {@code owner} has going, or a new one from {@code at}. */
    public static Vapour of(Object owner, Level level, Vec3 at, int rgb, int perTick) {
        Vapour old = LIVE.get(owner);
        if (old != null && old.level == level && old.rgb == rgb && old.idle < FORGOTTEN) return old;
        Vapour made = new Vapour(level, at, rgb, perTick);
        LIVE.put(owner, made);
        FlywheelEffectManager.spawn(made);
        return made;
    }

    /**
     * @param go   blocks a second
     * @param life ticks, at most 100
     * @param size blocks across at birth; it grows to three times that
     */
    public void puff(Vec3 from, Vec3 go, int life, float size) {
        idle = 0;
        if (++spent > perTick) return;
        emitter.spawn(from.x, from.y, from.z, go.x, go.y, go.z, Math.min(life, LONGEST) / 20F, size,
                level.random.nextFloat() * Mth.TWO_PI, 0.85F + 0.3F * level.random.nextFloat());
    }

    @Override
    public void tickEffect() {
        idle++;
        spent = 0;
    }

    @Override
    public boolean isExpired() {
        return idle >= FORGOTTEN && emitter.isIdle();
    }

    @Override
    public void disposeEffect() {
        emitter.close();
        LIVE.values().remove(this);
    }

    @Override
    public Level level() {
        return level;
    }

    @Override
    public EffectVisual<?> visualize(VisualizationContext ctx, float partialTick) {
        return new Visual(ctx, this, partialTick);
    }

    private static final class Visual extends AbstractVisual implements EffectVisual<Vapour> {

        private final ParticlePool pool;

        private Visual(VisualizationContext ctx, Vapour vapour, float partialTick) {
            super(ctx, vapour.level, partialTick);
            pool = new ParticlePool(ctx, vapour.emitter, GemRenderParticleTypes.BILLBOARD, ParticleModels.absorbance(WFParticleTextures.MIST_SOFT));
        }

        @Override
        protected void _delete() {
            pool.delete();
        }
    }
}

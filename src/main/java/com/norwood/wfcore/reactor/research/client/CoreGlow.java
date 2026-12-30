package com.norwood.wfcore.reactor.research.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.wf.gemrender.particle.GemRenderParticleTypes;
import com.wf.gemrender.particle.ParticleBuffer;
import com.wf.gemrender.particle.ParticleEmitter;
import com.wf.gemrender.particle.ParticleModels;
import com.wf.gemrender.particle.ParticlePool;
import com.wf.gemrender.particle.ParticleStyle;
import com.wf.wflib.fx.api.FlywheelEffectManager;
import com.wf.wflib.fx.api.WFFlywheelEffect;
import com.wf.wflib.fx.api.WFParticleTextures;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visual.AbstractVisual;

import java.util.HashMap;
import java.util.Map;

/** Blue light in the water round a running core. */
final class CoreGlow implements WFFlywheelEffect {

    static final float LEAST = 0.02F;
    private static final int CAPACITY = 64, DEEPEST = 4;
    private static final float LIFE = 1.2F, NEAR_OUT = 0.45F, FAR_OUT = 0.7F, NEAR_SIZE = 0.8F, FAR_SIZE = 2.6F, SKIN_OUT = 0.8F, SKIN_SIZE = 0.9F, SKIN_UP = 0.05F;
    private static final Map<ResearchReactorMachine, CoreGlow> LIVE = new HashMap<>();
    private static int nearStyle = -1, farStyle, skinStyle;

    private final ResearchReactorMachine reactor;
    private final Level level;
    private final ParticleEmitter near, far, skin;

    private CoreGlow(ResearchReactorMachine reactor) {
        this.reactor = reactor;
        level = reactor.getLevel();
        if (nearStyle < 0) {
            farStyle = style(0x0038FF, 0.13F);
            skinStyle = style(0x0030FF, 0.045F);
            nearStyle = style(0x2090FF, 0.22F);
        }
        Vec3 at = reactor.core();
        near = ParticleEmitter.create(nearStyle, CAPACITY, at.x, at.y, at.z);
        far = ParticleEmitter.create(farStyle, CAPACITY, at.x, at.y, at.z);
        skin = ParticleEmitter.create(skinStyle, CAPACITY, at.x, at.y, at.z);
    }

    private static int style(int rgb, float alpha) {
        return ParticleBuffer.getInstance().registerStyle(ParticleStyle.builder().tint(rgb).alpha(alpha, 1).size(1, 0.3F).fadeIn(0.4F).spin(0.3F).glow(1).build());
    }

    static void keep(ResearchReactorMachine reactor) {
        if (LIVE.containsKey(reactor)) return;
        CoreGlow made = new CoreGlow(reactor);
        LIVE.put(reactor, made);
        FlywheelEffectManager.spawn(made);
    }

    private boolean dark() {
        return reactor.isRemoved() || reactor.getGlow(1) < LEAST;
    }

    @Override
    public void tickEffect() {
        if (dark()) return;
        double y = reactor.core().y;
        spawn(near, NEAR_OUT, NEAR_SIZE, y - 0.2 + 0.6 * level.random.nextFloat());
        spawn(far, FAR_OUT, FAR_SIZE, y - 0.2 + 0.6 * level.random.nextFloat());
        double surface = surface();
        if (surface > 0) spawn(skin, SKIN_OUT, SKIN_SIZE, reactor.getBlockPos().getY() + surface + SKIN_UP);
    }

    /** Height of the water beside the reactor over its foot; water blended over the glow greys it. */
    private float surface() {
        BlockPos.MutableBlockPos at = reactor.getBlockPos().relative(reactor.getFrontFacing()).mutable();
        float height = 0;
        for (int up = 0; up < DEEPEST; up++, at.move(Direction.UP)) {
            FluidState water = level.getFluidState(at);
            if (!water.is(FluidTags.WATER)) break;
            height = up + water.getHeight(level, at);
        }
        return height;
    }

    private void spawn(ParticleEmitter emitter, float out, float size, double y) {
        RandomSource random = level.random;
        float angle = Mth.TWO_PI * random.nextFloat();
        Vec3 at = reactor.core().add(out * Mth.cos(angle), y - reactor.core().y, out * Mth.sin(angle));
        emitter.spawn(at.x, at.y, at.z, 0, 0.1, 0, LIFE, size, Mth.TWO_PI * random.nextFloat(), reactor.getGlow(1));
    }

    @Override
    public boolean isExpired() {
        return dark() && near.isIdle() && far.isIdle() && skin.isIdle();
    }

    @Override
    public void disposeEffect() {
        near.close();
        far.close();
        skin.close();
        LIVE.remove(reactor, this);
    }

    @Override
    public Level level() {
        return level;
    }

    @Override
    public EffectVisual<?> visualize(VisualizationContext ctx, float partialTick) {
        return new Visual(ctx, this, partialTick);
    }

    private static final class Visual extends AbstractVisual implements EffectVisual<CoreGlow> {

        private final ParticlePool near, far, skin;

        private Visual(VisualizationContext ctx, CoreGlow glow, float partialTick) {
            super(ctx, glow.level, partialTick);
            near = new ParticlePool(ctx, glow.near, GemRenderParticleTypes.BILLBOARD, ParticleModels.glowing(WFParticleTextures.MIST_SOFT));
            far = new ParticlePool(ctx, glow.far, GemRenderParticleTypes.BILLBOARD, ParticleModels.glowing(WFParticleTextures.MIST_SOFT));
            skin = new ParticlePool(ctx, glow.skin, GemRenderParticleTypes.BILLBOARD, ParticleModels.glowing(WFParticleTextures.MIST_SOFT));
        }

        @Override
        protected void _delete() {
            near.delete();
            far.delete();
            skin.delete();
        }
    }
}

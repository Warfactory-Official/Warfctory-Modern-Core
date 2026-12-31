package com.norwood.wfcore.gunworks.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.gunworks.MillMachine;
import com.wf.gemrender.particle.GemRenderParticleTypes;
import com.wf.gemrender.particle.LevelContactProbe;
import com.wf.gemrender.particle.ParticleBuffer;
import com.wf.gemrender.particle.ParticleCollision;
import com.wf.gemrender.particle.ParticleEmitter;
import com.wf.gemrender.particle.ParticleInstance;
import com.wf.gemrender.particle.ParticleLook;
import com.wf.gemrender.particle.ParticleModels;
import com.wf.gemrender.particle.ParticlePool;
import com.wf.gemrender.particle.ParticleStyle;
import com.wf.wflib.fx.api.BlockChipModels;
import com.wf.wflib.fx.api.FlywheelEffectManager;
import com.wf.wflib.fx.api.WFFlywheelEffect;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visual.AbstractVisual;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Chips, coolant drops and mist where a mill cuts. Units/s. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class MillFx implements WFFlywheelEffect {

    private static final double VIEW = 32;
    private static final float CHIP_LIFE = 3, DROP_LIFE = 0.5F, MIST_LIFE = 1.6F;
    private static final int[] CHIP_TINTS = { 0xE4E8EE, 0xE4E8EE, 0xB8BEC8, 0xE8C070 };
    private static final Map<MillMachine, MillFx> RUNNING = new HashMap<>();

    private static int chipStyle = -1, dropStyle, mistStyle;

    private final MillMachine mill;
    private final ClientLevel level;
    /** Tip of the cutter by the share of the job done. */
    private final Function<Float, Vec3> tip;
    private final ParticleCollision.Probe probe;
    private final Layer chips, drops, mist;
    private int idle;

    private MillFx(MillMachine mill, ClientLevel level, Function<Float, Vec3> tip) {
        registerStyles();
        this.mill = mill;
        this.level = level;
        this.tip = tip;
        probe = LevelContactProbe.of(level);
        chips = layer(chipStyle, 200, GemRenderParticleTypes.BILLBOARD, BlockChipModels.quarter(Blocks.IRON_BLOCK.defaultBlockState(), 0));
        drops = layer(dropStyle, 48, GemRenderParticleTypes.STREAK,
                ParticleModels.translucent(ResourceLocation.fromNamespaceAndPath("wflib", "textures/particle/spark.png")));
        mist = layer(mistStyle, 32, GemRenderParticleTypes.BILLBOARD,
                ParticleModels.translucent(ResourceLocation.withDefaultNamespace("textures/particle/big_smoke_5.png")));
    }

    private static void registerStyles() {
        if (chipStyle >= 0) {
            return;
        }
        ParticleBuffer buffer = ParticleBuffer.getInstance();
        dropStyle = buffer.registerStyle(ParticleStyle.builder()
                .drag(ParticleStyle.dragFromPerTickFactor(0.96F))
                .gravity(12)
                .size(0.012F, 0)
                .streak(0.03F)
                .fadeOut(0.5F)
                .build());
        mistStyle = buffer.registerStyle(ParticleStyle.builder()
                .drag(ParticleStyle.dragFromPerTickFactor(0.9F))
                .gravity(-0.25F)
                .size(0.14F, 0.5F)
                .alpha(0.5F, 1.2F)
                .fadeIn(0.1F)
                .spin(0.3F)
                .build());
        chipStyle = buffer.registerStyle(ParticleStyle.builder()
                .drag(ParticleStyle.dragFromPerTickFactor(0.97F))
                .gravity(14)
                .size(1, 0)
                .fadeOut(0.8F)
                .bouncesOnContact(0.3F, 0.5F)
                .build());
    }

    private Layer layer(int style, int capacity, InstanceType<ParticleInstance> type, Model model) {
        return new Layer(ParticleEmitter.create(style, capacity, mill.getBlockPos().getX() + 0.5, mill.getBlockPos().getY() + 2, mill.getBlockPos().getZ() + 0.5), type, model);
    }

    /** Every client tick. */
    public static void keep(MillMachine mill, Function<Float, Vec3> tip) {
        if (!mill.isRunning() || RUNNING.containsKey(mill) || !(mill.getLevel() instanceof ClientLevel level) || !isNear(mill) ||
                !FlywheelEffectManager.isAvailable(level)) {
            return;
        }
        MillFx fx = new MillFx(mill, level, tip);
        RUNNING.put(mill, fx);
        FlywheelEffectManager.spawn(fx);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        RUNNING.values().removeIf(fx -> fx.level == event.getLevel());
    }

    private static boolean isNear(MillMachine mill) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().closerThan(mill.getBlockPos().getCenter(), VIEW);
    }

    @Override
    public void tickEffect() {
        idle++;
        float job = mill.getJob(0);
        if (mill.isRemoved() || !mill.isFormed() || !mill.isRunning() || !isNear(mill)) {
            return;
        }
        idle = 0;
        if (!mill.isCutting(job)) {
            return;
        }
        RandomSource random = level.random;
        Vec3 cut = this.tip.apply(job);
        double x = cut.x, tip = cut.y + 0.02, z = cut.z;
        for (int i = 1 + random.nextInt(3); i > 0; i--) {
            float size = 0.018F + random.nextFloat() * random.nextFloat() * 0.035F;
            int look = ParticleLook.lit(level, x, tip + 0.2, z, CHIP_TINTS[random.nextInt(CHIP_TINTS.length)]);
            double angle = random.nextDouble() * Mth.TWO_PI, out = 0.5 + random.nextDouble() * 1.7;
            chips.emitter.spawn(probe, x, tip, z, Math.cos(angle) * out, 0.6 + random.nextDouble() * 2.2, Math.sin(angle) * out,
                    CHIP_LIFE * (0.5F + random.nextFloat() * 0.5F), size, random.nextFloat() * Mth.TWO_PI, 1, size * 0.4F, look);
        }
        if (random.nextInt(2) == 0) {
            double angle = random.nextDouble() * Mth.TWO_PI, out = 0.6 + random.nextDouble();
            drops.emitter.spawn(x, tip, z, Math.cos(angle) * out, 0.4 + random.nextDouble() * 1.2, Math.sin(angle) * out,
                    DROP_LIFE * (0.5F + random.nextFloat() * 0.5F), 1, 0, 1, ParticleLook.lit(level, x, tip + 0.2, z, 0xDCEEF0));
        }
        if (random.nextInt(3) == 0) {
            mist.emitter.spawn(x, tip + 0.05, z, random.nextGaussian() * 0.12, 0.25, random.nextGaussian() * 0.12,
                    MIST_LIFE * (0.6F + random.nextFloat() * 0.4F), 0.8F + random.nextFloat() * 0.4F, random.nextFloat() * Mth.TWO_PI, 1,
                    ParticleLook.lit(level, x, tip + 0.2, z, 0xE8EEF0));
        }
    }

    @Override
    public LevelAccessor level() {
        return level;
    }

    @Override
    public EffectVisual<?> visualize(VisualizationContext ctx, float partialTick) {
        return new Visual(ctx, this, partialTick);
    }

    @Override
    public boolean isExpired() {
        return idle > CHIP_LIFE * 20;
    }

    @Override
    public void disposeEffect() {
        RUNNING.remove(mill, this);
        layers().forEach(l -> l.emitter.close());
    }

    private List<Layer> layers() {
        return List.of(chips, drops, mist);
    }

    private record Layer(ParticleEmitter emitter, InstanceType<ParticleInstance> type, Model model) {}

    private static final class Visual extends AbstractVisual implements EffectVisual<MillFx> {

        private final List<ParticlePool> pools;

        Visual(VisualizationContext ctx, MillFx fx, float partialTick) {
            super(ctx, fx.level, partialTick);
            pools = fx.layers().stream().map(l -> new ParticlePool(ctx, l.emitter, l.type, l.model)).toList();
        }

        @Override
        protected void _delete() {
            pools.forEach(ParticlePool::delete);
        }
    }
}

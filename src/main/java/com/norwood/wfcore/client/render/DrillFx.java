package com.norwood.wfcore.client.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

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
import com.wf.wflib.fx.api.WFFlywheelEffect;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.visual.AbstractVisual;

import java.util.List;

/** Dust, rock chips and sparks thrown up where a Drilling Rig's bit cuts the pit floor. Units/s. */
final class DrillFx implements WFFlywheelEffect {

    private static final float DUST_LIFE = 4.5F, CHIP_LIFE = 5F, SPARK_LIFE = 0.55F;
    private static final int CHIP_SETS = 2;
    /** Bit radius; tower half-width 1.5, pit half-width 2.5. */
    private static final double BIT = 1.95;
    private static final int CHIP_SHADE = 0xD8D8D8;

    private static int dustStyle = -1, chipStyle, sparkStyle;

    private final ClientLevel level;
    private final double x, y, z;
    private final BlockState ground;
    private final int ore;
    private final ParticleCollision.Probe probe;
    private final Layer dust, sparks;
    private final Layer[] groundChips = new Layer[CHIP_SETS], oreChips = new Layer[CHIP_SETS];
    private boolean running;
    private int idleTicks;

    /** {@code floor}: block under the middle of the bit. */
    DrillFx(ClientLevel level, BlockPos floor, int ore) {
        registerStyles();
        this.level = level;
        this.x = floor.getX() + 0.5;
        this.y = floor.getY() + 1;
        this.z = floor.getZ() + 0.5;
        BlockState below = level.getBlockState(floor);
        this.ground = below.isAir() ? Blocks.DEEPSLATE.defaultBlockState() : below;
        this.ore = ore;
        this.probe = LevelContactProbe.of(level);
        this.dust = layer(dustStyle, 200, GemRenderParticleTypes.BILLBOARD,
                ParticleModels.translucent(ResourceLocation.withDefaultNamespace("textures/particle/big_smoke_5.png")));
        this.sparks = layer(sparkStyle, 48, GemRenderParticleTypes.STREAK,
                ParticleModels.glowing(ResourceLocation.fromNamespaceAndPath("wflib", "textures/particle/spark.png")));
        for (int i = 0; i < CHIP_SETS; i++) {
            groundChips[i] = layer(chipStyle, 160, GemRenderParticleTypes.BILLBOARD, BlockChipModels.quarter(ground, i));
            oreChips[i] = layer(chipStyle, 96, GemRenderParticleTypes.BILLBOARD,
                    BlockChipModels.quarter(Blocks.CALCITE.defaultBlockState(), i));
        }
    }

    private static void registerStyles() {
        if (dustStyle >= 0) {
            return;
        }
        ParticleBuffer buffer = ParticleBuffer.getInstance();
        chipStyle = buffer.registerStyle(ParticleStyle.builder()
                .drag(ParticleStyle.dragFromPerTickFactor(0.98F))
                .gravity(16)
                .size(1, 0)
                .fadeOut(0.8F)
                .bouncesOnContact(0.35F, 0.5F)
                .build());
        sparkStyle = buffer.registerStyle(ParticleStyle.builder()
                .drag(ParticleStyle.dragFromPerTickFactor(0.94F))
                .gravity(12)
                .size(0.03F, 0)
                .tint(0xFFD890)
                .cool(0.3F, 0.7F)
                .streak(0.04F)
                .glow(1)
                .bouncesOnContact(0.3F, 0.5F)
                .build());
        dustStyle = buffer.registerStyle(ParticleStyle.builder()
                .drag(ParticleStyle.dragFromPerTickFactor(0.92F), ParticleStyle.dragFromPerTickFactor(0.97F))
                .gravity(-0.12F)
                .size(0.6F, 1.7F)
                .alpha(0.5F, 1.2F)
                .fadeIn(0.05F)
                .spin(0.25F)
                .build());
    }

    private Layer layer(int style, int capacity, InstanceType<ParticleInstance> type, Model model) {
        return new Layer(ParticleEmitter.create(style, capacity, x, y, z), type, model);
    }

    /** Call every tick the rig drills. */
    void keepRunning() {
        running = true;
    }

    @Override
    public void tickEffect() {
        if (!running) {
            idleTicks++;
            return;
        }
        running = false;
        idleTicks = 0;
        RandomSource random = level.random;
        int rock = ParticleLook.blockColour(level, BlockPos.containing(x, y - 1, z), ground);
        int dusty = FastColor.ARGB32.lerp(0.4F, 0xFF000000 | rock, 0xFF000000 | ore);
        int dustLook = ParticleLook.lit(level, x + 2, y + 1, z, brighten(dusty));
        int chipLook = ParticleLook.lit(level, x + 2, y + 0.5, z, CHIP_SHADE);
        int oreLook = ParticleLook.lit(level, x + 2, y + 0.5, z, ore);

        for (int i = 0; i < 2; i++) {
            float life = DUST_LIFE * (0.55F + random.nextFloat() * 0.45F);
            throwOff(dust.emitter, random, 0.4 + random.nextDouble() * 0.9, 0.6, 0.9 + random.nextDouble() * 1.7, life,
                    0.7F + random.nextFloat() * 0.6F, random.nextFloat() * Mth.TWO_PI, false, dustLook);
        }
        for (int i = 0; i < 3; i++) {
            chip(groundChips[random.nextInt(CHIP_SETS)], random, chipLook);
        }
        if (random.nextInt(3) != 0) {
            chip(oreChips[random.nextInt(CHIP_SETS)], random, oreLook);
        }
        if (random.nextInt(5) == 0) {
            for (int i = 2 + random.nextInt(4); i > 0; i--) {
                throwOff(sparks.emitter, random, 1.5 + random.nextDouble() * 3, 3, 1 + random.nextDouble() * 3.5,
                        SPARK_LIFE * (0.4F + random.nextFloat() * 0.6F), 1, 0, true, ParticleLook.NONE);
            }
        }
    }

    private void chip(Layer layer, RandomSource random, int look) {
        float size = 0.07F + random.nextFloat() * random.nextFloat() * 0.16F;
        // Pit depth 2 => ~7.8/s clears the rim.
        double up = 2.5 + random.nextDouble() * random.nextDouble() * 8.5;
        throwOff(layer.emitter, random, 0.5 + random.nextDouble() * 1.8, 1.6, up,
                CHIP_LIFE * (0.4F + random.nextFloat() * 0.6F), size, 0, true, look);
    }

    /** From under the rim of the bit: outwards, and along with its turn (counter-clockwise from above). */
    private void throwOff(ParticleEmitter emitter, RandomSource random, double out, double along, double up, float life,
                          float size, float roll, boolean collides, int look) {
        double angle = random.nextDouble() * Mth.TWO_PI;
        double cos = Math.cos(angle), sin = Math.sin(angle), r = BIT * (0.75 + random.nextDouble() * 0.25);
        double turn = along * (0.5 + random.nextDouble() * 0.5);
        double px = x + cos * r, py = y + 0.12, pz = z + sin * r;
        double vx = cos * out + sin * turn, vz = sin * out - cos * turn;
        if (collides) {
            emitter.spawn(probe, px, py, pz, vx, up, vz, life, size, roll, 1, size * 0.4F, look);
        } else {
            emitter.spawn(px, py, pz, vx, up, vz, life, size, roll, 1, look);
        }
    }

    private static int brighten(int rgb) {
        int r = Math.min(255, (rgb >> 16 & 0xFF) * 3 / 2), g = Math.min(255, (rgb >> 8 & 0xFF) * 3 / 2);
        return r << 16 | g << 8 | Math.min(255, (rgb & 0xFF) * 3 / 2);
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
        return idleTicks > CHIP_LIFE * 20;
    }

    @Override
    public void disposeEffect() {
        layers().forEach(l -> l.emitter.close());
    }

    private List<Layer> layers() {
        return List.of(dust, sparks, groundChips[0], groundChips[1], oreChips[0], oreChips[1]);
    }

    private record Layer(ParticleEmitter emitter, InstanceType<ParticleInstance> type, Model model) {}

    private static final class Visual extends AbstractVisual implements EffectVisual<DrillFx> {

        private final List<ParticlePool> pools;

        Visual(VisualizationContext ctx, DrillFx fx, float partialTick) {
            super(ctx, fx.level, partialTick);
            this.pools = fx.layers().stream().map(l -> new ParticlePool(ctx, l.emitter, l.type, l.model)).toList();
        }

        @Override
        protected void _delete() {
            pools.forEach(ParticlePool::delete);
        }
    }
}

package com.norwood.wfcore.reactor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import com.wf.wflib.radiation.api.RadiationField;

/** Molten core. Burns down through the floor while hot, then stays as a radiation source until it is dug out. */
public class CoriumBlock extends Block {

    public static final IntegerProperty HEAT = IntegerProperty.create("heat", 0, 7);
    private static final int PERIOD = 20;
    private static final float MELTS_BELOW = 100;

    public CoriumBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HEAT, 7));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HEAT);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, PERIOD);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        RadiationField.source(level, pos, ReactorContent.CORIUM_EMISSION.get(), ReactorContent.CORIUM_SATURATION.get());
        level.scheduleTick(pos, this, PERIOD);
        int heat = state.getValue(HEAT);
        if (heat == 0) return;
        level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 1, 0.3, 0, 0.3, 0);
        if (random.nextInt(4) != 0) return;
        BlockPos below = pos.below();
        BlockState floor = level.getBlockState(below);
        BlockState cooler = state.setValue(HEAT, heat - 1);
        if (!floor.is(this) && floor.getDestroySpeed(level, below) >= 0 &&
                floor.getBlock().getExplosionResistance() < MELTS_BELOW && !floor.hasBlockEntity()) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(below, cooler);
        } else {
            level.setBlockAndUpdate(pos, cooler);
        }
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (state.getValue(HEAT) > 0 && entity instanceof LivingEntity) {
            entity.hurt(level.damageSources().hotFloor(), 4);
        }
        super.stepOn(level, pos, state, entity);
    }
}

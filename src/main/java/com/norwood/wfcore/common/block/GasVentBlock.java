package com.norwood.wfcore.common.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Natural gas seep; the flame is drawn only: real fire would spread to the grass around it. */
public class GasVentBlock extends Block {

    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public GasVentBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double x = pos.getX() + 0.3 + 0.4 * random.nextDouble();
        double z = pos.getZ() + 0.3 + 0.4 * random.nextDouble();
        if (!state.getValue(LIT)) {
            if (random.nextInt(4) == 0) {
                level.addParticle(ParticleTypes.WHITE_ASH, x, pos.getY() + 1.1, z, 0, 0.05, 0);
            }
            return;
        }
        level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 1.9, z, 0, 0.04, 0);
        if (random.nextInt(24) == 0) {
            level.playLocalSound(pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.7F, 0.6F, false);
        }
    }
}

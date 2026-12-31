package com.norwood.wfcore.bombcore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.FakePlayer;

public class FallenCoreBlock extends Block {

    static final int PULL_TICKS = 600;
    private static final VoxelShape SHAPE = box(3, 0, 3, 13, 10, 13);

    public FallenCoreBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level instanceof ServerLevel server && !(player instanceof FakePlayer) && BombContent.handsFree(player)
                && Holds.held(player, pos, "pull", PULL_TICKS)) {
            CoreTraits core = BombLedger.get(server).take(pos);
            level.removeBlock(pos, false);
            if (core == null) {
                player.displayClientMessage(Component.translatable("wfcore.bomb.decayed"), true);
            } else {
                BombContent.give(player, BombContent.core(core));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, pos.getX() + 0.5, pos.getY() + 0.7,
                pos.getZ() + 0.5, 0, 0.07, 0);
    }
}

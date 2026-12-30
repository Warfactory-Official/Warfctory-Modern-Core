package com.norwood.wfcore.power.heat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import com.mojang.serialization.MapCodec;
import com.norwood.wfcore.common.sound.WFSounds;

/** Air hole of the fire pit with a sliding iron plate. A click opens it a step, a sneaking click shuts it a step. */
public class PitCoverBlock extends HorizontalDirectionalBlock {

    public static final int STEPS = 6;
    public static final IntegerProperty AIR = IntegerProperty.create("air", 0, STEPS);
    private static final MapCodec<PitCoverBlock> CODEC = simpleCodec(PitCoverBlock::new);

    public PitCoverBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(AIR, 0));
    }

    @Override
    protected MapCodec<PitCoverBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, AIR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int air = state.getValue(AIR) + (player.isSecondaryUseActive() ? -1 : 1);
        if (air < 0 || air > STEPS) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos.above()) instanceof FirePitMachine pit && pit.isFormed()) pit.setLevelSetting(air);
        else slide(level, pos, state, air);
        return InteractionResult.CONSUME;
    }

    static void slide(Level level, BlockPos pos, BlockState state, int air) {
        level.setBlock(pos, state.setValue(AIR, air), Block.UPDATE_CLIENTS);
        level.playSound(null, pos, WFSounds.PIT_COVER_SLIDE.get(), SoundSource.BLOCKS, 0.8F, 0.9F + 0.03F * air);
    }
}

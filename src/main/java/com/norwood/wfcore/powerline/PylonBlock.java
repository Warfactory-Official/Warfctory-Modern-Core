package com.norwood.wfcore.powerline;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import org.jetbrains.annotations.Nullable;

public class PylonBlock extends PowerlineBlock {

    public static final IntegerProperty YAW = IntegerProperty.create("yaw", 0, 7);

    public PylonBlock(Properties properties, PylonKind kind) {
        super(properties, kind);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(YAW);
    }

    @Override
    public int yaw(BlockState state) {
        return state.getValue(YAW);
    }

    @Override
    public Direction facing(BlockState state) {
        return Direction.UP;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return placeable(ctx, defaultBlockState().setValue(YAW, kind.yawFor(ctx.getRotation())));
    }
}

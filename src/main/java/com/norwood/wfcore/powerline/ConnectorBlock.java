package com.norwood.wfcore.powerline;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** {@link #FACING} = away from the supporting block. */
public class ConnectorBlock extends PowerlineBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    private static final Map<Direction, VoxelShape> SHAPES = shapes(5, 11);
    private static final Map<Direction, VoxelShape> BUSHING_SHAPES = shapes(2, 14);

    private static Map<Direction, VoxelShape> shapes(double min, double max) {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction d : Direction.values()) {
            Direction back = d.getOpposite();
            shapes.put(d, Block.box(
                    back == Direction.WEST ? 0 : min, back == Direction.DOWN ? 0 : min, back == Direction.NORTH ? 0 : min,
                    back == Direction.EAST ? 16 : max, back == Direction.UP ? 16 : max, back == Direction.SOUTH ? 16 : max));
        }
        return shapes;
    }

    public ConnectorBlock(Properties properties, PylonKind kind) {
        super(properties, kind);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public int yaw(BlockState state) {
        return 0;
    }

    @Override
    public Direction facing(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    VoxelShape shape(BlockState core) {
        return (kind == PylonKind.LINE_BUSHING ? BUSHING_SHAPES : SHAPES).get(core.getValue(FACING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getClickedFace());
    }
}

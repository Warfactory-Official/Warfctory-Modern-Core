package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Unseen footing of a tower's moving parts. Placed by the tower when it forms; collides only while its parts are
 * deployed, so moving them changes no block.
 */
public class WalkwayBlock extends Block {

    /** Index into {@link WalkCell#ALL}. */
    static final IntegerProperty CELL = IntegerProperty.create("cell", 0, WalkCell.ALL.size() - 1);
    /** The tower's. */
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public WalkwayBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CELL, FACING);
    }

    static BlockState state(Block block, int cell, Direction front) {
        return block.defaultBlockState().setValue(CELL, cell).setValue(FACING, front);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter getter, BlockPos pos, CollisionContext context) {
        if (!(getter instanceof Level level)) {
            return Shapes.empty();
        }
        WalkCell cell = WalkCell.ALL.get(state.getValue(CELL));
        Direction front = state.getValue(FACING);
        BlockPos tower = pos.subtract(cell.cell().subtract(PadLayout.TOWER.controller).rotate(PadLayout.turn(front)));
        return level.isLoaded(tower) && level.getBlockEntity(tower) instanceof RocketTowerMachine machine && machine.walkSolid()
                ? cell.shape(front) : Shapes.empty();
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}

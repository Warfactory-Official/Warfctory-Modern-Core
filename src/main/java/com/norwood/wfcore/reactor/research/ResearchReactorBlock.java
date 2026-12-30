package com.norwood.wfcore.reactor.research;

import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import org.jetbrains.annotations.Nullable;

/** Foot of the reactor; two {@link ResearchReactorColumnBlock}s stand on it. */
public class ResearchReactorBlock extends MetaMachineBlock implements SimpleWaterloggedBlock {

    public ResearchReactorBlock(Properties properties, MachineDefinition definition) {
        super(properties, definition);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BlockStateProperties.WATERLOGGED);
    }

    static boolean wet(LevelAccessor level, BlockPos pos) {
        return level.getFluidState(pos).is(Fluids.WATER);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        for (int up = 1; up < ResearchReactorMachine.BLOCKS; up++) {
            if (context.getLevel().isOutsideBuildHeight(pos.above(up)) || !context.getLevel().getBlockState(pos.above(up)).canBeReplaced()) return null;
        }
        BlockState state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(BlockStateProperties.WATERLOGGED, wet(context.getLevel(), pos));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide || oldState.is(this)) return;
        for (int up = ResearchReactorMachine.BLOCKS - 1; up > 0; up--) {
            BlockPos at = pos.above(up);
            level.setBlockAndUpdate(at, ResearchReactorContent.COLUMN.getDefaultState()
                    .setValue(ResearchReactorColumnBlock.TOP, up == ResearchReactorMachine.BLOCKS - 1)
                    .setValue(BlockStateProperties.WATERLOGGED, wet(level, at)));
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(BlockStateProperties.WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        if (side == Direction.UP && !neighbour.is(ResearchReactorContent.COLUMN.get())) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, side, neighbour, level, pos, neighbourPos);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }
}

package com.norwood.wfcore.reactor.research;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shroud and drive head of the research reactor. */
public class ResearchReactorColumnBlock extends Block implements SimpleWaterloggedBlock {

    public static final BooleanProperty TOP = BooleanProperty.create("top");
    private static final VoxelShape SHROUD = box(1, 0, 1, 15, 16, 15), HEAD = box(1, 2, 1, 15, 15, 15);

    public ResearchReactorColumnBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TOP, false).setValue(BlockStateProperties.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TOP, BlockStateProperties.WATERLOGGED);
    }

    private static BlockPos foot(BlockState state, BlockPos pos) {
        return pos.below(state.getValue(TOP) ? 2 : 1);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(BlockStateProperties.WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        boolean top = state.getValue(TOP);
        boolean whole = switch (side) {
            case DOWN -> top ? neighbour.is(this) && !neighbour.getValue(TOP) : neighbour.getBlock() instanceof ResearchReactorBlock;
            case UP -> top || neighbour.is(this) && neighbour.getValue(TOP);
            default -> true;
        };
        return whole ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos foot = foot(state, pos);
        if (!level.isClientSide && player.isCreative() && level.getBlockState(foot).getBlock() instanceof ResearchReactorBlock) {
            level.setBlock(foot, level.getFluidState(foot).createLegacyBlock(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos foot = foot(state, pos);
        return level.getBlockState(foot).useItemOn(stack, level, player, hand, hit.withPosition(foot));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos foot = foot(state, pos);
        return level.getBlockState(foot).useWithoutItem(level, player, hit.withPosition(foot));
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return ResearchReactorContent.RESEARCH_REACTOR.asStack();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(TOP) ? HEAD : SHROUD;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }
}

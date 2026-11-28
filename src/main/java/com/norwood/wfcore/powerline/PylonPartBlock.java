package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Footprint cell; core = pos - (DX-2, DY, DZ-2). */
public class PylonPartBlock extends Block {

    public static final IntegerProperty DX = IntegerProperty.create("dx", 0, 4);
    public static final IntegerProperty DY = IntegerProperty.create("dy", 0, 13);
    public static final IntegerProperty DZ = IntegerProperty.create("dz", 0, 4);

    public PylonPartBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DX, DY, DZ);
    }

    BlockState pointing(BlockPos offset) {
        return defaultBlockState().setValue(DX, offset.getX() + 2).setValue(DY, offset.getY())
                .setValue(DZ, offset.getZ() + 2);
    }

    static BlockPos core(BlockState state, BlockPos pos) {
        return pos.offset(2 - state.getValue(DX), -state.getValue(DY), 2 - state.getValue(DZ));
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos core = core(state, pos);
        if (level.getBlockState(core).getBlock() instanceof PowerlineBlock) {
            if (player.isCreative() && level.getBlockEntity(core) instanceof PylonBlockEntity be) be.suppressDrops = true;
            level.destroyBlock(core, !player.isCreative(), player);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            BlockPos core = core(state, pos);
            if (level.getBlockState(core).getBlock() instanceof PowerlineBlock) level.destroyBlock(core, true);
        }
        super.onRemove(state, level, pos, newState, moved);
    }


    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos core = core(state, pos);
        if (!(level.getBlockState(core).getBlock() instanceof PowerlineBlock)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return PylonWiring.use(stack, level, core, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        BlockState core = level.getBlockState(core(state, pos));
        return core.getBlock() instanceof PowerlineBlock b ? b.shape(core) : Shapes.block();
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockPos core = core(state, pos);
        return level.getBlockState(core).getDestroyProgress(player, level, core);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(level.getBlockState(core(state, pos)).getBlock());
    }
}

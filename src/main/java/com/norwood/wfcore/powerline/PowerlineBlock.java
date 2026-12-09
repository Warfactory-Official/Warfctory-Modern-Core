package com.norwood.wfcore.powerline;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.List;

public abstract class PowerlineBlock extends Block implements EntityBlock {

    private static final VoxelShape POST = Block.box(4, 0, 4, 12, 16, 12);

    public final PylonKind kind;

    protected PowerlineBlock(Properties properties, PylonKind kind) {
        super(properties);
        this.kind = kind;
    }

    public abstract int yaw(BlockState state);

    public abstract Direction facing(BlockState state);

    VoxelShape shape(BlockState core) {
        return kind.shape == PylonKind.Shape.FULL ? Shapes.block() : POST;
    }

    List<BlockPos> footprint(BlockState state) {
        return kind.footprint(yaw(state));
    }

    @Nullable
    protected BlockState placeable(BlockPlaceContext ctx, BlockState state) {
        Level level = ctx.getLevel();
        for (BlockPos offset : footprint(state)) {
            BlockPos p = ctx.getClickedPos().offset(offset);
            if (level.isOutsideBuildHeight(p) || !level.getBlockState(p).canBeReplaced(ctx)) return null;
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        for (BlockPos offset : footprint(state)) {
            if (offset.equals(BlockPos.ZERO)) continue;
            level.setBlock(pos.offset(offset), PowerLines.PART.get().pointing(offset), Block.UPDATE_ALL);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (player.isCreative() && level.getBlockEntity(pos) instanceof PylonBlockEntity be) be.suppressDrops = true;
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof PylonBlockEntity be) be.disconnectAll();
            for (BlockPos offset : footprint(state)) {
                BlockPos p = pos.offset(offset);
                if (!offset.equals(BlockPos.ZERO) && level.getBlockState(p).getBlock() instanceof PylonPartBlock) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL);
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }


    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return PylonWiring.use(stack, level, pos, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shape(state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PylonBlockEntity(PowerLines.PYLON_BE.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide || type != PowerLines.PYLON_BE.get()) return null;
        return (l, p, s, be) -> PylonBlockEntity.serverTick(l, p, s, (PylonBlockEntity) be);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("wfcore.powerline.tooltip.nodes", kind.nodes())
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("wfcore.powerline.tooltip.height", (int) kind.height())
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(kind.grounded() ? "wfcore.powerline.tooltip.grounded"
                : "wfcore.powerline.tooltip.relay").withStyle(ChatFormatting.GRAY));
    }
}

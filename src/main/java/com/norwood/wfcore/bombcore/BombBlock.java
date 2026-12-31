package com.norwood.wfcore.bombcore;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Three blocks long. {@link #FACING} = nose, gauge side; the dial is at the tail. The block entity sits in the middle. */
public class BombBlock extends Block implements EntityBlock {

    public enum Stage implements StringRepresentable {

        EMPTY, TUNING, READY, ARMED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Part implements StringRepresentable {

        NOSE(1), MIDDLE(0), TAIL(-1);

        final int ahead;

        Part(int ahead) {
            this.ahead = ahead;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final VoxelShape ALONG_Z = box(1, 0, 0, 15, 22, 16);
    private static final VoxelShape ALONG_X = box(0, 0, 1, 16, 22, 15);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<Stage> STAGE = EnumProperty.create("stage", Stage.class);

    public BombBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(STAGE, Stage.EMPTY)
                .setValue(PART, Part.MIDDLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE, PART);
    }

    static BlockPos middle(BlockState state, BlockPos pos) {
        return pos.relative(state.getValue(FACING), -state.getValue(PART).ahead);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG_Z : ALONG_X;
    }

    /** Laid across the player's view: gauge to the left, dial to the right. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getCounterClockWise();
        for (Part part : Part.values()) {
            if (!context.getLevel().getBlockState(context.getClickedPos().relative(facing, part.ahead))
                    .canBeReplaced(context)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return level.getBlockState(middle(state, pos)).getOptionalValue(STAGE).orElse(Stage.EMPTY) == Stage.EMPTY ? super.getDestroyProgress(state, player, level, pos) : 0;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel server) {
            for (Part part : Part.values()) {
                if (part != Part.MIDDLE) {
                    level.setBlockAndUpdate(pos.relative(state.getValue(FACING), part.ahead), state.setValue(PART, part));
                }
            }
            BombLedger.get(server).open();
            CoreTraits core = stack.get(BombContent.CORE);
            if (core != null && level.getBlockEntity(pos) instanceof BombBlockEntity bomb) {
                bomb.ready(core, stack.getOrDefault(BombContent.QUALITY, 0F));
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide && !(player instanceof FakePlayer)
                && level.getBlockEntity(middle(state, pos)) instanceof BombBlockEntity bomb) {
            bomb.use(player, hit);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        boolean gone = !state.is(now.getBlock());
        if (gone && level.getBlockEntity(pos) instanceof BombBlockEntity bomb) {
            bomb.lost();
        }
        super.onRemove(state, level, pos, now, moved);
        if (gone) {
            BlockPos middle = middle(state, pos);
            for (Part part : Part.values()) {
                BlockPos other = middle.relative(state.getValue(FACING), part.ahead);
                BlockState there = level.getBlockState(other);
                if (there.is(this) && there.getValue(PART) == part && there.getValue(FACING) == state.getValue(FACING)) {
                    level.removeBlock(other, false);
                }
            }
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) != Part.MIDDLE ? null : new BombBlockEntity(BombContent.BOMB_BE.get(), pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || state.getValue(STAGE) == Stage.EMPTY ? null
                : (l, p, s, be) -> ((BombBlockEntity) be).tick();
    }
}

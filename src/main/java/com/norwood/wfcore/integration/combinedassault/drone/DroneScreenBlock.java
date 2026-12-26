package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.mojang.serialization.MapCodec;
import com.wf.wflib.cam.api.CameraChannels;
import com.wf.wflib.cam.api.CameraContent;
import org.jetbrains.annotations.Nullable;

/** Panel of a drone feed screen: touching panels of one plane that fill a rectangle are one picture. */
public class DroneScreenBlock extends BaseEntityBlock {

    public static final MapCodec<DroneScreenBlock> CODEC = simpleCodec(DroneScreenBlock::new);
    public static final int MAX_WIDTH = 16, MAX_HEIGHT = 9;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The picture goes on past this edge; LEFT / RIGHT as seen by the viewer. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right");
    public static final BooleanProperty UP = BlockStateProperties.UP, DOWN = BlockStateProperties.DOWN;

    private static final int SEARCH = 1024;
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
            Direction.NORTH, box(0, 0, 10, 16, 16, 16), Direction.SOUTH, box(0, 0, 0, 16, 16, 6),
            Direction.WEST, box(10, 0, 0, 16, 16, 16), Direction.EAST, box(0, 0, 0, 6, 16, 16)));

    public DroneScreenBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LEFT, false).setValue(RIGHT, false)
                .setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEFT, RIGHT, UP, DOWN);
    }

    static Direction right(BlockState state) {
        return state.getValue(FACING).getCounterClockWise();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState against = context.getLevel().getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        Direction facing = context.getClickedFace().getAxis().isHorizontal() && !against.is(this) ? context.getClickedFace() :
                context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, against.is(this) ? against.getValue(FACING) : facing);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this) && level instanceof ServerLevel server) {
            join(server, pos, state.getValue(FACING));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this) && level instanceof ServerLevel server) {
            Direction right = right(state);
            for (Direction side : new Direction[] { right, right.getOpposite(), Direction.UP, Direction.DOWN }) {
                join(server, pos.relative(side), state.getValue(FACING));
            }
        }
    }

    private boolean panel(ServerLevel level, BlockPos pos, Direction facing) {
        return level.isLoaded(pos) && level.getBlockState(pos) instanceof BlockState state && state.is(this) && state.getValue(FACING) == facing;
    }

    private void join(ServerLevel level, BlockPos from, Direction facing) {
        if (!panel(level, from, facing)) {
            return;
        }
        Direction right = facing.getCounterClockWise();
        Direction[] sides = { right, right.getOpposite(), Direction.UP, Direction.DOWN };
        Set<BlockPos> found = new LinkedHashSet<>(List.of(from));
        List<BlockPos> open = new ArrayList<>(found);
        int x0 = 0, x1 = 0, y0 = 0, y1 = 0;
        for (int i = 0; i < open.size() && found.size() < SEARCH; i++) {
            BlockPos at = open.get(i);
            BlockPos off = at.subtract(from);
            int x = off.getX() * right.getStepX() + off.getZ() * right.getStepZ();
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, off.getY());
            y1 = Math.max(y1, off.getY());
            for (Direction side : sides) {
                BlockPos next = at.relative(side);
                if (!found.contains(next) && panel(level, next, facing)) {
                    found.add(next);
                    open.add(next);
                }
            }
        }
        int width = x1 - x0 + 1, height = y1 - y0 + 1;
        boolean whole = found.size() == width * height && width <= MAX_WIDTH && height <= MAX_HEIGHT;
        BlockPos corner = from.relative(right, x0).above(y0);
        CameraChannels channels = CameraChannels.EMPTY;
        for (BlockPos at : found) {
            if (channels.isEmpty() && level.getBlockEntity(at) instanceof DroneScreenBlockEntity screen) {
                channels = screen.channels();
            }
        }
        for (BlockPos at : found) {
            BlockPos off = at.subtract(corner);
            int x = off.getX() * right.getStepX() + off.getZ() * right.getStepZ(), y = off.getY();
            level.setBlock(at, level.getBlockState(at).setValue(LEFT, whole && x > 0).setValue(RIGHT, whole && x < width - 1)
                    .setValue(DOWN, whole && y > 0).setValue(UP, whole && y < height - 1), UPDATE_CLIENTS);
            if (level.getBlockEntity(at) instanceof DroneScreenBlockEntity screen) {
                screen.join(whole ? corner : null, width, height, channels);
            }
        }
    }

    /** A PDA in hand: plain use raises it, sneak + use would skip the block. */
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getItemStack().has(CameraContent.CHANNELS.get()) &&
                event.getLevel().getBlockState(event.getPos()).getBlock() instanceof DroneScreenBlock) {
            event.setUseBlock(TriState.TRUE);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        CameraChannels channels = stack.get(CameraContent.CHANNELS.get());
        if (channels == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (leader(level, pos) instanceof DroneScreenBlockEntity screen && level instanceof ServerLevel server) {
            screen.tune(server, channels);
            say(player, channels.isEmpty() ? "empty" : "tuned", channels.size());
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            DroneScreenBlockEntity screen = leader(level, pos);
            if (screen == null) {
                say(player, "shape", MAX_WIDTH, MAX_HEIGHT);
            } else if (player.isShiftKeyDown()) {
                screen.tune(server, CameraChannels.EMPTY);
                say(player, "station");
            } else {
                screen.next(server);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void say(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("wfcore.drone_screen." + key, args), true);
    }

    @Nullable
    private static DroneScreenBlockEntity leader(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof DroneScreenBlockEntity part && part.corner() != null &&
                level.getBlockEntity(part.corner()) instanceof DroneScreenBlockEntity screen ? screen : null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DroneScreenBlockEntity(DroneBases.SCREEN_BE.get(), pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, DroneBases.SCREEN_BE.get(), (l, pos, s, screen) -> screen.tick((ServerLevel) l));
    }
}

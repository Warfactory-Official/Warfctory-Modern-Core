package com.norwood.wfcore.power.solaris;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

/** Turns with the sun so that its light falls on the tower it is linked to. */
public class MirrorBlock extends Block implements EntityBlock {

    /** Height of the glass over the block's floor. */
    public static final double GLASS = 0.98;
    private static final VoxelShape OUTLINE = box(1, 0, 1, 15, 16, 15), POST = box(3, 0, 3, 13, 14, 13);

    public MirrorBlock(Properties properties) {
        super(properties);
    }

    static Vec3 eye(BlockPos pos) {
        return pos.getBottomCenter().add(0, GLASS, 0);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return SolarisContent.MIRROR_BE.create(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return POST;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}

package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.EmptyFluidHandler;

import com.norwood.wfcore.pipeline.client.PipelinesClient;
import com.norwood.wfcore.span.SpanEnds;
import org.jetbrains.annotations.Nullable;

/** GT side = back face; binds to the pipe of its first span, unbinds when idle. */
public class PipeAnchorBlockEntity extends BlockEntity {

    private final End end = new End();

    public PipeAnchorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    PipeEnd end() {
        return end;
    }

    @Nullable
    public FluidPipeBlock pipe() {
        return end.pipe();
    }

    public int spanCount() {
        return end.spanCount();
    }

    Direction back() {
        return getBlockState().getValue(PipeAnchorBlock.FACING).getOpposite();
    }

    boolean shut() {
        return getBlockState().getValue(PipeAnchorBlock.SHUT);
    }

    @Nullable
    IFluidHandler capability(@Nullable Direction side) {
        if (side != null && side != back()) return null;
        IFluidHandler h = end.hostPort();
        return h == null ? EmptyFluidHandler.INSTANCE : h;
    }

    private final class End extends PipeEnd {

        @Override
        @Nullable
        Level level() {
            return level;
        }

        @Override
        BlockPos pos() {
            return worldPosition;
        }

        @Override
        boolean hostRemoved() {
            return isRemoved();
        }

        @Override
        @Nullable
        IFluidHandler hostSide() {
            Direction back = back();
            BlockPos at = worldPosition.relative(back);
            if (!SpanEnds.full(level, at)) return null;
            return level.getCapability(Capabilities.FluidHandler.BLOCK, at, back.getOpposite());
        }

        @Override
        boolean shut() {
            return PipeAnchorBlockEntity.this.shut();
        }

        @Override
        void removeHost() {
            level.removeBlock(worldPosition, false);
        }

        @Override
        void changed() {
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        @Override
        @Nullable
        FluidPipeBlock required() {
            return pipe();
        }

        @Override
        void rebound() {
            if (level != null) level.invalidateCapabilities(worldPosition);
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, PipeAnchorBlockEntity be) {
        be.end.tick(level);
    }

    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        if (level != null && level.isClientSide) PipelinesClient.refresh(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        end.index();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        end.unindex();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        end.unindex();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        end.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        end.load(tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        end.save(tag, null);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        super.onDataPacket(net, pkt, registries);
        if (level != null && level.isClientSide) PipelinesClient.refresh(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (level != null && level.isClientSide) PipelinesClient.refresh(this);
    }
}

package com.norwood.wfcore.pipeline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pipeline.client.PipeRunPreview;

/** Server -> client after every {@link PipeLinking#lay}: the player's run start, for the hologram. */
public record PendingRun(boolean active, BlockPos at, ResourceLocation pipe, int ticksLeft)
        implements CustomPacketPayload {

    static final PendingRun NONE = new PendingRun(false, BlockPos.ZERO, WFCore.id("none"), 0);

    public static final Type<PendingRun> TYPE = new Type<>(WFCore.id("pending_pipe_run"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PendingRun> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, PendingRun::active, BlockPos.STREAM_CODEC, PendingRun::at,
            ResourceLocation.STREAM_CODEC, PendingRun::pipe, ByteBufCodecs.VAR_INT, PendingRun::ticksLeft,
            PendingRun::new);

    @Override
    public Type<PendingRun> type() {
        return TYPE;
    }

    public static void handle(PendingRun msg, IPayloadContext ctx) {
        PipeRunPreview.set(ctx.player().level(), msg);
    }
}

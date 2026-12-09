package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.client.PylonWiringPreview;

/** Server -> client after every {@link PylonWiring#string}: the player's stringing start, for the hologram. */
public record PendingWire(boolean active, BlockPos core, int node, ResourceLocation wire, int ticksLeft)
        implements CustomPacketPayload {

    static final PendingWire NONE = new PendingWire(false, BlockPos.ZERO, 0, WFCore.id("none"), 0);

    public static final Type<PendingWire> TYPE = new Type<>(WFCore.id("pending_wire"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PendingWire> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, PendingWire::active, BlockPos.STREAM_CODEC, PendingWire::core,
            ByteBufCodecs.VAR_INT, PendingWire::node, ResourceLocation.STREAM_CODEC, PendingWire::wire,
            ByteBufCodecs.VAR_INT, PendingWire::ticksLeft, PendingWire::new);

    @Override
    public Type<PendingWire> type() {
        return TYPE;
    }

    public static void handle(PendingWire msg, IPayloadContext ctx) {
        PylonWiringPreview.set(ctx.player().level(), msg);
    }
}

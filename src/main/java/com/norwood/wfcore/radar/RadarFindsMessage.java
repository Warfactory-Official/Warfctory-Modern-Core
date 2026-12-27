package com.norwood.wfcore.radar;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.radar.client.RadarFindsClient;

import java.util.ArrayList;
import java.util.List;

/** Every find the receiver may see. */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record RadarFindsMessage(List<RadarFinds.Shown> finds) implements CustomPacketPayload {

    public static final Type<RadarFindsMessage> TYPE = new Type<>(WFCore.id("radar_finds"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RadarFindsMessage> STREAM_CODEC = StreamCodec.of(
            (buf, message) -> buf.writeCollection(message.finds, (out, find) -> find.write((RegistryFriendlyByteBuf) out)),
            buf -> new RadarFindsMessage(buf.readCollection(ArrayList::new,
                    in -> RadarFinds.Shown.read((RegistryFriendlyByteBuf) in))));

    @Override
    public Type<RadarFindsMessage> type() {
        return TYPE;
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC,
                (message, context) -> context.enqueueWork(() -> RadarFindsClient.accept(message.finds())));
    }
}

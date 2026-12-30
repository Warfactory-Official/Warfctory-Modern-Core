package com.norwood.wfcore.screen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** @param name translation key of the machine */
public record ScreenLink(GlobalPos at, String name) {

    public static final Codec<ScreenLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            GlobalPos.CODEC.fieldOf("at").forGetter(ScreenLink::at),
            Codec.STRING.fieldOf("name").forGetter(ScreenLink::name)).apply(instance, ScreenLink::new));
    public static final StreamCodec<ByteBuf, ScreenLink> STREAM_CODEC = StreamCodec.composite(
            GlobalPos.STREAM_CODEC, ScreenLink::at, ByteBufCodecs.STRING_UTF8, ScreenLink::name, ScreenLink::new);
}

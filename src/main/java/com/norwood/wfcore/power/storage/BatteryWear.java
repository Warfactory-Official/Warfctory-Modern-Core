package com.norwood.wfcore.power.storage;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;

/** {@code wear} in {@code [0, 1]}, 1 = dead; {@code refurbs} = times refurbished, each lowering the ceiling. */
public record BatteryWear(double wear, int refurbs) {

    public static final BatteryWear NONE = new BatteryWear(0, 0);

    public static final Codec<BatteryWear> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("wear").forGetter(BatteryWear::wear),
            Codec.INT.optionalFieldOf("refurbs", 0).forGetter(BatteryWear::refurbs))
            .apply(instance, BatteryWear::new));

    public static final StreamCodec<ByteBuf, BatteryWear> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, BatteryWear::wear, ByteBufCodecs.VAR_INT, BatteryWear::refurbs, BatteryWear::new);

    public BatteryWear plus(double added) {
        return new BatteryWear(Math.min(1, wear + added), refurbs);
    }

    public BatteryWear refurbished() {
        return new BatteryWear(0, refurbs + 1);
    }

    public boolean dead() {
        return wear >= 1;
    }
}

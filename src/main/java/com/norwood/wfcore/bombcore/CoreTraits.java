package com.norwood.wfcore.bombcore;

import java.util.SplittableRandom;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** {@code expires} = overworld game time. */
public record CoreTraits(UUID id, long seed, long expires) {

    public static final Codec<CoreTraits> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(CoreTraits::id),
            Codec.LONG.fieldOf("seed").forGetter(CoreTraits::seed),
            Codec.LONG.fieldOf("expires").forGetter(CoreTraits::expires)).apply(i, CoreTraits::new));
    public static final StreamCodec<ByteBuf, CoreTraits> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, CoreTraits::id, ByteBufCodecs.VAR_LONG, CoreTraits::seed,
            ByteBufCodecs.VAR_LONG, CoreTraits::expires, CoreTraits::new);

    private double roll(int trait) {
        SplittableRandom random = new SplittableRandom(seed);
        for (int i = 0; i < trait; i++) {
            random.nextDouble();
        }
        return random.nextDouble();
    }

    public double purity() {
        return 0.85 + 0.3 * roll(0);
    }

    public double instability() {
        return 0.6 + 0.8 * roll(1);
    }

    /** Dial setting wanted at {@code clock} ticks of attended tuning, 2..98. */
    public double wanted(int clock) {
        double slow = 2 * Math.PI * (roll(2) + clock * instability() / 12_000.0);
        double fast = 2 * Math.PI * (roll(3) + clock * instability() / 4_800.0);
        return 50 + 30 * Math.sin(slow) + 18 * Math.sin(fast);
    }
}

package com.norwood.wfcore.reactor;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.norwood.wfcore.common.data.WFDataComponents;
import io.netty.buffer.ByteBuf;

/** Wear of one fuel item. {@code burnup}: 0 fresh, 1 spent. {@code xenon}: 0 to 1. Temperatures in °C. */
public record ReactorFuelState(double burnup, double xenon, double coreHeat, double skinHeat) {

    public static final ReactorFuelState FRESH = new ReactorFuelState(0, 0, 20, 20);

    public static final Codec<ReactorFuelState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("burnup").forGetter(ReactorFuelState::burnup),
            Codec.DOUBLE.fieldOf("xenon").forGetter(ReactorFuelState::xenon),
            Codec.DOUBLE.fieldOf("core_heat").forGetter(ReactorFuelState::coreHeat),
            Codec.DOUBLE.fieldOf("skin_heat").forGetter(ReactorFuelState::skinHeat)).apply(i, ReactorFuelState::new));

    public static final StreamCodec<ByteBuf, ReactorFuelState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, ReactorFuelState::burnup,
            ByteBufCodecs.DOUBLE, ReactorFuelState::xenon,
            ByteBufCodecs.DOUBLE, ReactorFuelState::coreHeat,
            ByteBufCodecs.DOUBLE, ReactorFuelState::skinHeat,
            ReactorFuelState::new);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ReactorFuelState>> COMPONENT =
            WFDataComponents.DATA_COMPONENTS.registerComponentType("reactor_fuel",
                    b -> b.persistent(CODEC).networkSynchronized(STREAM_CODEC));

    public static ReactorFuelState of(ItemStack stack) {
        return stack.getOrDefault(COMPONENT.get(), FRESH);
    }

    public void write(ItemStack stack) {
        stack.set(COMPONENT.get(), this);
    }

    static void init() {}
}

package com.norwood.wfcore.powerline;

import com.norwood.wfcore.common.data.WFItems;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/** AC overhead conductors. Throughput = flat EU/t, no voltage loss. */
public enum ACConductor implements Wire {

    GALVANIZED_STEEL("galvanized_steel", 4096, 1.10f, 55f, 1.0f, 0.050f, 0x9AA3A8),
    ACSR("acsr", 16384, 1.00f, 90f, 1.25f, 0.055f, 0xB8BEC2),
    AAAC("aaac", 32768, 0.75f, 100f, 1.5f, 0.055f, 0xD0D6DA),
    INVAR_CORE("invar_core", 65536, 0.95f, 170f, 1.75f, 0.060f, 0xC4B896),
    ACCC("accc", 131072, 0.85f, 280f, 2.0f, 0.060f, 0x3A3F44);

    public static final ACConductor[] VALUES = values();

    public final String id;
    public final long throughput;
    private final float weight, strength, clearance, radius;
    private final int rgb;

    ACConductor(String id, long throughput, float weight, float strength, float clearance, float radius, int rgb) {
        this.id = id;
        this.throughput = throughput;
        this.weight = weight;
        this.strength = strength;
        this.clearance = clearance;
        this.radius = radius;
        this.rgb = 0xFF000000 | rgb;
    }

    public int tier() {
        return ordinal() + 1;
    }

    @Override
    public Item item() {
        return WFItems.AC_CONDUCTORS[ordinal()].get();
    }

    @Override
    public boolean ac() {
        return true;
    }

    @Override
    public boolean insulated() {
        return false;
    }

    @Override
    public float radius() {
        return radius;
    }

    @Override
    public int rgb() {
        return rgb;
    }

    @Override
    public float weight() {
        return weight;
    }

    @Override
    public float strength() {
        return strength;
    }

    @Override
    public float clearance() {
        return clearance;
    }

    @Override
    public Component label() {
        return item().getDescription();
    }
}

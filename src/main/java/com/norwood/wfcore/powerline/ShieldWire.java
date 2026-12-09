package com.norwood.wfcore.powerline;

import com.norwood.wfcore.common.data.WFItems;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/** Bare steel strung between pylon tops; carries no power. */
public enum ShieldWire implements Wire {

    INSTANCE;

    @Override
    public Item item() {
        return WFItems.SHIELD_WIRE.get();
    }

    @Override
    public boolean ac() {
        return false;
    }

    @Override
    public boolean insulated() {
        return false;
    }

    @Override
    public float radius() {
        return 0.04f;
    }

    @Override
    public int rgb() {
        return 0xFF7C858B;
    }

    @Override
    public float weight() {
        return 0.9f;
    }

    @Override
    public float strength() {
        return 100f;
    }

    @Override
    public float clearance() {
        return 0.5f;
    }

    @Override
    public Component label() {
        return item().getDescription();
    }
}

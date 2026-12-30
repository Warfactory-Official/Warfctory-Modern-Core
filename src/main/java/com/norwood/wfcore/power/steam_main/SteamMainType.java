package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.pipenet.IPipeType;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import com.norwood.wfcore.WFCore;

public enum SteamMainType implements IPipeType<SteamMainProperties>, StringRepresentable {

    NORMAL;

    public static final ResourceLocation TYPE_ID = WFCore.id("steam_main");

    @Override
    public float getThickness() {
        return 0.5F;
    }

    @Override
    public SteamMainProperties modifyProperties(SteamMainProperties base) {
        return base;
    }

    @Override
    public boolean isPaintable() {
        return true;
    }

    @Override
    public ResourceLocation type() {
        return TYPE_ID;
    }

    @Override
    public String getSerializedName() {
        return "normal";
    }
}

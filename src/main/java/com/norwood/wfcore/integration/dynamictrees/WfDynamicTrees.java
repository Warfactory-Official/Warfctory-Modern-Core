package com.norwood.wfcore.integration.dynamictrees;

import net.neoforged.bus.api.IEventBus;

import com.dtteam.dynamictrees.registry.NeoForgeRegistryHandler;

import com.norwood.wfcore.WFCore;

/** Only loadable with {@code dynamictrees} present. */
public final class WfDynamicTrees {

    private WfDynamicTrees() {}

    /** The species in {@code trees/wfcore} get their branch, leaves, sapling and seed registered through this. */
    public static void install(IEventBus modBus) {
        NeoForgeRegistryHandler.setup(WFCore.MOD_ID, modBus);
    }
}

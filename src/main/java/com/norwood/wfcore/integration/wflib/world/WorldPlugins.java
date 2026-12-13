package com.norwood.wfcore.integration.wflib.world;

import com.gregtechceu.gtceu.common.block.SurfaceRockBlock;
import com.wf.wflib.world.api.AllocationExtensions;
import com.wf.wflib.world.api.AllocationSystems;
import com.wf.wflib.world.api.ResourceGenerators;
import com.wf.wflib.world.api.RoadClearing;

import com.norwood.wfcore.WFCore;

import net.minecraft.resources.ResourceLocation;

/** wfcore's ore distribution on wflib's world system. */
public final class WorldPlugins {

    private WorldPlugins() {}

    public static void install() {
        AllocationSystems.register(GtAllocationSystems.ORE_VEIN);
        AllocationSystems.register(GtAllocationSystems.BEDROCK_FLUID);
        AllocationSystems.register(GtAllocationSystems.BEDROCK_ORE);
        AllocationSystems.register(GtAllocationSystems.DEPOSIT);
        AllocationExtensions.register(DepositAllocation.NODES);
        AllocationExtensions.register(DepositAllocation.REGIONS);
        ResourceGenerators.register(ResourceLocation.fromNamespaceAndPath(WFCore.MOD_ID, "econ"), new EconGenerator());
        // GT ore indicators land after the road (TAIL of applyBiomeDecoration).
        RoadClearing.EXTRA.set(WFCore.MOD_ID, s -> s.getBlock() instanceof SurfaceRockBlock);
    }
}

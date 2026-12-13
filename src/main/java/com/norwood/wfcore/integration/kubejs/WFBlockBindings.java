package com.norwood.wfcore.integration.kubejs;

import net.minecraft.resources.ResourceLocation;

import com.wf.wflib.resistance.api.BlockResistances;

/**
 * KubeJS {@code WFBlocks} (startup scripts). Needs wflib system {@code resistance}; applied after its global clamp.
 *
 * <pre>{@code
 * WFBlocks.setResistance('minecraft:cobblestone', 60)
 * }</pre>
 */
public class WFBlockBindings {

    public void setResistance(String blockId, float resistance) {
        ResourceLocation id = ResourceLocation.tryParse(blockId);
        if (id == null) throw new IllegalArgumentException("Invalid block id: " + blockId);
        BlockResistances.set(id, resistance);
    }
}

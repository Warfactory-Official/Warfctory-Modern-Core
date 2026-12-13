package com.norwood.wfcore.common.data;

import com.gregtechceu.gtceu.api.registry.registrate.entry.TagPrefixEntry;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

import com.wf.wflib.world.api.Deeprock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import com.norwood.wfcore.WFCore;

/** GT ore stone types. Must exist before GT's ore-block generation (BLOCK RegisterEvent, LOW): call at construction. */
public final class WFOres {

    // Hosted by veins of GT's deepslate layer: deeprock is in #minecraft:deepslate_ore_replaceables.
    public static final TagPrefixEntry oreDeeprock = WFCore.WF_MACHINES
            .oreTagPrefix("deeprock", BlockTags.MINEABLE_WITH_PICKAXE)
            .lang("Deeprock %s Ore")
            .registerOre(WFOres::deeprock, () -> GTMaterials.Deepslate.value(),
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).requiresCorrectToolForDrops()
                            .strength(Deeprock.HARDNESS, Deeprock.RESISTANCE)
                            .sound(SoundType.DEEPSLATE),
                    Deeprock.BLOCK.getId().withPrefix("block/"), false, false, true)
            .register();

    private WFOres() {}

    public static void init() {}

    // gtceu registers its ore blocks before deeprock exists: GT reads AIR as "not yet registered".
    private static BlockState deeprock() {
        return Deeprock.BLOCK.isBound() ? Deeprock.BLOCK.get().defaultBlockState() : Blocks.AIR.defaultBlockState();
    }
}

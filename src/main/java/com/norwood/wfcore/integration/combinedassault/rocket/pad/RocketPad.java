package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.wf.combinedassault.rail.RailContent;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.abilities;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.air;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.any;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.blocks;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.controller;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.frames;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Launch site: pad, service tower on its deck, lightning masts about it. */
public final class RocketPad {

    public static MachineEntry<MultiblockMachineDefinition> PAD, TOWER, MAST;
    public static BlockEntry<WalkwayBlock> WALKWAY;

    private RocketPad() {}

    public static void init() {
        WALKWAY = WF_MACHINES.block("rocket_walkway", WalkwayBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> BlockBehaviour.Properties.of().noOcclusion().dynamicShape().replaceable().noLootTable()
                        .isSuffocating((s, l, at) -> false).isViewBlocking((s, l, at) -> false))
                .register();
        for (WalkCell cell : WalkCell.ALL) {
            PadLayout.TOWER.walk(cell.cell());
        }
        PAD = WF_MACHINES.multiblock("rocket_pad_complex", RocketPadMachine::new)
                .langValue("Rocket Launch Pad")
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(() -> WFBlocks.CONCRETE_BASE.get())
                .tooltips(Component.translatable("wfcore.machine.rocket_pad_complex.tooltip"))
                .pattern(RocketPad::pad)
                .workableCasingModel(WFCore.id("block/casings/concrete_base"), WFCore.id("block/multiblock/rocket_pad_complex"))
                .register();
        TOWER = WF_MACHINES.multiblock("rocket_service_tower", RocketTowerMachine::new)
                .langValue("Rocket Service Tower")
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(() -> WFBlocks.GALVANIZED_STEEL_CASING.get())
                .tooltips(Component.translatable("wfcore.machine.rocket_service_tower.tooltip"))
                .pattern(RocketPad::tower)
                .workableCasingModel(WFCore.id("block/casings/galvanized_steel_casing"), WFCore.id("block/multiblock/rocket_service_tower"))
                .register();
        MAST = WF_MACHINES.multiblock("rocket_lightning_mast", MultiblockControllerMachine::new)
                .langValue("Lightning Mast")
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(() -> WFBlocks.CONCRETE_BASE.get())
                .tooltips(Component.translatable("wfcore.machine.rocket_lightning_mast.tooltip"))
                .pattern(RocketPad::mast)
                .workableCasingModel(WFCore.id("block/casings/concrete_base"), WFCore.id("block/multiblock/rocket_lightning_mast"))
                .register();
    }

    private static MultiblockPatternBuilder builder(PadLayout layout) {
        var builder = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
        for (String[] slice : layout.slices()) {
            builder.slice(slice);
        }
        return builder.where(PadLayout.ANY, any()).where(PadLayout.AIR, air());
    }

    private static IBlockPattern pad(MultiblockMachineDefinition definition) {
        PadLayout at = PadLayout.PAD;
        return builder(at)
                .where(at.role("controller"), controller(blocks(definition.getBlock())))
                .where(at.role("concrete"), blocks(WFBlocks.CONCRETE_BASE.get()))
                .where(at.role("casing"), blocks(WFBlocks.GALVANIZED_STEEL_CASING.get()))
                .where(at.role("masked"), blocks(WFBlocks.GALVANIZED_STEEL_CASING.get()))
                .where(at.role("pillar"), blocks(WFBlocks.REINFORCED_STAINLESS_CASING.get()))
                .where(at.role("deflector_casing"), blocks(WFBlocks.REINFORCED_STAINLESS_CASING.get()))
                .where(at.role("fence"), blocks(Blocks.IRON_BARS))
                .where(at.role("track_bed"), air().or(blocks(RailContent.TRACK.get())))
                .where(at.role("energy_hatch"), abilities(PartAbility.INPUT_ENERGY))
                .where(at.role("fluid_hatch_kerosene"), abilities(PartAbility.IMPORT_FLUIDS))
                .where(at.role("fluid_hatch_liquid_oxygen"), abilities(PartAbility.IMPORT_FLUIDS))
                .build();
    }

    private static IBlockPattern tower(MultiblockMachineDefinition definition) {
        PadLayout at = PadLayout.TOWER;
        return builder(at)
                .where(at.role("controller"), controller(blocks(definition.getBlock())))
                .where(at.role("frame"), frames(WFMaterials.GalvanizedSteel))
                .where(at.role("fence"), blocks(Blocks.IRON_BARS))
                .where(at.role("tower_floor"), blocks(GTBlocks.CASING_GRATE.get()))
                .where(at.role("stair_ascending_north"), blocks(STAIR))
                .where(at.role("stair_ascending_south"), blocks(STAIR))
                .where(at.role("stair_ascending_west"), blocks(STAIR))
                .where(at.role("stair_ascending_east"), blocks(STAIR))
                .where(at.role("energy_hatch"), abilities(PartAbility.INPUT_ENERGY))
                .where(PadLayout.WALK, air().or(blocks(WALKWAY.get())))
                .build();
    }

    static final Block STAIR = Blocks.POLISHED_ANDESITE_STAIRS;

    private static IBlockPattern mast(MultiblockMachineDefinition definition) {
        PadLayout at = PadLayout.MAST;
        return builder(at)
                .where(at.role("controller"), controller(blocks(definition.getBlock())))
                .where(at.role("concrete"), blocks(WFBlocks.CONCRETE_BASE.get()))
                .where(at.role("frame"), frames(WFMaterials.GalvanizedSteel))
                .where(at.role("energy_hatch"), abilities(PartAbility.INPUT_ENERGY))
                .build();
    }
}

package com.norwood.wfcore.power.solaris;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class SolarisGameTest {

    private static final String BATCH = "solaris";
    private static final BlockPos BASE = new BlockPos(8, 2, 8);
    private static final int NOON = 6_000, MIDNIGHT = 18_000;

    private static SolarisMachine tower(GameTestHelper helper, int layers, Block coil) {
        BlockState casing = GTBlocks.CASING_INVAR_HEATPROOF.get().defaultBlockState();
        SolarisMachine tower = ReactorTestRig.build(helper, BASE, SolarisMachine.class, SolarisShape.slices(layers),
                Map.of('S', SolarisContent.FURNACE.getBlock().defaultBlockState(), 'X', casing, 'H', casing, 'P', WFBlocks.SOLAR_PANEL_CASING.get().defaultBlockState(),
                        'C', coil.defaultBlockState(), 'G', GTBlocks.CASING_TEMPERED_GLASS.get().defaultBlockState()),
                Map.of('X', List.of(GTMachines.ENERGY_INPUT_HATCH[GTValues.HV].getBlock().defaultBlockState(), GTMachines.ITEM_IMPORT_BUS[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.ITEM_EXPORT_BUS[GTValues.HV].getBlock().defaultBlockState(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
        helper.assertTrue(tower.isFormed(), "not formed");
        helper.assertTrue(tower.layers() == layers, "counts " + tower.layers() + " layers");
        return tower;
    }

    /** In rows in front of the tower, nearest first. */
    private static void mirrors(GameTestHelper helper, SolarisMachine tower, int count) {
        BlockPos first = tower.getBlockPos().below();
        for (int i = 0; i < count; i++) {
            BlockPos at = first.offset(i % 9 - 4, 0, -2 - i / 9);
            helper.getLevel().setBlockAndUpdate(at, SolarisContent.MIRROR.get().defaultBlockState());
            ((MirrorBlockEntity) helper.getLevel().getBlockEntity(at)).aim(tower.getBlockPos());
            SolarisMachine.Link link = tower.link(at);
            helper.assertTrue(link == SolarisMachine.Link.LINKED, i + ": " + link);
        }
    }

    private static void feed(SolarisMachine tower, ItemStack... stacks) {
        for (var part : tower.getParts()) {
            if (part instanceof ItemBusPartMachine bus && bus.getInventory().getHandlerIO().support(com.gregtechceu.gtceu.api.capability.recipe.IO.IN)) {
                for (int i = 0; i < stacks.length; i++) bus.getInventory().setStackInSlot(i, stacks[i]);
            }
        }
    }

    private static int made(SolarisMachine tower, ItemStack like) {
        int count = 0;
        for (var part : tower.getParts()) {
            if (!(part instanceof ItemBusPartMachine bus) || !bus.getInventory().getHandlerIO().support(com.gregtechceu.gtceu.api.capability.recipe.IO.OUT)) continue;
            for (int i = 0; i < bus.getInventory().getSlots(); i++) if (ItemStack.isSameItem(bus.getInventory().getStackInSlot(i), like)) count += bus.getInventory().getStackInSlot(i).getCount();
        }
        return count;
    }

    private static void power(GameTestHelper helper, SolarisMachine tower) {
        helper.onEachTick(() -> tower.getParts().forEach(part -> {
            if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.setEnergyStored(hatch.energyContainer.getEnergyCapacity());
        }));
    }

    private static ItemStack dust(int count) {
        return ChemicalHelper.get(TagPrefix.dust, GTMaterials.Aluminium, count);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_noon", timeoutTicks = 200)
    public static void eightMirrorsMakeThreeRecipesForThePriceOfOne(GameTestHelper helper) {
        helper.setDayTime(NOON);
        SolarisMachine tower = tower(helper, 8, GTBlocks.COIL_CUPRONICKEL.get());
        mirrors(helper, tower, 8);
        power(helper, tower);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(tower.beamCount() == 8, "light of " + tower.beamCount());
            helper.assertTrue(tower.runs() == 3 && tower.loss() == 0, "runs " + tower.runs() + ", loss " + tower.loss());
            feed(tower, dust(64), IntCircuitBehaviour.stack(1));
        });
        helper.runAfterDelay(60, () -> {
            var recipe = tower.getRecipeLogic().getLastRecipe();
            helper.assertTrue(recipe != null && recipe.parallels == 3, "batch " + recipe);
            helper.assertTrue(recipe.getInputEUt().getTotalEU() <= GTValues.V[GTValues.HV], "costs " + recipe.getInputEUt());
            helper.assertTrue(tower.readout(SolarisMachine.STATE) == SolarisMachine.SMELTING, "state " + tower.readout(SolarisMachine.STATE));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_night", timeoutTicks = 200)
    public static void atNightItIsAPlainFurnace(GameTestHelper helper) {
        helper.setDayTime(MIDNIGHT);
        SolarisMachine tower = tower(helper, 8, GTBlocks.COIL_CUPRONICKEL.get());
        mirrors(helper, tower, 8);
        power(helper, tower);
        feed(tower, dust(64), IntCircuitBehaviour.stack(1));
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(tower.beamCount() == 0 && tower.runs() == 1, "runs " + tower.runs());
            var recipe = tower.getRecipeLogic().getLastRecipe();
            helper.assertTrue(recipe != null && recipe.parallels == 1 && tower.getRecipeLogic().getProgress() > 30, "not running");
            helper.setDayTime(NOON);
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_noon", timeoutTicks = 200)
    public static void aWallShadesAndFarMirrorsAreRefused(GameTestHelper helper) {
        helper.setDayTime(NOON);
        SolarisMachine tower = tower(helper, 4, GTBlocks.COIL_CUPRONICKEL.get());
        mirrors(helper, tower, 2);
        BlockPos foot = tower.getBlockPos().below();
        helper.assertTrue(tower.link(foot.offset(0, 0, -20)) == SolarisMachine.Link.TOO_FAR, "reaches too far");
        helper.assertTrue(tower.reaches(foot.offset(0, 0, -4)), "does not reach");
        BlockPos cover = foot.offset(-4, 1, -2);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(tower.beamCount() == 2, "light of " + tower.beamCount());
            helper.getLevel().setBlockAndUpdate(cover, Blocks.STONE.defaultBlockState());
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(tower.beamCount() == 1, "shaded: light of " + tower.beamCount());
            helper.getLevel().removeBlock(foot.offset(-3, 0, -2), false);
        });
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(tower.linked() == 1 && tower.beamCount() == 0, tower.linked() + " linked, light of " + tower.beamCount());
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_noon", timeoutTicks = 1600)
    public static void moreLightThanTheCoilsTakeBurnsMetal(GameTestHelper helper) {
        helper.setDayTime(NOON);
        double most = SolarisContent.MOST_LOSS.get();
        SolarisMachine tower = tower(helper, 4, GTBlocks.COIL_CUPRONICKEL.get());
        mirrors(helper, tower, 6);
        power(helper, tower);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(tower.limit() == 4 && Math.abs(tower.loss() - most) < 1e-9, "takes " + tower.limit() + ", loss " + tower.loss());
            feed(tower, dust(64), IntCircuitBehaviour.stack(1));
        });
        helper.succeedWhen(() -> {
            int ingots = made(tower, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Aluminium)), ash = made(tower, ChemicalHelper.get(TagPrefix.dustSmall, GTMaterials.Aluminium));
            helper.assertTrue(ingots > 0, "nothing made");
            helper.assertTrue(ash > 0, "nothing burnt of " + ingots);
        });
    }
}

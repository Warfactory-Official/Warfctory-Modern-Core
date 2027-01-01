package com.norwood.wfcore.wood;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
import com.gregtechceu.gtceu.common.machine.multiblock.primitive.CharcoalPileIgniterMachine;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Vanilla spruce, birch, oak = light, medium, dense in the {@code wflib} density tags. */
@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class WoodGameTest {

    private static final BlockPos CONTROLLER = new BlockPos(3, 5, 3);

    @GameTest(template = ReactorTestRig.ARENA, batch = "wood_charcoal_pile", timeoutTicks = 100)
    public static void pileCharsByDensity(GameTestHelper helper) {
        requireDensityTags(helper);
        BlockPos controller = helper.absolutePos(CONTROLLER);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = -4; y <= 0; y++) {
                    boolean wall = y == 0 || Math.abs(x) == 2 || Math.abs(z) == 2;
                    BlockState state = y == -4 ? Blocks.BRICKS.defaultBlockState()
                            : wall ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    helper.getLevel().setBlockAndUpdate(controller.offset(x, y, z), state);
                }
            }
        }
        BlockPos light = controller.offset(-1, -2, 0);
        BlockPos medium = controller.offset(0, -2, 0);
        BlockPos dense = controller.offset(1, -2, 0);
        helper.getLevel().setBlockAndUpdate(light, Blocks.SPRUCE_LOG.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(medium, Blocks.BIRCH_LOG.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(dense, Blocks.OAK_LOG.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(controller, GTMultiMachines.CHARCOAL_PILE_IGNITER.getBlock()
                .defaultBlockState());

        var pile = (CharcoalPileIgniterMachine) helper.getLevel().getBlockEntity(controller);
        pile.checkAndFormStructure();
        helper.assertTrue(pile.isFormed(), "not formed: " + ReactorTestRig.faults(pile));
        pile.convertLogBlocks();

        expect(helper, light, CharcoalBlocks.LIGHT_BRITTLE_CHARCOAL.get());
        expect(helper, medium, GTBlocks.BRITTLE_CHARCOAL.get());
        expect(helper, dense, CharcoalBlocks.DENSE_BRITTLE_CHARCOAL.get());
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "wood_pyrolyse", timeoutTicks = 100)
    public static void pyrolyseYieldsByDensity(GameTestHelper helper) {
        requireDensityTags(helper);
        var yields = Map.of(Items.SPRUCE_LOG, 14, Items.BIRCH_LOG, 17, Items.OAK_LOG, 20,
                RubberSpecies.PANAMA_RUBBER.log.asItem(), 17);
        yields.forEach((log, charcoal) -> {
            Set<GTRecipe> found = new LinkedHashSet<>();
            List<Object> inputs = new ArrayList<>(List.of(new ItemStack(log, 16), IntCircuitBehaviour.stack(5)));
            GTRecipeTypes.PYROLYSE_RECIPES.get().db().find(Map.of(ItemRecipeCapability.CAP, inputs), recipe -> {
                found.add(recipe);
                return false;
            });
            helper.assertTrue(found.size() == 1, log + ": " + found.stream().map(r -> r.id.toString()).toList());
            int out = RecipeHelper.getOutputItems(found.iterator().next()).getFirst().getCount();
            helper.assertTrue(out == charcoal, log + ": " + out + " charcoal");
        });
        helper.succeed();
    }

    private static void requireDensityTags(GameTestHelper helper) {
        helper.assertTrue(Blocks.SPRUCE_LOG.defaultBlockState().is(WoodTier.LIGHT_BLOCKS)
                && Blocks.OAK_LOG.defaultBlockState().is(WoodTier.DENSE_BLOCKS), "wflib without density tags");
    }

    private static void expect(GameTestHelper helper, BlockPos pos, Block block) {
        BlockState state = helper.getLevel().getBlockState(pos);
        helper.assertTrue(state.is(block), "expected " + block + ", got " + state);
    }
}

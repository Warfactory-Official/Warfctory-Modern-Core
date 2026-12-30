package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.machine.ACHatchPartMachine;
import com.norwood.wfcore.power.grid.FlowMeter;

import java.util.List;
import java.util.function.BiFunction;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class LineBushingGameTest {

    private static final String ARENA = AcPowerGameTest.ARENA;

    private static void facing(GameTestHelper h, BlockPos pos, Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
        } else {
            state = state.setValue(BlockStateProperties.FACING, front);
        }
        h.setBlock(pos, state);
    }

    private static PylonBlockEntity bushing(GameTestHelper h, BlockPos on) {
        BlockPos pos = on.above();
        facing(h, pos, PowerLines.PYLONS.get(PylonKind.LINE_BUSHING).get(), Direction.UP);
        return (PylonBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
    }

    /**
     * 3x3x3 round a centre, controller in the middle of the north face; {@code part} returns the block of a cell or null
     * for the casing.
     */
    private static MultiblockControllerMachine cube(GameTestHelper h, BlockPos centre, Block controller, Block casing,
                                                   BiFunction<Integer, BlockPos, Boolean> place) {
        BlockPos at = centre.north();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    BlockPos pos = centre.offset(x, y, z);
                    if (!pos.equals(at) && !place.apply(y, pos)) h.setBlock(pos, casing);
                }
            }
        }
        facing(h, at, controller, Direction.NORTH);
        MultiblockControllerMachine machine = (MultiblockControllerMachine) h.getBlockEntity(at);
        machine.checkAndFormStructure();
        return machine;
    }

    private static IEnergyContainer energy(GameTestHelper h, BlockPos pos, Direction side) {
        return PowerLineGameTest.energy(h, h.absolutePos(pos), side);
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void acLineEndsOnALargeTransformer(GameTestHelper h) {
        BlockPos centre = new BlockPos(13, 2, 4);
        BlockPos in = centre.above(), out = centre.east();
        MultiblockControllerMachine transformer = cube(h, centre, WFMachines.LARGE_TRANSFORMER.getBlock(),
                WFBlocks.ALUMINIUM_SHEET_CASING.get(), (y, pos) -> {
                    if (pos.equals(in)) {
                        facing(h, pos, WFMachines.AC_INPUT_HATCH.getBlock(), Direction.UP);
                    } else if (pos.equals(out)) {
                        facing(h, pos, GTMachines.ENERGY_OUTPUT_HATCH[GTValues.MV].getBlock(), Direction.EAST);
                    } else if (pos.equals(centre.west())) {
                        facing(h, pos, GTMachines.ENERGY_INPUT_HATCH[GTValues.MV].getBlock(), Direction.WEST);
                    } else {
                        return false;
                    }
                    return true;
                });
        h.assertTrue(transformer.isFormed(), "not formed");
        PylonBlockEntity pole = PowerLineGameTest.pylon(h, 4, 1, 4, PylonKind.PYLON_WOOD);
        ACHatchPartMachine source = AcPowerGameTest.hatch(h, 3, 1, 4, true, Direction.EAST);
        PylonBlockEntity end = bushing(h, in);
        Wire wire = ACConductor.ACSR;
        h.assertTrue(PylonWiring.validate(pole, 0, end, 0, wire) == null,
                "refused: " + PylonWiring.validate(pole, 0, end, 0, wire));
        AcPowerGameTest.linkAc(pole, 0, end, 0, ACConductor.ACSR);
        h.runAfterDelay(2, () -> h.assertTrue(source.pushAC(1000, false) == 1000, "line took nothing"));
        h.runAfterDelay(8, () -> {
            long stored = energy(h, out, Direction.EAST).getEnergyStored();
            h.assertTrue(stored > 900, "converted " + stored);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void linesRunIntoAndOutOfAnActiveTransformer(GameTestHelper h) {
        BlockPos centre = new BlockPos(9, 2, 6);
        BlockPos in = centre.offset(-1, 1, 0), out = centre.offset(1, 1, 0);
        MultiblockControllerMachine transformer = cube(h, centre, GTMultiMachines.ACTIVE_TRANSFORMER.getBlock(),
                GTBlocks.HIGH_POWER_CASING.get(), (y, pos) -> {
                    if (pos.equals(in)) {
                        facing(h, pos, GTMachines.ENERGY_INPUT_HATCH[GTValues.LuV].getBlock(), Direction.UP);
                    } else if (pos.equals(out)) {
                        facing(h, pos, GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LuV].getBlock(), Direction.UP);
                    } else if (pos.equals(centre)) {
                        h.setBlock(pos, GTBlocks.SUPERCONDUCTING_COIL.get());
                    } else {
                        return false;
                    }
                    return true;
                });
        h.assertTrue(transformer.isFormed(), "not formed");

        PylonBlockEntity feed = PowerLineGameTest.pylon(h, 2, 1, 6, PylonKind.PYLON_WOOD);
        PylonBlockEntity load = PowerLineGameTest.pylon(h, 17, 1, 6, PylonKind.PYLON_WOOD);
        BlockPos sink = new BlockPos(18, 1, 6);
        facing(h, sink, GTMachines.ENERGY_INPUT_HATCH[GTValues.LuV].getBlock(), Direction.WEST);
        Wire.Dc wire = new Wire.Dc((CableBlock) PowerLineGameTest.gt("niobium_titanium_single_cable"));
        for (PylonBlockEntity[] run : List.of(new PylonBlockEntity[] { feed, bushing(h, in) },
                new PylonBlockEntity[] { bushing(h, out), load })) {
            h.assertTrue(PylonWiring.validate(run[0], 0, run[1], 0, wire) == null,
                    "refused: " + PylonWiring.validate(run[0], 0, run[1], 0, wire));
            PylonWiring.link(run[0], 0, run[1], 0, wire, PylonWiring.length(run[0], 0, run[1], 0));
        }
        h.onEachTick(() -> energy(h, new BlockPos(2, 1, 6), Direction.WEST)
                .acceptEnergyFromNetwork(Direction.WEST, GTValues.V[GTValues.LuV], 1));
        h.succeedWhen(() -> {
            long stored = energy(h, sink, Direction.WEST).getEnergyStored();
            h.assertTrue(stored > GTValues.V[GTValues.IV], "came through: " + stored);
            h.assertTrue(((FlowMeter) transformer).wfcore$load() > 0, "no load shown");
        });
    }

    @GameTest(template = ARENA)
    public static void theLargeTransformerIsBuiltAtMv(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        var mv = new ItemStack(GTMachines.TRANSFORMER[GTValues.MV].getBlock());
        boolean fromMv = h.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().getResultItem(registries)
                        .is(WFMachines.LARGE_TRANSFORMER.asStack().getItem()))
                .anyMatch(recipe -> recipe.value().getIngredients().stream().anyMatch(i -> i.test(mv)));
        h.assertTrue(fromMv, "no recipe from the MV transformer");
        h.succeed();
    }
}

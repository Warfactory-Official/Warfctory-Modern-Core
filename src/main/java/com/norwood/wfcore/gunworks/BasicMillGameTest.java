package com.norwood.wfcore.gunworks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFRecipeTypes;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class BasicMillGameTest {

    private static final String ARENA = "powerline_arena_wide";
    private static final int JOB = 40;

    private record Built(BasicMillMachine mill, BlockPos power, BlockPos in, BlockPos out, Direction front) {

        void power(ServerLevel level) {
            var energy = GTCapabilityHelper.getEnergyContainer(level, power, front);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
        }
    }

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static Built build(GameTestHelper helper, int height, Direction front) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, height, 8));
        BlockPos[] hatches = new BlockPos[4];
        Block[] kinds = { GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock() };
        int hatch = 0;
        for (int back = 0; back < BasicMillMachine.SLICES.length; back++) {
            for (int y = 0; y < BasicMillMachine.SLICES[back].length; y++) {
                String row = BasicMillMachine.SLICES[back][y];
                for (int x = 0; x < row.length(); x++) {
                    BlockPos pos = controller.relative(front.getClockWise(), x - BasicMillMachine.COLUMN).above(y).relative(front.getOpposite(), back);
                    if (row.charAt(x) == 'N' && hatch < hatches.length) {
                        hatches[hatch] = pos;
                        level.setBlockAndUpdate(pos, facing(kinds[hatch++], front));
                        continue;
                    }
                    BlockState state = switch (row.charAt(x)) {
                        case 'N' -> WFBlocks.ENAMEL_BASE.getDefaultState();
                        case 'L', 'V' -> WFBlocks.ENAMEL_LOUVRE.getDefaultState();
                        case 'P' -> WFBlocks.ENAMEL_PANEL.getDefaultState();
                        case 'C' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'F' -> BuiltInRegistries.BLOCK.get(GTCEu.id("steel_frame")).defaultBlockState();
                        case 'M' -> facing(WFMachines.MONITOR.getBlock(), front);
                        case 'S' -> facing(WFMachines.BASIC_MILL.getBlock(), front);
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(pos, state);
                    }
                }
            }
        }
        return new Built((BasicMillMachine) level.getBlockEntity(controller), hatches[0], hatches[1], hatches[2], front);
    }

    private static GTRecipe recipe() {
        return WFRecipeTypes.BASIC_MILL.get().recipeBuilder(WFCore.id("test_milling")).inputItems(Items.IRON_INGOT).outputItems(Items.IRON_NUGGET)
                .EUt(GTValues.VA[GTValues.LV]).duration(JOB).build();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theMillFormsFacingEveryWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built[] mills = new Built[4];
        for (int i = 0; i < 4; i++) {
            mills[i] = build(helper, 20 + 12 * i, Direction.from2DDataValue(i));
        }
        helper.succeedWhen(() -> {
            for (Built built : mills) {
                helper.assertTrue(built.mill.isFormed(), built.front + " not formed");
                helper.assertTrue(built.mill.getHiddenBlocks().stream().noneMatch(at -> level.getBlockState(at).isAir()), built.front + " hides air");
                BlockPos monitor = built.mill.cell(BasicMillMachine.MONITOR_SIDE, BasicMillMachine.MONITOR_UP, BasicMillMachine.MONITOR_BACK);
                helper.assertTrue(MetaMachine.getMachine(level, monitor) instanceof MonitorMachine part &&
                        ((MultiblockPartMachine) part).getControllers().contains(built.mill), built.front + " monitor not linked");
                var box = level.getBlockState(monitor).getShape(level, monitor).bounds();
                helper.assertTrue(Math.min(box.getXsize(), Math.min(box.getYsize(), box.getZsize())) > 0.7, built.front + " monitor cannot be hit: " + box);
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void theMillLearnsAndWearsItsCutter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built built = build(helper, 90, Direction.SOUTH);
        BasicMillMachine mill = built.mill;
        GTRecipe recipe = recipe();
        ItemStack made = new ItemStack(Items.IRON_NUGGET);
        helper.onEachTick(() -> {
            if (mill.isFormed()) {
                built.power(level);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(mill.isFormed(), "not formed"))
                .thenExecuteAfter(5, () -> {
                    GTCapabilityHelper.getItemHandler(level, built.in, built.front).insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false);
                    mill.getRecipeLogic().checkMatchedRecipeAvailable(recipe);
                    helper.assertFalse(mill.getRecipeLogic().isWorking(), "mills without a cutter");
                    mill.setCutter(WFItems.TOOL_STEEL_CUTTER.asStack());
                    mill.getRecipeLogic().checkMatchedRecipeAvailable(recipe);
                    helper.assertTrue(mill.getRecipeLogic().isWorking(), "does not mill");
                    helper.assertTrue(Math.abs(mill.getQuality() - 0.45F) < 1e-4, "first part at " + mill.getQuality());
                })
                .thenExecuteAfter(JOB / 2, () -> helper.assertTrue(mill.isRunning() && Math.abs(mill.getJob(0) - 0.5F) < 0.1F, "job at " + mill.getJob(0)))
                .thenWaitUntil(() -> {
                    ItemStack out = GTCapabilityHelper.getItemHandler(level, built.out, built.front).getStackInSlot(0);
                    helper.assertTrue(out.getCount() == 2, out + " made");
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertValueEqual(mill.getCutter().getDamageValue(), 2, "cutter wear");
                    float level2 = 1 - (30 / 32F) * (30 / 32F);
                    helper.assertTrue(Math.abs(mill.getLevelOf(made) - level2) < 1e-4, "calibration " + mill.getLevelOf(made));
                    helper.assertTrue(mill.getQuality() > 0.45F, "second part no better");
                    helper.assertFalse(mill.isRunning(), "still running");
                    BlockPos other = mill.getBlockPos().above(8);
                    level.setBlockAndUpdate(other, mill.getBlockState());
                    BasicMillMachine loaded = (BasicMillMachine) level.getBlockEntity(other);
                    loaded.loadWithComponents(mill.saveWithoutMetadata(level.registryAccess()).copy(), level.registryAccess());
                    helper.assertTrue(Math.abs(loaded.getLevelOf(made) - level2) < 1e-4, "calibration after a reload " + loaded.getLevelOf(made));
                    helper.assertValueEqual(loaded.getCutter().getDamageValue(), 2, "cutter wear after a reload");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void aBrokenCutterStopsTheMill(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built built = build(helper, 110, Direction.SOUTH);
        BasicMillMachine mill = built.mill;
        helper.onEachTick(() -> {
            if (mill.isFormed()) {
                built.power(level);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(mill.isFormed(), "not formed"))
                .thenExecuteAfter(5, () -> {
                    ItemStack worn = WFItems.TOOL_STEEL_CUTTER.asStack();
                    worn.setDamageValue(worn.getMaxDamage() - 1);
                    mill.setCutter(worn);
                    GTCapabilityHelper.getItemHandler(level, built.in, built.front).insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false);
                    mill.getRecipeLogic().checkMatchedRecipeAvailable(recipe());
                    helper.assertTrue(mill.getRecipeLogic().isWorking(), "does not mill");
                })
                .thenExecuteAfter(JOB * 3, () -> {
                    helper.assertTrue(mill.getCutter().isEmpty(), "cutter outlived its wear");
                    helper.assertFalse(mill.getRecipeLogic().isWorking(), "mills with a broken cutter");
                    int made = GTCapabilityHelper.getItemHandler(level, built.out, built.front).getStackInSlot(0).getCount();
                    helper.assertValueEqual(made, 1, "parts made");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA)
    public static void anotherSetupReplacesTheOldest(GameTestHelper helper) {
        CompoundTag setups = new CompoundTag();
        for (String setup : new String[] { "a:a", "a:b", "a:c", "a:a", "a:d" }) {
            Calibration.learn(setups, setup, 3);
        }
        helper.assertValueEqual(Calibration.known(setups), java.util.List.of("a:d", "a:a", "a:c"), "setups held");
        helper.assertTrue(Calibration.level(setups, "a:b") == 0, "still knows the oldest");
        for (int i = 0; i < 40; i++) {
            Calibration.learn(setups, "a:a", 3);
        }
        helper.assertTrue(Calibration.level(setups, "a:a") == 1, "never fully calibrated");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void partsOfOneGunShareASetup(GameTestHelper helper) {
        helper.assertValueEqual(PartQuality.setup(ResourceLocation.parse("ma_rifles:part/ar15/bolt_group")), "ma_rifles:part/ar15", "bolt");
        helper.assertValueEqual(PartQuality.setup(ResourceLocation.parse("mineassault:part/ar15/barrel/556_370")), "mineassault:part/ar15", "barrel");
        helper.assertValueEqual(PartQuality.setup(ResourceLocation.parse("minecraft:stick")), "minecraft:stick", "no part");
        helper.assertTrue(Math.abs(MillMachine.quality(BasicMillMachine.GRADE, 1, 0.75F, 0, 0) - 0.75F) < 1e-4, "best");
        helper.assertTrue(Math.abs(MillMachine.quality(BasicMillMachine.GRADE, 1, 0.75F, 2, 1) - 0.55F) < 1e-4, "neglected");
        helper.succeed();
    }
}

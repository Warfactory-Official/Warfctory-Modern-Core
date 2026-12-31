package com.norwood.wfcore.gunworks;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.gunworks.MagazinePackerMachine.Status;
import com.wf.wflib.ammo.api.Ammo;
import com.wf.wflib.ammo.api.AmmoItems;
import com.wf.wflib.magazine.api.MagContents;
import com.wf.wflib.magazine.api.MagFill;
import com.wf.wflib.magazine.api.MagazineItems;
import com.wf.wflib.magazine.api.Run;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class MagazinePackerGameTest {

    private static final String ARENA = "powerline_arena_wide";

    private record Built(ServerLevel level, MagazinePackerMachine packer, BlockPos power, BlockPos in, BlockPos out, Direction front) {

        void charge() {
            var energy = GTCapabilityHelper.getEnergyContainer(level, power, front);
            energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
        }

        IItemHandler items(BlockPos bus) {
            return GTCapabilityHelper.getItemHandler(level, bus, front);
        }

        void insert(ItemStack stack) {
            ItemStack left = ItemHandlerHelper.insertItem(items(in), stack, false);
            if (!left.isEmpty()) {
                throw new IllegalStateException(left + " does not fit the bus");
            }
        }

        int rounds(ResourceLocation round) {
            int found = 0;
            for (int slot = 0; slot < items(in).getSlots(); slot++) {
                ItemStack stack = items(in).getStackInSlot(slot);
                if (AmmoItems.variantOf(stack) != null && AmmoItems.variantOf(stack).id().equals(round)) {
                    found += stack.getCount();
                }
            }
            return found;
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
        Block[] kinds = { GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), GTMachines.ITEM_IMPORT_BUS[GTValues.MV].getBlock(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock() };
        BlockPos[] hatches = new BlockPos[kinds.length];
        int hatch = 0;
        for (int back = 0; back < MagazinePackerMachine.SLICES.length; back++) {
            for (int y = 0; y < MagazinePackerMachine.SLICES[back].length; y++) {
                String row = MagazinePackerMachine.SLICES[back][y];
                for (int x = 0; x < row.length(); x++) {
                    BlockPos at = controller.relative(front.getClockWise(), x - MagazinePackerMachine.COLUMN).above(y).relative(front.getOpposite(), back);
                    if (row.charAt(x) == 'N' && hatch < hatches.length) {
                        hatches[hatch] = at;
                        level.setBlockAndUpdate(at, facing(kinds[hatch++], front));
                        continue;
                    }
                    BlockState state = switch (row.charAt(x)) {
                        case 'N', 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'M' -> facing(WFMachines.MONITOR.getBlock(), front);
                        case 'S' -> facing(WFMachines.MAGAZINE_PACKER.getBlock(), front);
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(at, state);
                    }
                }
            }
        }
        return new Built(level, (MagazinePackerMachine) level.getBlockEntity(controller), hatches[0], hatches[1], hatches[2], front);
    }

    private static ItemStack magazine() {
        return new ItemStack(MagazineItems.DRUM_20X102.get());
    }

    private static ResourceLocation round(int kind) {
        return Ammo.variantsOf(MagFill.magazine(magazine()).calibre()).get(kind).id();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void thePackerFormsFacingEveryWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Built> packers = java.util.stream.IntStream.range(0, 4).mapToObj(i -> build(helper, 20 + 8 * i, Direction.from2DDataValue(i))).toList();
        helper.succeedWhen(() -> {
            for (Built built : packers) {
                helper.assertTrue(built.packer.isFormed(), built.front + " not formed");
                BlockPos monitor = built.packer.cell(MagazinePackerMachine.MONITOR_SIDE, MagazinePackerMachine.MONITOR_UP, MagazinePackerMachine.MONITOR_BACK);
                helper.assertTrue(MetaMachine.getMachine(level, monitor) instanceof MultiblockPartMachine part && part.getControllers().contains(built.packer),
                        built.front + " monitor not linked");
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 1200)
    public static void thePackerFillsMagazines(GameTestHelper helper) {
        Built built = build(helper, 60, Direction.SOUTH);
        int each = MagFill.magazine(magazine()).perLink(), missing = 6, supply = 9;
        ItemStack used = magazine();
        used.set(MagazineItems.CONTENTS.get(), MagContents.of(List.of(new Run(round(0), each - missing)), 1));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(built.packer.isFormed(), "not formed"))
                .thenExecute(() -> {
                    built.insert(used.copy());
                    built.insert(used.copy());
                    MagFill.stacks(round(0), supply).forEach(built::insert);
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertValueEqual(built.packer.getStatus(), Status.NO_POWER, "status without power");
                    helper.assertValueEqual(built.rounds(round(0)), supply, "rounds used without power");
                    helper.onEachTick(built::charge);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(built.packer.getStatus(), Status.NO_ROUNDS, "status at the end"))
                .thenExecuteAfter(5, () -> {
                    ItemStack done = built.items(built.out).getStackInSlot(0);
                    helper.assertValueEqual(MagFill.contents(done).total(), each, "rounds in the first");
                    helper.assertValueEqual(built.packer.getPacked(), 1, "magazines packed");
                    helper.assertValueEqual(built.rounds(round(0)), 0, "rounds left over");
                    built.packer.getLevel().destroyBlock(built.packer.getBlockPos(), true);
                    int dropped = built.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(built.packer.getBlockPos()).inflate(3)).stream().map(net.minecraft.world.entity.item.ItemEntity::getItem)
                            .filter(MagFill::isMagazine).mapToInt(mag -> MagFill.contents(mag).total()).sum();
                    helper.assertValueEqual(dropped, each - missing + supply - missing, "rounds in the dropped half-full magazine");
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void thePackerRefusesAnotherCalibre(GameTestHelper helper) {
        Built built = build(helper, 70, Direction.SOUTH);
        ResourceLocation other = Ammo.variants().stream().filter(kind -> !MagFill.magazine(magazine()).accepts(kind) && !AmmoItems.stack(kind.id(), 1).isEmpty())
                .findFirst().orElseThrow().id();
        helper.onEachTick(() -> {
            if (built.packer.isFormed()) {
                built.charge();
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(built.packer.isFormed(), "not formed"))
                .thenExecute(() -> {
                    built.insert(magazine());
                    built.insert(AmmoItems.stack(other, 8));
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertValueEqual(built.packer.getStatus(), Status.NO_ROUNDS, "status");
                    helper.assertValueEqual(built.rounds(other), 8, "rounds of the other calibre");
                    helper.assertTrue(built.packer.getLoading().isEmpty(), "took a magazine it cannot fill");
                })
                .thenSucceed();
    }
}

package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.misc.LockableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.cover.filter.CompositeFilter;
import com.gregtechceu.gtceu.api.cover.filter.Filter;
import com.gregtechceu.gtceu.api.cover.filter.Filters;
import com.gregtechceu.gtceu.api.cover.filter.SimpleItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.TagFilter;
import com.gregtechceu.gtceu.common.cover.ConveyorCover;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.machine.electric.TransformerMachine;
import com.gregtechceu.gtceu.common.machine.trait.AutoOutputTrait;
import com.gregtechceu.gtceu.common.machine.trait.ProgrammableCircuitSlotTrait;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine;
import com.mojang.authlib.GameProfile;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.mixin.QuantumChestLockAccessor;
import com.norwood.wfcore.mixin.QuantumTankLockInvoker;
import com.wf.wflib.build.api.Blueprint;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;
import com.wf.wflib.build.api.AreaScan;
import com.wf.wflib.build.api.BlueprintArea;
import com.wf.wflib.build.api.BlueprintLimits;
import com.wf.wflib.build.api.PlayerBlueprints;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class AutomationGameTest {

    private static final BlockPos SIZE = new BlockPos(5, 2, 3);

    private static Block gt(String name) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", name));
        if (block == Blocks.AIR) {
            throw new IllegalStateException("no gtceu:" + name);
        }
        return block;
    }

    private static BlockState facing(Block block, Direction side) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, side)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, side);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> T put(ServerLevel level, BlockPos at, BlockState state) {
        level.setBlockAndUpdate(at, state);
        return (T) level.getBlockEntity(at);
    }

    private static void join(ServerLevel level, BlockPos at, Direction... sides) {
        for (Direction side : sides) {
            ((PipeBlockEntity<?, ?>) level.getBlockEntity(at)).setConnection(side, true, false);
        }
    }

    private static NotifiableEnergyContainer energy(ServerLevel level, BlockPos at) {
        return ((MetaMachine) level.getBlockEntity(at)).getTrait(NotifiableEnergyContainer.class);
    }

    private static void cover(MetaMachine on, String item, Direction side) {
        try {
            MachineSettings.parse("{covers:{" + side.getName() + ":{item:\"gtceu:" + item + "\"}}}").apply(on, cost -> true);
        } catch (BlueprintException e) {
            throw new IllegalStateException(e);
        }
    }

    /** LV transformer, three cables, macerator with everything set, item pipe to a second machine; a cable beside, not joined. */
    private static void factory(GameTestHelper helper, ServerLevel level, BlockPos o) {
        put(level, o, facing(GTMachines.TRANSFORMER[GTValues.LV].getBlock(), Direction.WEST));
        for (int x = 1; x <= 3; x++) {
            put(level, o.offset(x, 0, 0), gt("tin_single_cable").defaultBlockState());
        }
        join(level, o.offset(1, 0, 0), Direction.WEST, Direction.EAST);
        join(level, o.offset(2, 0, 0), Direction.EAST);
        MetaMachine mill = put(level, o.offset(4, 0, 0), facing(GTMachines.MACERATOR[GTValues.LV].getBlock(), Direction.NORTH));
        join(level, o.offset(3, 0, 0), Direction.EAST);
        put(level, o.offset(2, 0, 1), gt("tin_single_cable").defaultBlockState());
        put(level, o.offset(4, 0, 1), gt("tin_normal_item_pipe").defaultBlockState());
        MetaMachine bender = put(level, o.offset(4, 0, 2), facing(GTMachines.BENDER[GTValues.LV].getBlock(), Direction.EAST));
        join(level, o.offset(4, 0, 1), Direction.NORTH, Direction.SOUTH);

        AutoOutputTrait out = mill.getTrait(AutoOutputTrait.class);
        out.setItemOutputDirection(Direction.SOUTH);
        out.setAllowAutoOutputItems(true);
        bender.getTrait(ProgrammableCircuitSlotTrait.class).setCurrentCircuit(7);
        bender.setPaintingColor(0x3366CC);
        ((com.gregtechceu.gtceu.api.capability.IControllable) bender).setWorkingEnabled(false);
        cover(bender, "lv_robot_arm", Direction.WEST);
        ConveyorCover arm = (ConveyorCover) bender.getCoverContainer().getCoverAtSide(Direction.WEST);
        helper.assertTrue(arm != null, "no robot arm to copy");
        arm.setTransferRate(3);
        List<ItemStack> wanted = new ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        wanted.set(4, new ItemStack(Items.IRON_INGOT, 5));
        ItemStack filter = new ItemStack(GTItems.ITEM_FILTER.get());
        filter.set(GTDataComponents.SIMPLE_ITEM_FILTER, new SimpleItemFilter(true, true, wanted));
        arm.getFilterHandler().setFilterItem(filter);
        cover(bender, "lv_conveyor_module", Direction.UP);
    }

    private static Blueprint scan(ServerLevel level, BlockPos from, BlockPos size) throws BlueprintException {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "Draughtsman"));
        player.setPos(from.getCenter());
        Blueprint read = AreaScan.of(player, new BlueprintArea(level.dimension(), from, from.offset(size).offset(-1, -1, -1), true), "Mill");
        return PlayerBlueprints.decode(PlayerBlueprints.encode(read), BlueprintLimits.CEILING);
    }

    private static void place(ServerLevel level, Blueprint what, BlockPos corner) {
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(what.size()).offset(-1, -1, -1))) {
            BlockState state = what.at(at.getX(), at.getY(), at.getZ());
            if (!state.isAir()) {
                level.setBlockAndUpdate(corner.offset(at), state);
            }
        }
    }

    private static void floor(ServerLevel level, BlockPos corner) {
        BlockPos.betweenClosed(corner.offset(-1, 0, -1), corner.offset(6, 2, 6)).forEach(at -> level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState()));
    }

    private static String fit(ServerLevel level, AutomationFitting fitting, List<Item> paid) {
        for (int i = 0; i < 20; i++) {
            if (fitting.step(level, null, paid::addAll)) {
                return null;
            }
        }
        return String.valueOf(fitting.waiting());
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 400)
    public static void aCopiedFactoryIsWiredAndRuns(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2));
        floor(level, from);
        factory(helper, level, from);
        Blueprint mill = scan(level, from, SIZE);
        helper.assertTrue(mill.settings().size() == 8, mill.settings().size() + " blocks with settings");
        List<BlockPos> copies = new ArrayList<>();
        for (Rotation turn : Rotation.values()) {
            BlockPos corner = from.offset(10 + 10 * turn.ordinal(), 0, 0);
            floor(level, corner);
            Blueprint turned = mill.turned(turn);
            AutomationFitting fitting = AutomationFitting.of(turned, turn, corner);
            helper.assertTrue(fitting.danger(level) == null && fitting.warning(level) == null, turn + ": " + fitting.danger(level) + ", " + fitting.warning(level));
            place(level, turned, corner);
            List<Item> paid = new ArrayList<>();
            String stuck = fit(level, fitting, paid);
            helper.assertTrue(stuck == null, turn + ": " + stuck);
            helper.assertTrue(paid.size() == 3 && paid.containsAll(List.of(GTItems.ROBOT_ARM_LV.get(), GTItems.ITEM_FILTER.get(), GTItems.CONVEYOR_MODULE_LV.get())),
                    turn + " cost " + paid);
            Blueprint copy = scan(level, corner, new BlockPos(turned.size()));
            for (int cell : turned.settings().keySet()) {
                MachineSettings wanted = MachineSettings.parse(turned.settings().get(cell)).turned(turn);
                MachineSettings got = MachineSettings.parse(copy.settings().get(cell));
                helper.assertTrue(wanted.values().equals(got.values()), turn + " cell " + cell + ": " + got.values() + ", wanted " + wanted.values());
                helper.assertTrue(wanted.lock().equals(got.lock()), turn + " cell " + cell + ": " + got.lock());
                helper.assertTrue(covers(wanted).equals(covers(got)), turn + " cell " + cell + ": " + covers(got) + ", wanted " + covers(wanted));
            }
            helper.assertTrue(fit(level, AutomationFitting.of(turned, turn, corner), paid) == null && paid.size() == 3, "paid twice: " + paid);
            copies.add(corner);
            for (BlockPos at : BlockPos.betweenClosed(corner, corner.offset(turned.size()).offset(-1, -1, -1))) {
                if (level.getBlockEntity(at) instanceof TransformerMachine transformer) {
                    transformer.getTrait(NotifiableEnergyContainer.class).setEnergyStored(2048);
                }
            }
        }
        helper.runAfterDelay(100, () -> {
            for (int i = 0; i < copies.size(); i++) {
                Blueprint turned = mill.turned(Rotation.values()[i]);
                int cables = 0;
                long stored = 0;
                for (BlockPos at : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(turned.size()).offset(-1, -1, -1))) {
                    BlockPos there = copies.get(i).offset(at);
                    helper.assertTrue(level.getBlockState(there).is(turned.at(at.getX(), at.getY(), at.getZ()).getBlock()), "lost " + at.toShortString() + " of copy " + i + ", there is " + level.getBlockState(there));
                    cables += level.getBlockState(there).is(gt("tin_single_cable")) ? 1 : 0;
                    if (level.getBlockState(there).is(GTMachines.MACERATOR[GTValues.LV].getBlock())) {
                        stored = energy(level, there).getEnergyStored();
                    }
                }
                helper.assertTrue(cables == 4 && stored > 0, "copy " + i + ": " + cables + " cables, " + stored + " EU arrived");
            }
            helper.succeed();
        });
    }

    private static final BlockPos FURNACE = new BlockPos(7, 4, 4);

    private static void clear(ServerLevel level, BlockPos corner) {
        BlockPos.betweenClosed(corner.offset(-1, 0, -1), corner.offset(7, 5, 7)).forEach(at -> level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState()));
    }

    /** Electric blast furnace, front north at x 2..4, z 1..3: oxygen tank and pipe west, transformer and cable east, item pipe to a barrel north. */
    private static void furnace(ServerLevel level, BlockPos o) {
        BlockState casing = gt("heatproof_machine_casing").defaultBlockState(), coil = gt("cupronickel_coil_block").defaultBlockState();
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                put(level, o.offset(2 + x, 0, 1 + z), casing);
                put(level, o.offset(2 + x, 3, 1 + z), casing);
                if (x != 1 || z != 1) {
                    put(level, o.offset(2 + x, 1, 1 + z), coil);
                    put(level, o.offset(2 + x, 2, 1 + z), coil);
                }
            }
        }
        put(level, o.offset(3, 3, 2), facing(gt("mv_muffler_hatch"), Direction.UP));
        MetaMachine in = put(level, o.offset(2, 0, 1), facing(gt("mv_input_bus"), Direction.NORTH));
        in.getTrait(ProgrammableCircuitSlotTrait.class).setCurrentCircuit(3);
        ((com.gregtechceu.gtceu.api.machine.feature.multiblock.IDistinctPart) in).setDistinct(true);
        put(level, o.offset(4, 0, 1), facing(gt("mv_output_bus"), Direction.NORTH));
        put(level, o.offset(4, 0, 0), gt("tin_normal_item_pipe").defaultBlockState());
        put(level, o.offset(5, 0, 0), Blocks.BARREL.defaultBlockState());
        join(level, o.offset(4, 0, 0), Direction.SOUTH, Direction.EAST);
        put(level, o.offset(2, 0, 2), facing(gt("mv_input_hatch"), Direction.WEST));
        MetaMachine tank = put(level, o.offset(0, 0, 2), facing(gt("lv_super_tank"), Direction.UP).setValue(GTBlockStateProperties.UPWARDS_FACING, Direction.SOUTH));
        AutoOutputTrait out = tank.getTrait(AutoOutputTrait.class);
        out.setFluidOutputDirection(Direction.EAST);
        out.setAllowAutoOutputFluids(true);
        put(level, o.offset(1, 0, 2), gt("steel_normal_fluid_pipe").defaultBlockState());
        join(level, o.offset(1, 0, 2), Direction.WEST, Direction.EAST);
        put(level, o.offset(4, 0, 2), facing(gt("mv_energy_input_hatch"), Direction.EAST));
        put(level, o.offset(6, 0, 2), facing(GTMachines.TRANSFORMER[GTValues.MV].getBlock(), Direction.EAST));
        put(level, o.offset(5, 0, 2), gt("copper_double_cable").defaultBlockState());
        join(level, o.offset(5, 0, 2), Direction.WEST, Direction.EAST);
        put(level, o.offset(3, 0, 3), facing(gt("auto_maintenance_hatch"), Direction.SOUTH));
        put(level, o.offset(3, 0, 1), facing(gt("electric_blast_furnace"), Direction.NORTH));
    }

    private static int count(ServerLevel level, BlockPos corner, Blueprint what, Item item) {
        int found = 0;
        for (BlockPos at : BlockPos.betweenClosed(corner, corner.offset(what.size()).offset(-1, -1, -1))) {
            if (level.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel) {
                found += barrel.countItem(item);
            }
        }
        return found;
    }

    private static void stock(GameTestHelper helper, ServerLevel level, BlockPos corner, Blueprint what, List<BlockPos> transformers) {
        for (BlockPos at : BlockPos.betweenClosed(corner, corner.offset(what.size()).offset(-1, -1, -1))) {
            BlockEntity block = level.getBlockEntity(at);
            if (block instanceof TransformerMachine) {
                transformers.add(at.immutable());
            } else if (block instanceof QuantumTankMachine tank) {
                helper.assertTrue(tank.getFluidHandlerCap(null, false).getFluidInTank(0).isEmpty(), "the tank came with a fluid");
                tank.getFluidHandlerCap(null, false).fill(GTMaterials.Oxygen.getFluid(1000), IFluidHandler.FluidAction.EXECUTE);
            } else if (block instanceof ItemBusPartMachine bus && level.getBlockState(at).is(gt("mv_input_bus"))) {
                helper.assertTrue(bus.isDistinct() && bus.getTrait(ProgrammableCircuitSlotTrait.class).getCurrentCircuit() == 3, "bus not set at " + at.toShortString());
                // Distinct: apart from the fluid hatch too
                bus.setDistinct(false);
                bus.getInventory().setStackInSlot(0, new ItemStack(Items.GLASS));
            }
        }
    }

    /** Glass and 100 mB oxygen in, tempered glass in the barrel: item, fluid and power all came through. */
    @GameTest(template = "powerline_arena_wide", timeoutTicks = 900)
    public static void aCopiedBlastFurnaceSmelts(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2));
        clear(level, from);
        furnace(level, from);
        Blueprint one = scan(level, from, FURNACE);
        List<BlockPos> copies = new ArrayList<>();
        List<BlockPos> transformers = new ArrayList<>();
        copies.add(from);
        stock(helper, level, from, one, transformers);
        for (Rotation turn : Rotation.values()) {
            BlockPos corner = from.offset(10 + 10 * turn.ordinal(), 0, 0);
            clear(level, corner);
            Blueprint turned = one.turned(turn);
            AutomationFitting fitting = AutomationFitting.of(turned, turn, corner);
            helper.assertTrue(fitting.danger(level) == null && fitting.warning(level) == null, turn + ": " + fitting.danger(level) + ", " + fitting.warning(level));
            place(level, turned, corner);
            String stuck = fit(level, fitting, new ArrayList<>());
            helper.assertTrue(stuck == null, turn + ": " + stuck);
            copies.add(corner);
            stock(helper, level, corner, turned, transformers);
        }
        helper.onEachTick(() -> transformers.forEach(at -> {
            if (level.getBlockEntity(at) instanceof TransformerMachine transformer) {
                NotifiableEnergyContainer its = transformer.getTrait(NotifiableEnergyContainer.class);
                its.setEnergyStored(its.getEnergyCapacity());
            }
        }));
        Item glass = gt("tempered_glass").asItem();
        helper.succeedWhen(() -> {
            for (int i = 0; i < copies.size(); i++) {
                Blueprint turned = i == 0 ? one : one.turned(Rotation.values()[i - 1]);
                StringBuilder state = new StringBuilder();
                for (BlockPos at : BlockPos.betweenClosed(copies.get(i), copies.get(i).offset(turned.size()).offset(-1, -1, -1))) {
                    if (level.getBlockEntity(at) instanceof WorkableElectricMultiblockMachine its) {
                        state.append(" formed ").append(its.isFormed()).append(", ").append(its.getRecipeLogic().getStatus()).append(" ").append(its.getProgress());
                    } else if (level.getBlockEntity(at) instanceof FluidHatchPartMachine hatch) {
                        state.append(", hatch ").append(hatch.tank.getFluidInTank(0).getAmount()).append(" mB");
                    } else if (level.getBlockEntity(at) instanceof ItemBusPartMachine bus) {
                        state.append(" bus ").append(bus.getInventory().getStackInSlot(0));
                    } else if (level.getBlockEntity(at) instanceof EnergyHatchPartMachine) {
                        state.append(", ").append(energy(level, at).getEnergyStored()).append(" EU");
                    }
                }
                helper.assertTrue(count(level, copies.get(i), turned, glass) == 1, (i == 0 ? "the original" : "copy " + i) + " made nothing: " + state);
            }
        });
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 200)
    public static void aBlastFurnaceOnTheWrongVoltageIsRefused(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2)), to = from.offset(12, 0, 0);
        clear(level, from);
        clear(level, to);
        furnace(level, from);
        put(level, from.offset(6, 0, 2), facing(GTMachines.TRANSFORMER[GTValues.HV].getBlock(), Direction.EAST));
        refuses(helper, level, to, scan(level, from, FURNACE), "cable at " + to.offset(5, 0, 2).toShortString() + " would burn: 512 V, takes 128 V");
        put(level, from.offset(5, 0, 2), gt("aluminium_double_cable").defaultBlockState());
        join(level, from.offset(5, 0, 2), Direction.WEST, Direction.EAST);
        refuses(helper, level, to, scan(level, from, FURNACE), "machine at " + to.offset(4, 0, 2).toShortString() + " would explode: 512 V, takes 128 V");

        // One amp of cable for a two amp hatch
        put(level, from.offset(6, 0, 2), facing(GTMachines.TRANSFORMER[GTValues.MV].getBlock(), Direction.EAST));
        put(level, from.offset(5, 0, 2), gt("copper_single_cable").defaultBlockState());
        join(level, from.offset(5, 0, 2), Direction.WEST, Direction.EAST);
        AutomationFitting thin = AutomationFitting.of(scan(level, from, FURNACE), Rotation.NONE, to);
        helper.assertTrue(thin.danger(level) == null && String.valueOf(thin.warning(level)).contains("may burn at full load: 2 A, takes 1 A"), thin.danger(level) + ", " + thin.warning(level));
        helper.succeed();
    }

    private static Map<Direction, String> covers(MachineSettings settings) {
        Map<Direction, String> out = new java.util.EnumMap<>(Direction.class);
        settings.covers().forEach((side, cover) -> out.put(side, cover.item() + " " + cover.values() + " " + (cover.filter() == null ? "" :
                cover.filter().item() + " " + cover.filter().black() + cover.filter().loose() + cover.filter().items())));
        return out;
    }

    private static void refuses(GameTestHelper helper, ServerLevel level, BlockPos corner, Blueprint what, String part) throws BlueprintException {
        String danger = AutomationFitting.of(what, Rotation.NONE, corner).danger(level);
        helper.assertTrue(danger != null && danger.contains(part), "wanted " + part + ", got " + danger);
    }

    @GameTest(template = "powerline_arena_wide", timeoutTicks = 200)
    public static void whatWouldExplodeIsRefused(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2)), to = from.offset(12, 0, 0);
        BlockPos row = new BlockPos(5, 1, 1);
        Block mill = GTMachines.MACERATOR[GTValues.LV].getBlock();

        // MV transformer steps HV down to MV: 128 V on its other sides
        floor(level, from);
        floor(level, to);
        put(level, from, facing(GTMachines.TRANSFORMER[GTValues.MV].getBlock(), Direction.WEST));
        put(level, from.east(), gt("copper_single_cable").defaultBlockState());
        put(level, from.east(2), facing(mill, Direction.NORTH));
        join(level, from.east(), Direction.WEST, Direction.EAST);
        refuses(helper, level, to, scan(level, from, row), "machine at " + to.east(2).toShortString() + " would explode: 128 V, takes 32 V");

        put(level, from.east(), gt("tin_single_cable").defaultBlockState());
        join(level, from.east(), Direction.WEST, Direction.EAST);
        refuses(helper, level, to, scan(level, from, row), "cable at " + to.east().toShortString() + " would burn: 128 V, takes 32 V");

        put(level, from.east(), facing(mill, Direction.NORTH));
        put(level, from.east(2), Blocks.AIR.defaultBlockState());
        refuses(helper, level, to, scan(level, from, row), "machine at " + to.east().toShortString() + " would explode");

        // Stepping up: LV on the sides, MV in front
        floor(level, from);
        TransformerMachine up = put(level, from, facing(GTMachines.TRANSFORMER[GTValues.LV].getBlock(), Direction.EAST));
        put(level, from.east(), facing(mill, Direction.NORTH));
        helper.assertTrue(AutomationFitting.of(scan(level, from, row), Rotation.NONE, to).danger(level) == null, "refused a transformer stepping down");
        up.setTransformUp(true);
        refuses(helper, level, to, scan(level, from, row), "would explode: 128 V");

        // Sound alone, but the site has a live MV line beside it
        floor(level, from);
        put(level, from, facing(mill, Direction.NORTH));
        put(level, from.east(), gt("tin_single_cable").defaultBlockState());
        join(level, from.east(), Direction.WEST, Direction.EAST);
        Blueprint sound = scan(level, from, row);
        helper.assertTrue(AutomationFitting.of(sound, Rotation.NONE, to).danger(level) == null, "refused a sound one");
        put(level, to.east(2), gt("copper_single_cable").defaultBlockState());
        put(level, to.east(3), facing(GTMachines.TRANSFORMER[GTValues.MV].getBlock(), Direction.EAST));
        join(level, to.east(2), Direction.EAST);
        refuses(helper, level, to, sound, "would burn: 128 V");

        // The line came while the drones were building: it stays apart, and all stand
        put(level, to.east(3), Blocks.AIR.defaultBlockState());
        AutomationFitting late = AutomationFitting.of(sound, Rotation.NONE, to);
        helper.assertTrue(late.danger(level) == null, "refused a dead line");
        place(level, sound, to);
        put(level, to.east(3), facing(GTMachines.TRANSFORMER[GTValues.MV].getBlock(), Direction.EAST));
        join(level, to.east(2), Direction.EAST);
        energy(level, to.east(3)).setEnergyStored(4096);
        String stuck = fit(level, late, new ArrayList<>());
        helper.assertTrue(stuck != null && stuck.contains("would burn"), "joined a live line: " + stuck);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(level.getBlockState(to).is(mill) && level.getBlockState(to.east()).is(gt("tin_single_cable")), "the site did not survive");
            helper.succeed();
        });
    }

    @GameTest(template = "powerline_arena")
    public static void aMachinesTopTurnsAndIsNeverItsFront(GameTestHelper helper) throws BlueprintException {
        for (Direction front : Direction.values()) {
            for (Direction top : Direction.values()) {
                BlockState state = facing(gt("lv_super_tank"), front).setValue(GTBlockStateProperties.UPWARDS_FACING, top);
                Blueprint pasted = PlayerBlueprints.decode(PlayerBlueprints.encode(new Blueprint("Tank", new BlockPos(1, 1, 1),
                        List.of(Blocks.AIR.defaultBlockState(), state), new int[] {1}, 0, 0)), BlueprintLimits.CEILING);
                for (Rotation turn : Rotation.values()) {
                    BlockState got = pasted.turned(turn).at(0, 0, 0);
                    Direction up = got.getValue(GTBlockStateProperties.UPWARDS_FACING);
                    helper.assertTrue(got.getValue(BlockStateProperties.FACING) == turn.rotate(front), "front " + got);
                    helper.assertTrue(up.getAxis() != turn.rotate(front).getAxis() && (top.getAxis() == front.getAxis() || up == turn.rotate(top)),
                            front + " " + top + " " + turn + " became " + got);
                }
            }
        }
        helper.succeed();
    }

    private static QuantumTankMachine tank(ServerLevel level, BlockPos corner) {
        return (QuantumTankMachine) level.getBlockEntity(corner);
    }

    private static QuantumChestMachine chest(ServerLevel level, BlockPos corner) {
        return (QuantumChestMachine) level.getBlockEntity(corner.east());
    }

    private static FluidHatchPartMachine hatch(ServerLevel level, BlockPos corner) {
        return (FluidHatchPartMachine) level.getBlockEntity(corner.east(2));
    }

    private static LockableFluidTank locking(FluidHatchPartMachine hatch) {
        return (LockableFluidTank) hatch.tank;
    }

    @GameTest(template = "powerline_arena")
    public static void locksAreCopiedAndContentsAreNot(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2)), to = from.offset(8, 0, 0);
        floor(level, from);
        floor(level, to);
        put(level, from, facing(gt("lv_super_tank"), Direction.NORTH));
        put(level, from.east(), facing(gt("lv_super_chest"), Direction.NORTH));
        put(level, from.east(2), facing(gt("lv_output_hatch"), Direction.NORTH));
        FluidStack oxygen = GTMaterials.Oxygen.getFluid(1000), water = new FluidStack(Fluids.WATER, 1000);
        tank(level, from).getFluidHandlerCap(null, false).fill(oxygen, IFluidHandler.FluidAction.EXECUTE);
        ((QuantumTankLockInvoker) tank(level, from)).wfcore$setLocked(oxygen.copy());
        chest(level, from).getItemHandlerCap(null, false).insertItem(0, new ItemStack(Items.IRON_INGOT, 64), false);
        ((QuantumChestLockAccessor) chest(level, from)).wfcore$lockedItem().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        hatch(level, from).tank.fillInternal(oxygen.copy(), IFluidHandler.FluidAction.EXECUTE);
        locking(hatch(level, from)).setLocked(true);
        helper.assertTrue(locking(hatch(level, from)).isLocked() && !hatch(level, from).tank.getFluidInTank(0).isEmpty(), "hatch not set up");

        Blueprint stores = scan(level, from, new BlockPos(3, 1, 1));
        AutomationFitting fitting = AutomationFitting.of(stores, Rotation.NONE, to);
        place(level, stores, to);
        List<Item> paid = new ArrayList<>();
        helper.assertTrue(fit(level, fitting, paid) == null && paid.isEmpty(), fitting.waiting() + " " + paid);

        QuantumTankMachine tank = tank(level, to);
        helper.assertTrue(tank.isLocked() && tank.getLockedFluid().is(oxygen.getFluid()), "tank " + tank.getLockedFluid());
        helper.assertTrue(tank.getStored().isEmpty() && tank.getStoredAmount() == 0, "tank came with " + tank.getStored());
        helper.assertTrue(tank.getFluidHandlerCap(null, false).fill(water, IFluidHandler.FluidAction.SIMULATE) == 0, "tank takes water");
        QuantumChestMachine chest = chest(level, to);
        helper.assertTrue(chest.getLockedItem().is(Items.IRON_INGOT), "chest " + chest.getLockedItem());
        helper.assertTrue(chest.getStored().isEmpty() && chest.getStoredAmount() == 0, "chest came with " + chest.getStored());
        FluidHatchPartMachine hatch = hatch(level, to);
        helper.assertTrue(locking(hatch).isLocked() && locking(hatch).getLockedFluid().getFluid().is(oxygen.getFluid()), "hatch not locked");
        helper.assertTrue(hatch.tank.getFluidInTank(0).isEmpty(), "hatch came with " + hatch.tank.getFluidInTank(0));
        helper.assertTrue(hatch.tank.fillInternal(water, IFluidHandler.FluidAction.SIMULATE) == 0 &&
                hatch.tank.fillInternal(oxygen, IFluidHandler.FluidAction.SIMULATE) == 1000, "hatch filter");
        helper.succeed();
    }

    @GameTest(template = "powerline_arena")
    public static void forgedLocksAreDropped(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        floor(level, at);
        put(level, at, facing(gt("lv_super_tank"), Direction.NORTH));
        put(level, at.east(), facing(gt("lv_super_chest"), Direction.NORTH));
        put(level, at.east(2), facing(gt("lv_output_hatch"), Direction.NORTH));
        put(level, at.east(3), facing(gt("lv_input_hatch"), Direction.NORTH));
        for (String id : List.of("\"\"", "\"gtceu:nothing\"", "\"minecraft:air\"", "\"minecraft:empty\"", "\"a b\"", "7", "[]",
                "\"minecraft:" + "a".repeat(1900) + "\"")) {
            MachineSettings forged = MachineSettings.parse("{lockedFluid:" + id + ",lockedItem:" + id + "}");
            helper.assertTrue(forged.lock().fluid() == null && forged.lock().item() == null, "took " + id);
            for (int i = 0; i < 3; i++) {
                forged.apply(level.getBlockEntity(at.east(i)), cost -> true);
            }
        }
        helper.assertTrue(!tank(level, at).isLocked() && chest(level, at).getLockedItem().isEmpty() && !locking(hatch(level, at)).isLocked(), "locked");

        MachineSettings water = MachineSettings.parse("{lockedFluid:\"minecraft:water\"}");
        FluidHatchPartMachine input = (FluidHatchPartMachine) level.getBlockEntity(at.east(3));
        water.apply(input, cost -> true);
        helper.assertTrue(input.tank.fillInternal(GTMaterials.Oxygen.getFluid(1000), IFluidHandler.FluidAction.SIMULATE) > 0, "locked an input hatch");
        hatch(level, at).tank.fillInternal(GTMaterials.Oxygen.getFluid(1000), IFluidHandler.FluidAction.EXECUTE);
        water.apply(hatch(level, at), cost -> true);
        helper.assertTrue(!locking(hatch(level, at)).isLocked() &&
                hatch(level, at).tank.fillInternal(GTMaterials.Oxygen.getFluid(1000), IFluidHandler.FluidAction.SIMULATE) > 0, "oxygen hatch locked to water");

        MachineSettings old = MachineSettings.parse("{on:1L}");
        old.apply(tank(level, at), cost -> true);
        helper.assertTrue(!tank(level, at).isLocked() && old.lock().fluid() == null, "lock from nowhere");
        helper.succeed();
    }

    private static List<ItemStack> nine(ItemStack... first) {
        List<ItemStack> slots = new ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        for (int i = 0; i < first.length; i++) {
            slots.set(i, first[i]);
        }
        return slots;
    }

    private static ItemStack composite(ItemStack... parts) {
        ItemStack filter = new ItemStack(GTItems.COMPOSITE_ITEM_FILTER.get());
        filter.set(GTDataComponents.COMPOSITE_ITEM_FILTER, new CompositeFilter<>(nine(parts), ItemStack.class));
        return filter;
    }

    /** Iron by list, or gold by tag one composite further in. */
    @GameTest(template = "powerline_arena")
    public static void busFiltersAreCopiedAndPaidFor(GameTestHelper helper) throws BlueprintException {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2)), to = from.offset(8, 0, 0);
        floor(level, from);
        floor(level, to);
        ItemStack iron = new ItemStack(GTItems.ITEM_FILTER.get());
        iron.set(GTDataComponents.SIMPLE_ITEM_FILTER, new SimpleItemFilter(false, false, nine(new ItemStack(Items.IRON_INGOT))));
        ItemStack gold = new ItemStack(GTItems.TAG_FILTER.get());
        ((TagFilter<?, ?>) Filters.loadItemFilter(gold)).setFilterString("c:ingots/gold");
        ItemStack filter = composite(iron, ItemStack.EMPTY, composite(gold));
        ItemBusPartMachine bus = put(level, from, facing(gt("mv_input_bus"), Direction.NORTH));
        bus.getFilterHandler().setFilterItem(filter);

        Blueprint one = scan(level, from, new BlockPos(1, 1, 1));
        AutomationFitting fitting = AutomationFitting.of(one, Rotation.NONE, to);
        place(level, one, to);
        ItemBusPartMachine copy = (ItemBusPartMachine) level.getBlockEntity(to);
        helper.assertTrue(!fitting.step(level, null, cost -> false) && copy.getFilterHandler().getFilterItem().isEmpty(), "fitted unpaid");
        List<Item> paid = new ArrayList<>();
        String stuck = fit(level, fitting, paid);
        helper.assertTrue(stuck == null, stuck);
        helper.assertTrue(paid.size() == 4 && java.util.Collections.frequency(paid, GTItems.COMPOSITE_ITEM_FILTER.get()) == 2 &&
                paid.contains(GTItems.ITEM_FILTER.get()) && paid.contains(GTItems.TAG_FILTER.get()), "cost " + paid);
        Filter<ItemStack> got = copy.getFilterHandler().getFilter();
        helper.assertTrue(got.test(new ItemStack(Items.IRON_INGOT)) && got.test(new ItemStack(Items.GOLD_INGOT)) &&
                !got.test(new ItemStack(Items.DIRT)), "filters something else");
        helper.assertTrue(FilterSettings.read(copy.getFilterHandler().getFilterItem()).equals(FilterSettings.read(filter)),
                "copied " + FilterSettings.read(copy.getFilterHandler().getFilterItem()));
        helper.assertTrue(fit(level, AutomationFitting.of(one, Rotation.NONE, to), paid) == null && paid.size() == 4, "paid twice: " + paid);
        helper.succeed();
    }

    private static String nested(int composites) {
        return "{item:\"gtceu:composite_item_filter\",parts:[".repeat(composites) + "{item:\"gtceu:item_filter\",match:[\"minecraft:stone 1\"]}" +
                "]}".repeat(composites);
    }

    @GameTest(template = "powerline_arena")
    public static void compositesNestOnlySoFar(GameTestHelper helper) throws BlueprintException {
        String most = nested(FilterSettings.NESTING);
        MachineSettings.parse("{filter:" + most + "}");
        MachineSettings.parse("{covers:{up:{item:\"gtceu:lv_conveyor_module\",filter:" + most + "}}}");
        try {
            MachineSettings.parse("{filter:" + nested(FilterSettings.NESTING + 1) + "}");
            helper.fail("took a composite too deep");
        } catch (BlueprintException expected) {
            // refused
        }
        helper.succeed();
    }

    @GameTest(template = "powerline_arena")
    public static void pastedSettingsAreNotTrusted(GameTestHelper helper) {
        for (String text : List.of("", "{", "7", "{open:64}", "{open:-1}", "{circuit:33}", "{open:\"a\"}", "{voiding:99}", "{itemSide:6}",
                "{covers:{up:{}}}", "{covers:{up:{item:\"minecraft:diamond\"}}}", "{covers:{up:{item:\"a b\"}}}", "{covers:{up:{item:\"gtceu:nothing\"}}}",
                "{covers:{up:{item:\"gtceu:lv_robot_arm\",io:2}}}", "{covers:{up:{item:\"gtceu:lv_robot_arm\",rate:-5}}}",
                "{covers:{up:{item:\"gtceu:lv_robot_arm\",filter:{item:\"minecraft:netherite_block\"}}}}",
                "{covers:{up:{item:\"gtceu:item_filter\",filter:{item:\"gtceu:smart_item_filter\"}}}}",
                "{covers:{up:{item:\"gtceu:lv_robot_arm\",filter:{item:\"gtceu:item_filter\",match:[\"minecraft:stone x\"]}}}}",
                "{covers:{up:{item:\"gtceu:smart_item_filter\",filter:{item:\"gtceu:smart_item_filter\",smart:99}}}}",
                "{filter:{item:\"minecraft:diamond\"}}", "{filter:{item:\"gtceu:fluid_filter\"}}",
                "{filter:{item:\"gtceu:item_filter\",parts:[{item:\"gtceu:item_filter\"}]}}",
                "{filter:{item:\"gtceu:composite_item_filter\",parts:[{item:\"gtceu:fluid_filter\"}]}}",
                "{filter:{item:\"gtceu:composite_item_filter\",parts:[{item:\"minecraft:diamond\"}]}}",
                "[".repeat(2000), "{a:".repeat(600), "{open:99999999999999999999}")) {
            try {
                MachineSettings.parse(text);
                helper.fail("took " + text);
            } catch (BlueprintException expected) {
                // refused
            }
        }
        helper.succeed();
    }
}

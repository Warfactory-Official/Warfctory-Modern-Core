package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import com.norwood.wfcore.common.data.WFItems;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.cover.ConveyorCover;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.norwood.wfcore.WFCore;
import com.wf.combinedassault.rail.gametest.TrainGameTest;
import com.wf.combinedassault.vehicle.item.VehicleSpawnItem;
import com.wf.wflib.build.api.BuildContent;
import com.wf.wflib.build.api.Blueprint;
import com.wf.wflib.build.api.BlueprintFormat;
import com.wf.wflib.build.api.BlueprintSpot;
import com.wf.wflib.build.api.PlayerBlueprints;
import com.wf.wflib.drone.api.CrateEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.drone.api.DroneProgram;
import com.wf.wflib.drone.api.DroneTask;
import com.wf.wflib.drone.api.ExchangeMode;
import com.wf.wflib.testkit.api.ForcedChunks;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class DroneBaseGameTest {

    private static final Direction FRONT = Direction.WEST;

    /** Apart along z too: arenas differ in x by whole lanes. */
    private static Vec3 lane(GameTestHelper helper, int lane) {
        return TrainGameTest.lane(helper, lane).add(0, 0, 1024 * (lane - 17));
    }

    private static BlockState facing(Block block) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, FRONT)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, FRONT);
    }

    /** Hatch under the controller, input bus before it, output bus after it. */
    private static DroneBaseMachine build(ServerLevel level, BlockPos corner, String[][] slices, Block machine) {
        BlockPos controller = null;
        int middle = slices.length / 2, edge = slices[middle][0].length() - 1;
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                for (int x = 0; x <= edge; x++) {
                    BlockPos at = corner.relative(FRONT, x).above(y).relative(FRONT.getClockWise(), z);
                    boolean footing = x == edge && y == 0;
                    BlockState state = switch (slices[z][y].charAt(x)) {
                        case 'S' -> footing && z == middle ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.MV].getBlock())
                                : footing && z == middle - 1 ? facing(GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock())
                                : footing && z == middle + 1 ? facing(GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock())
                                : GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'F' -> BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", "steel_frame")).defaultBlockState();
                        case 'G' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'P' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
                        case 'D' -> GTBlocks.MACHINE_CASING_MV.getDefaultState();
                        case 'V' -> GTBlocks.CASING_GRATE.getDefaultState();
                        default -> null;
                    };
                    if (slices[z][y].charAt(x) == 'C') {
                        controller = at;
                    } else if (state != null) {
                        level.setBlockAndUpdate(at, state);
                    }
                }
            }
        }
        level.setBlockAndUpdate(controller, facing(machine));
        return (DroneBaseMachine) level.getBlockEntity(controller);
    }

    private static void supply(ServerLevel level, DroneBaseMachine base) {
        var energy = GTCapabilityHelper.getEnergyContainer(level, base.getBlockPos().below(), FRONT);
        energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
    }

    /** Store and hatch: the hatch refills the store in flight. */
    private static long held(ServerLevel level, DroneBaseMachine base) {
        return base.stored() + GTCapabilityHelper.getEnergyContainer(level, base.getBlockPos().below(), FRONT).getEnergyStored();
    }

    private static int count(List<BusContainer> buses, Item item) {
        return buses.stream().mapToInt(bus -> bus.countItem(item)).sum();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 3600)
    public static void thePortDeliversAndTakesItsDroneBack(GameTestHelper helper) {
        deliver(helper, 18, ExchangeMode.DIRECT);
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 3600)
    public static void anIndirectDeliveryHidesAndComesBack(GameTestHelper helper) {
        deliver(helper, 22, ExchangeMode.INDIRECT);
    }

    private static void deliver(GameTestHelper helper, int lane, ExchangeMode mode) {
        ServerLevel level = helper.getLevel();
        Vec3 from = lane(helper, lane);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-24, 0, -8), from.add(24, 0, 72));
        ForcedChunks.set(level, chunks, true);
        BlockPos corner = BlockPos.containing(from), drop = corner.offset(0, 0, 44);
        ItemStack drone = VehicleSpawnItem.of(ResourceLocation.fromNamespaceAndPath("combinedassault", "amazog"));
        DronePortMachine[] port = new DronePortMachine[1];
        long[] before = new long[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(drop.offset(-6, -1, -6), drop.offset(6, -1, 6))
                            .forEach(at -> level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
                    port[0] = (DronePortMachine) build(level, corner, DronePortMachine.SLICES, DroneBases.PORT.getBlock());
                })
                .thenWaitUntil(() -> helper.assertTrue(port[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(port[0].getHiddenBlocks().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                    helper.assertTrue(port[0].offers().isEmpty(), "offers " + port[0].offers() + " without drones");
                    port[0].inputs.getFirst().setItem(0, drone.copy());
                    port[0].inputs.getFirst().setItem(1, new ItemStack(Items.BREAD, 20));
                })
                .thenWaitUntil(() -> {
                    supply(level, port[0]);
                    helper.assertTrue(port[0].drones() == 1 && port[0].stored() == DroneBaseMachine.CAPACITY,
                            port[0].drones() + " drones, " + port[0].stored() + " EU");
                })
                .thenExecute(() -> {
                    before[0] = held(level, port[0]);
                    DroneMission.Result result = port[0].dispatch(FakePlayerFactory.getMinecraft(level),
                            DroneProgram.of(List.of(DroneTask.Kind.DELIVER.at(Vec3.atBottomCenterOf(drop)))), mode);
                    helper.assertTrue(result.ok(), "refused: " + result.error());
                    helper.assertTrue(result.drones().getFirst().orders().isClassified() == mode.classified(), "tracked wrongly");
                    helper.assertTrue(port[0].drones() == 0 && held(level, port[0]) < before[0] && count(port[0].inputs, Items.BREAD) == 0,
                            "not paid: " + port[0].drones() + " drones, " + port[0].stored() + " EU");
                })
                .thenWaitUntil(() -> {
                    List<CrateEntity> crates = level.getEntitiesOfClass(CrateEntity.class, AABB.ofSize(Vec3.atCenterOf(drop), 14, 10, 14));
                    if (mode.classified()) {
                        reportsNothing(helper, port[0]);
                    }
                    helper.assertTrue(crates.size() == 1 && crates.getFirst().onGround(), crates.size() + " crates at the drop");
                })
                .thenWaitUntil(() -> helper.assertTrue(port[0].drones() == 1, "drone not back"))
                .thenExecute(() -> {
                    helper.assertTrue(ItemStack.isSameItemSameComponents(port[0].hangar.getStackInSlot(0), drone), "another item came back");
                    long spent = before[0] - held(level, port[0]);
                    helper.assertTrue(spent > 0 && spent < DroneBaseMachine.CAPACITY / 16, "flight cost " + spent + " EU");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    private static void reportsNothing(GameTestHelper helper, DronePortMachine port) {
        ServerLevel level = helper.getLevel();
        if (!port.cameras(level).isEmpty() ||
                !port.flights(level).stream().allMatch(flight -> flight.distance() < 0 && flight.percent() < 0 &&
                        flight.name().equals(Component.translatable("wfcore.gui.drone_port.flight.confidential")))) {
            helper.fail("confidential flight shown: " + port.flights(level) + ", cameras " + port.cameras(level));
        }
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 3600)
    public static void theDepotSalvagesIntoItsBus(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 from = lane(helper, 19);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-24, 0, -8), from.add(24, 0, 56));
        ForcedChunks.set(level, chunks, true);
        BlockPos corner = BlockPos.containing(from), site = corner.offset(0, 0, 28);
        ConstructionDepotMachine[] depot = new ConstructionDepotMachine[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(site.offset(-4, -1, -4), site.offset(6, -1, 6))
                            .forEach(at -> level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
                    BlockPos.betweenClosed(site, site.offset(2, 1, 0))
                            .forEach(at -> level.setBlockAndUpdate(at, Blocks.OAK_PLANKS.defaultBlockState()));
                    depot[0] = (ConstructionDepotMachine) build(level, corner, ConstructionDepotMachine.SLICES, DroneBases.DEPOT.getBlock());
                })
                .thenWaitUntil(() -> helper.assertTrue(depot[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(depot[0].getHiddenBlocks().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                    depot[0].hangar.setStackInSlot(0, VehicleSpawnItem.of(ResourceLocation.fromNamespaceAndPath("combinedassault", "amazog")));
                    depot[0].from = site.asLong();
                    depot[0].to = site.offset(2, 1, 0).asLong();
                    depot[0].salvage();
                    helper.assertTrue(depot[0].note.isEmpty(), depot[0].note);
                })
                .thenWaitUntil(() -> {
                    supply(level, depot[0]);
                    helper.assertTrue(count(depot[0].outputs, Items.OAK_PLANKS) == 6, count(depot[0].outputs, Items.OAK_PLANKS) + " planks on the bus");
                })
                .thenWaitUntil(() -> helper.assertTrue(depot[0].drones() == 1, "drone not back"))
                .thenExecute(() -> ForcedChunks.set(level, chunks, false))
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 3600)
    public static void theDepotBuildsThePlayersBlueprint(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 from = lane(helper, 20);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-24, 0, -8), from.add(24, 0, 56));
        ForcedChunks.set(level, chunks, true);
        BlockPos corner = BlockPos.containing(from), site = corner.offset(0, 0, 28);
        ConstructionDepotMachine[] depot = new ConstructionDepotMachine[1];
        Blueprint wall = new Blueprint("Wall", new Vec3i(3, 2, 1),
                List.of(Blocks.AIR.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(),
                        Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)),
                new int[] {1, 1, 1, 1, 0, 2}, 0, 0);
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(site.offset(-4, -1, -4), site.offset(6, -1, 6))
                            .forEach(at -> level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
                    depot[0] = (ConstructionDepotMachine) build(level, corner, ConstructionDepotMachine.SLICES, DroneBases.DEPOT.getBlock());
                })
                .thenWaitUntil(() -> helper.assertTrue(depot[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    depot[0].hangar.setStackInSlot(0, VehicleSpawnItem.of(ResourceLocation.fromNamespaceAndPath("combinedassault", "amazog")));
                    depot[0].inputs.getFirst().setItem(0, new ItemStack(Items.OAK_PLANKS, 8));
                    depot[0].inputs.getFirst().setItem(1, new ItemStack(Items.OAK_STAIRS));
                    FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "Draughtsman"));
                    depot[0].insert(player);
                    helper.assertTrue(!depot[0].note.isEmpty(), "read an empty hand");
                    ItemStack sheet = new ItemStack(BuildContent.BLUEPRINT_ITEM.get());
                    try {
                        sheet.set(BuildContent.BLUEPRINT, PlayerBlueprints.get(level.getServer())
                                .add(level.getServer(), player.getUUID(), PlayerBlueprints.Packed.of(wall)));
                    } catch (BlueprintFormat.BlueprintException e) {
                        helper.fail(e.getMessage());
                    }
                    sheet.set(BuildContent.SPOT, new BlueprintSpot(level.dimension(), site, Rotation.CLOCKWISE_90));
                    player.setItemInHand(InteractionHand.OFF_HAND, sheet);
                    depot[0].insert(player);
                    depot[0].build();
                    helper.assertTrue(depot[0].note.isEmpty(), depot[0].note);
                })
                .thenWaitUntil(() -> {
                    supply(level, depot[0]);
                    for (int i = 0; i < 6; i++) {
                        BlockState there = level.getBlockState(site.offset(0, i / 3, i % 3));
                        helper.assertTrue(i == 4 ? there.isAir() : i == 5 ? there.is(Blocks.OAK_STAIRS) &&
                                there.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.SOUTH : there.is(Blocks.OAK_PLANKS), "cell " + i + ": " + there);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(depot[0].drones() == 1, "drone not back"))
                .thenExecute(() -> ForcedChunks.set(level, chunks, false))
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 3600)
    public static void theDepotWiresWithItsUpgrade(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 from = lane(helper, 21);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-24, 0, -8), from.add(24, 0, 56));
        ForcedChunks.set(level, chunks, true);
        BlockPos corner = BlockPos.containing(from), site = corner.offset(0, 0, 28);
        ConstructionDepotMachine[] depot = new ConstructionDepotMachine[1];
        Block cable = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", "tin_single_cable"));
        Item conveyor = GTItems.CONVEYOR_MODULE_LV.get();
        Int2ObjectMap<String> settings = new Int2ObjectOpenHashMap<>();
        settings.put(0, "{up:1b}");
        settings.put(1, "{open:48}");
        settings.put(2, "{covers:{up:{item:\"gtceu:lv_conveyor_module\",io:1,rate:2}}}");
        // Stepping up into an LV machine, then down
        Blueprint bad = new Blueprint("Mill", new Vec3i(3, 1, 1), List.of(Blocks.AIR.defaultBlockState(),
                GTMachines.TRANSFORMER[GTValues.LV].getBlock().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), cable.defaultBlockState(),
                GTMachines.MACERATOR[GTValues.LV].getBlock().defaultBlockState()), new int[] {1, 2, 3}, 0, 0, settings);
        Int2ObjectMap<String> down = new Int2ObjectOpenHashMap<>(settings);
        down.put(0, "{up:0b}");
        Blueprint good = new Blueprint("Mill", bad.size(), List.of(bad.palette().get(0), bad.palette().get(1).setValue(BlockStateProperties.FACING, Direction.WEST),
                bad.palette().get(2), bad.palette().get(3)), bad.cells(), 0, 0, down);
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(site.offset(-4, -1, -4), site.offset(6, -1, 6))
                            .forEach(at -> level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
                    depot[0] = (ConstructionDepotMachine) build(level, corner, ConstructionDepotMachine.SLICES, DroneBases.DEPOT.getBlock());
                })
                .thenWaitUntil(() -> helper.assertTrue(depot[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    depot[0].hangar.setStackInSlot(0, VehicleSpawnItem.of(ResourceLocation.fromNamespaceAndPath("combinedassault", "amazog")));
                    depot[0].upgrade.setStackInSlot(0, WFItems.AUTOMATION_UPGRADE.asStack());
                    int slot = 0;
                    for (Item part : List.of(good.palette().get(1).getBlock().asItem(), cable.asItem(), good.palette().get(3).getBlock().asItem())) {
                        depot[0].inputs.getFirst().setItem(slot++, new ItemStack(part));
                    }
                    order(helper, level, depot[0], bad, site);
                    helper.assertTrue(depot[0].note.contains("would burn: 128 V"), "took a bomb: " + depot[0].note);
                    order(helper, level, depot[0], good, site);
                    helper.assertTrue(depot[0].note.isEmpty(), depot[0].note);
                })
                .thenWaitUntil(() -> {
                    supply(level, depot[0]);
                    helper.assertTrue(level.getBlockState(site.east(2)).is(good.palette().get(3).getBlock()) && level.getBlockState(site.east()).is(cable), "not built");
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(((PipeBlockEntity<?, ?>) level.getBlockEntity(site.east())).getConnections() == 0, "power before the cover");
                    depot[0].inputs.getFirst().setItem(3, new ItemStack(conveyor));
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(((PipeBlockEntity<?, ?>) level.getBlockEntity(site.east())).getConnections() == 48, "cable not connected");
                    var cover = ((MetaMachine) level.getBlockEntity(site.east(2))).getCoverContainer().getCoverAtSide(Direction.UP);
                    helper.assertTrue(cover instanceof ConveyorCover its && its.getTransferRate() == 2, "cover " + cover);
                    helper.assertTrue(count(depot[0].inputs, conveyor) == 0, "cover not paid for");
                })
                .thenWaitUntil(() -> helper.assertTrue(depot[0].drones() == 1, "drone not back"))
                .thenExecute(() -> ForcedChunks.set(level, chunks, false))
                .thenSucceed();
    }

    private static void order(GameTestHelper helper, ServerLevel level, ConstructionDepotMachine depot, Blueprint what, BlockPos site) {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "Draughtsman"));
        ItemStack sheet = new ItemStack(BuildContent.BLUEPRINT_ITEM.get());
        try {
            sheet.set(BuildContent.BLUEPRINT, PlayerBlueprints.get(level.getServer())
                    .add(level.getServer(), player.getUUID(), PlayerBlueprints.Packed.of(what)));
        } catch (BlueprintFormat.BlueprintException e) {
            helper.fail(e.getMessage());
        }
        sheet.set(BuildContent.SPOT, new BlueprintSpot(level.dimension(), site, Rotation.NONE));
        player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        depot.insert(player);
        depot.build();
    }
}

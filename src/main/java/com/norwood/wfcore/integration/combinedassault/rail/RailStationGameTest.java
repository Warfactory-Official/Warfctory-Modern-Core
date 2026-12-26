package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.VehicleFactoryRecipes;
import com.norwood.wfcore.common.item.PackagedVehicleItem;
import com.wf.combinedassault.rail.station.Hoisting;
import com.wf.combinedassault.ballistics.component.VehicleSystems;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.car.RailCar;
import com.wf.combinedassault.rail.gametest.TrainGameTest;
import com.wf.wflib.testkit.api.ForcedChunks;
import com.wf.combinedassault.rail.station.Lifting;
import com.wf.combinedassault.tow.CraneHook;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RailStationGameTest {

    private static Block frame() {
        return frame("steel_frame");
    }

    private static Block frame(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", name));
    }

    /** {@code front}: from the track to the controller. Hatch and bus take two footings on the controller's side. */
    static RailStationMachine build(ServerLevel level, BlockPos middle, Direction front, String[][] slices, Block machine, Block bus) {
        boolean ev = slices == RailChargerMachine.SLICES;
        BlockState casing = (ev ? GTBlocks.CASING_STAINLESS_CLEAN : GTBlocks.CASING_STEEL_SOLID).getDefaultState();
        int half = slices.length / 2, edge = slices[half][0].length() - 1, hatch = edge == 6 ? -half : slices == RailFluidMachine.SLICES ? -2 : -1;
        BlockPos controller = null;
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                for (int x = 0; x <= edge; x++) {
                    BlockPos at = middle.relative(front, x - 3).above(y).relative(front.getClockWise(), z - half);
                    BlockState state = switch (slices[z][y].charAt(x)) {
                        case 'S' -> x == edge && y == 0 && z - half == hatch ? facing(GTMachines.ENERGY_INPUT_HATCH[ev ? GTValues.EV : GTValues.LV].getBlock(), front)
                                : bus != null && x == edge && y == 0 && z - half == -hatch ? facing(bus, front)
                                : casing;
                        case 'T' -> casing;
                        case 'F' -> frame(ev ? "stainless_steel_frame" : "steel_frame").defaultBlockState();
                        case 'G' -> (ev ? GTBlocks.CASING_TITANIUM_GEARBOX : GTBlocks.CASING_STEEL_GEARBOX).getDefaultState();
                        case 'P' -> (ev ? GTBlocks.CASING_TITANIUM_PIPE : GTBlocks.CASING_STEEL_PIPE).getDefaultState();
                        case 'N' -> GTBlocks.CASING_TITANIUM_STABLE.getDefaultState();
                        case 'L' -> GTBlocks.BATTERY_LAPOTRONIC_EV.getDefaultState();
                        case 'V' -> GTBlocks.CASING_GRATE.getDefaultState();
                        case 'B' -> GTBlocks.CASING_BRONZE_BRICKS.getDefaultState();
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
        level.setBlockAndUpdate(controller, facing(machine, front));
        return (RailStationMachine) level.getBlockEntity(controller);
    }

    /** Hatch in the footing under the controller. */
    private static RailCraneMachine crane(ServerLevel level, BlockPos middle, Direction front, int bays) {
        String[][] slices = RailCraneMachine.slices(bays);
        BlockPos controller = null;
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                for (int x = 0; x < slices[z][y].length(); x++) {
                    BlockPos at = middle.relative(front, x - 4).above(y).relative(front.getClockWise(), z - 7);
                    BlockState state = switch (slices[z][y].charAt(x)) {
                        case 'S' -> x == 14 && z == 0 ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.MV].getBlock(), front) : GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'F' -> frame().defaultBlockState();
                        case 'G' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'P' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
                        case 'A' -> GTBlocks.CASING_ALUMINIUM_FROSTPROOF.getDefaultState();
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
        level.setBlockAndUpdate(controller, facing(RailStations.CRANE.getBlock(), front));
        return (RailCraneMachine) level.getBlockEntity(controller);
    }

    private static boolean steered(RailCraneMachine crane, UUID hand, int bridge, int trolley, int hoist) {
        if (!crane.lifting().take(hand)) {
            throw new IllegalStateException("controls taken");
        }
        crane.lifting().steer(bridge, trolley, hoist);
        return true;
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 2400)
    public static void theCraneCarriesAMissileIntoItsSecondBay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 from = TrainGameTest.lane(helper, 6);
        Direction front = Direction.WEST, along = front.getClockWise();
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-24, 0, -8), from.add(24, 0, 100));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 70)), shorter = middle.relative(along, -32);
        BlockPos hatch = middle.relative(front, 10).relative(along, -7);
        Item missile = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("wflib", "missile_nuclear"));
        Vec3 pad = Vec3.atBottomCenterOf(middle).relative(front, 5), far = pad.relative(along, 14);
        UUID hand = UUID.randomUUID();
        RailCraneMachine[] crane = new RailCraneMachine[2];
        long[] spent = new long[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    for (int z = -8; z <= 22; z++) {
                        for (int x = 2; x <= 9; x++) {
                            level.setBlockAndUpdate(middle.relative(front, x).relative(along, z).below(), Blocks.STONE.defaultBlockState());
                        }
                    }
                    crane[0] = crane(level, middle, front, 2);
                    crane[1] = crane(level, shorter, front, 1);
                    level.addFreshEntity(new ItemEntity(level, pad.x, pad.y + 0.1, pad.z, new ItemStack(missile), 0, 0, 0));
                })
                .thenWaitUntil(() -> helper.assertTrue(crane[0].isFormed() && crane[1].isFormed(), "formed: long " + crane[0].isFormed() + ", short " + crane[1].isFormed()))
                .thenExecute(() -> {
                    helper.assertTrue(crane[0].lifting().bays() == 2 && crane[1].lifting().bays() == 1, "bays " + crane[0].lifting().bays() + ", " + crane[1].lifting().bays());
                    helper.assertTrue(crane[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6, "drawn at " + crane[0].middle());
                    helper.assertTrue(crane[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                })
                .thenExecuteFor(20, () -> steered(crane[0], hand, 0, 1, 0))
                .thenExecute(() -> {
                    helper.assertTrue(!crane[0].lifting().powered() && crane[0].lifting().moving(), "without power");
                    supply(level, hatch, front);
                })
                .thenWaitUntil(() -> {
                    supply(level, hatch, front);
                    float at = crane[0].lifting().at(Lifting.TROLLEY);
                    helper.assertTrue(steered(crane[0], hand, 0, at < 4.6F ? 1 : 0, 0) && at > 4.5F && !crane[0].lifting().moving(), "trolley at " + at);
                })
                .thenExecuteFor(200, () -> {
                    spent[0] += supply(level, hatch, front);
                    steered(crane[0], hand, 0, 0, 1);
                })
                .thenExecute(() -> {
                    helper.assertTrue(crane[0].lifting().powered() && spent[0] > 0, "spent " + spent[0]);
                    CraneHook.Refusal refusal = crane[0].lifting().grab(level, front);
                    helper.assertTrue(refusal == CraneHook.Refusal.NONE && crane[0].lifting().missile().round().is(missile), "not picked at " + crane[0].lifting().at(Lifting.HOIST) + ": " + refusal);
                })
                .thenExecuteFor(140, () -> {
                    supply(level, hatch, front);
                    steered(crane[0], hand, 0, 0, -1);
                })
                .thenWaitUntil(() -> {
                    supply(level, hatch, front);
                    float at = crane[0].lifting().at(Lifting.BRIDGE);
                    helper.assertTrue(steered(crane[0], hand, at < 13 ? 1 : 0, 0, 0) && at > 12.9F && !crane[0].lifting().moving(), "bridge at " + at);
                })
                .thenExecute(() -> {
                    Lifting saved = new Lifting();
                    saved.deserializeNBT(level.registryAccess(), crane[0].lifting().serializeNBT(level.registryAccess()));
                    helper.assertTrue(saved.at(Lifting.BRIDGE) == crane[0].lifting().at(Lifting.BRIDGE) && saved.missile().loaded(), "saved at " + saved.at(Lifting.BRIDGE));
                    // a swapped block forms the structure anew with the missile on the hook
                    level.setBlockAndUpdate(middle.relative(front, -4).relative(along, 21).above(3), Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(!crane[0].isFormed(), "formed without a post"))
                .thenExecute(() -> level.setBlockAndUpdate(middle.relative(front, -4).relative(along, 21).above(3), frame().defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(crane[0].isFormed() && crane[0].lifting().missile().loaded() && crane[0].lifting().at(Lifting.BRIDGE) > 12.9F,
                        "not whole again, bridge at " + crane[0].lifting().at(Lifting.BRIDGE)))
                .thenExecuteFor(200, () -> {
                    supply(level, hatch, front);
                    steered(crane[0], hand, 0, 0, 1);
                })
                .thenExecute(() -> {
                    CraneHook.Refusal refusal = crane[0].lifting().grab(level, front);
                    List<ItemEntity> down = level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(far, 6, 6, 6), item -> item.getItem().is(missile));
                    helper.assertTrue(refusal == CraneHook.Refusal.NONE && down.size() == 1, "not down in the second bay: " + refusal);
                    down.forEach(ItemEntity::discard);
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 1200)
    public static void theLoaderFillsAWagonFromItsBus(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        Vec3 from = TrainGameTest.lane(helper, 1);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-8, 0, 0), from.add(8, 0, 60));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 30));
        // WEST: mirrored if the pattern turned the wrong way round
        Direction front = Direction.WEST;
        BlockPos hatch = middle.relative(front, 3).relative(front.getClockWise(), -2), bus = middle.relative(front, 3).relative(front.getClockWise(), 2);
        int[] edge = new int[1];
        RailCar[] car = new RailCar[1];
        RailStationMachine[] loader = new RailStationMachine[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    loader[0] = build(level, middle, front, RailLoaderMachine.SLICES, RailStations.LOADER.getBlock(), GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock());
                    car[0] = TrainGameTest.car(helper, "rail_wagon", from.add(0, 0.5, 30));
                })
                .thenWaitUntil(() -> helper.assertTrue(loader[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(loader[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6, "chute at " + loader[0].middle());
                    helper.assertTrue(loader[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                    var items = level.getCapability(Capabilities.ItemHandler.BLOCK, bus, front);
                    helper.assertTrue(items.insertItem(0, new ItemStack(Items.RAW_IRON, 64), false).isEmpty(), "bus refused");
                })
                .thenExecuteAfter(80, () -> helper.assertTrue(car[0].countItem(Items.RAW_IRON) == 0, "loads without power"))
                .thenExecute(() -> {
                    var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, front);
                    energy.changeEnergy(energy.getEnergyCapacity());
                })
                .thenWaitUntil(() -> helper.assertTrue(car[0].countItem(Items.RAW_IRON) == 64, "holds " + car[0].countItem(Items.RAW_IRON)))
                .thenExecute(() -> {
                    var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, front);
                    helper.assertTrue(energy.getEnergyStored() < energy.getEnergyCapacity(), "cost nothing");
                    level.setBlockAndUpdate(middle.relative(front, -3).above(4).relative(front.getClockWise(), 2), Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(!loader[0].isFormed(), "formed without a post"))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    helper.assertTrue(rail.remove(edge[0]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 1200)
    public static void hoppersDoNotReachIntoCars(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 from = TrainGameTest.lane(helper, 7), stands = from.add(0, 0.5, 30), cart = from.add(4, 0.5, 30);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-8, 0, -8), from.add(8, 0, 68));
        ForcedChunks.set(level, chunks, true);
        RailLevel rail = RailLevel.get(level);
        int[] edge = new int[1];
        RailCar[] car = new RailCar[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    car[0] = TrainGameTest.car(helper, "rail_wagon", stands);
                    level.addFreshEntity(new MinecartChest(level, cart.x, cart.y, cart.z));
                })
                .thenWaitUntil(() -> helper.assertTrue(car[0].isRailed() && HopperBlockEntity.getContainerAt(level, BlockPos.containing(cart)) != null, "no chest cart in reach"))
                .thenExecute(() -> {
                    helper.assertTrue(car[0].hasContainer() && car[0].getBoundingBox().contains(car[0].position().add(0, 1, 0)), "wagon has no hold here");
                    helper.assertTrue(HopperBlockEntity.getContainerAt(level, BlockPos.containing(car[0].position().add(0, 1, 0))) == null, "a hopper reaches the wagon");
                    Set<Item> made = level.getRecipeManager().getRecipes().stream().map(recipe -> recipe.value().getResultItem(level.registryAccess()).getItem()).collect(Collectors.toSet());
                    for (String small : List.of("rail_loader", "rail_unloader", "rail_fluid", "rail_crane", "rail_charger", "rail_pump")) {
                        helper.assertTrue(!made.contains(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("combinedassault", small))), small + " can be crafted");
                    }
                    helper.assertTrue(made.contains(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("combinedassault", "rail_signal"))), "signal cannot be crafted");
                    for (var station : List.of(RailStations.LOADER, RailStations.UNLOADER, RailStations.FLUID, RailStations.CRANE, RailStations.CHARGER, RailStations.SHOP)) {
                        helper.assertTrue(made.contains(station.asStack().getItem()), station.getId() + " cannot be crafted");
                    }
                    var substation = level.getRecipeManager().getRecipes().stream().map(recipe -> recipe.value())
                            .filter(recipe -> recipe.getResultItem(level.registryAccess()).is(BuiltInRegistries.ITEM.get(RailStations.SUBSTATION))).toList();
                    helper.assertTrue(substation.size() == 1 && substation.getFirst().getIngredients().stream().anyMatch(part -> part.test(GTMachines.TRANSFORMER[GTValues.EV].asStack())),
                            substation.size() + " substation recipes, or not from an EV transformer");
                    level.getEntitiesOfClass(MinecartChest.class, new AABB(cart, cart).inflate(3)).forEach(Entity::discard);
                    car[0].discard();
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(rail.remove(edge[0]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 1200)
    public static void theUnloaderEmptiesAWagonIntoItsBus(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        Vec3 from = TrainGameTest.lane(helper, 2);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-8, 0, 0), from.add(8, 0, 60));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 30));
        Direction front = Direction.WEST;
        BlockPos hatch = middle.relative(front, 6).relative(front.getClockWise(), -1), bus = middle.relative(front, 6).relative(front.getClockWise(), 1);
        BlockPos post = middle.relative(front, -3).above(4).relative(front.getClockWise(), 4);
        int[] edge = new int[1];
        long[] spent = new long[1];
        RailCar[] car = new RailCar[1];
        RailUnloaderMachine[] unloader = new RailUnloaderMachine[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    unloader[0] = (RailUnloaderMachine) build(level, middle, front, RailUnloaderMachine.SLICES, RailStations.UNLOADER.getBlock(),
                            GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock());
                    car[0] = TrainGameTest.car(helper, "rail_wagon", from.add(0, 0.5, 30));
                })
                .thenWaitUntil(() -> helper.assertTrue(unloader[0].isFormed(), "not formed"))
                .thenWaitUntil(() -> helper.assertTrue(car[0].isRailed(), "not on the track"))
                .thenExecute(() -> {
                    helper.assertTrue(unloader[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6, "grab at " + unloader[0].middle());
                    helper.assertTrue(unloader[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                    ItemHandlerHelper.insertItemStacked(car[0].getItemHandler(), new ItemStack(Items.RAW_IRON, 64), false);
                })
                .thenExecuteAfter(80, () -> helper.assertTrue(car[0].countItem(Items.RAW_IRON) == 64, "takes without power"))
                .thenExecute(() -> supply(level, hatch, front))
                .thenWaitUntil(() -> {
                    spent[0] += supply(level, hatch, front);
                    helper.assertTrue(car[0].countItem(Items.RAW_IRON) == 0, "still in the wagon");
                })
                .thenExecute(() -> {
                    helper.assertTrue(spent[0] > 0, "cost nothing");
                    level.setBlockAndUpdate(post, Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(!unloader[0].isFormed(), "formed without a post"))
                .thenExecute(() -> {
                    helper.assertTrue(!unloader[0].unloading().samples().isEmpty(), "lost the load with the structure");
                    level.setBlockAndUpdate(post, frame().defaultBlockState());
                })
                .thenWaitUntil(() -> {
                    supply(level, hatch, front);
                    var items = level.getCapability(Capabilities.ItemHandler.BLOCK, bus, front);
                    int count = 0;
                    for (int slot = 0; slot < items.getSlots(); slot++) {
                        count += items.getStackInSlot(slot).getCount();
                    }
                    helper.assertTrue(count == 64, "bus holds " + count);
                })
                .thenWaitUntil(() -> helper.assertTrue(unloader[0].unloading().idle(), "still moving"))
                .thenExecute(() -> {
                    for (int stack = 0; stack < 8; stack++) {
                        ItemHandlerHelper.insertItemStacked(car[0].getItemHandler(), new ItemStack(Items.RAW_COPPER, 64), false);
                    }
                })
                .thenWaitUntil(() -> {
                    supply(level, hatch, front);
                    helper.assertTrue(car[0].countItem(Items.RAW_COPPER) < 512, "takes nothing into the rest of the bus");
                })
                .thenWaitUntil(() -> {
                    supply(level, hatch, front);
                    helper.assertTrue(unloader[0].unloading().idle(), "waits over a full bus");
                })
                .thenExecute(() -> {
                    helper.assertTrue(car[0].countItem(Items.RAW_COPPER) == 320, "wagon holds " + car[0].countItem(Items.RAW_COPPER));
                })
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    helper.assertTrue(rail.remove(edge[0]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 1200)
    public static void theFluidStationFollowsItsHatch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        Vec3 from = TrainGameTest.lane(helper, 3);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-8, 0, 0), from.add(8, 0, 60));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 30));
        Direction front = Direction.WEST;
        BlockPos power = middle.relative(front, 6).relative(front.getClockWise(), -2), hatch = middle.relative(front, 6).relative(front.getClockWise(), 2);
        int[] edge = new int[1];
        long[] spent = new long[1];
        RailCar[] car = new RailCar[1];
        RailFluidMachine[] station = new RailFluidMachine[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    station[0] = (RailFluidMachine) build(level, middle, front, RailFluidMachine.SLICES, RailStations.FLUID.getBlock(),
                            GTMachines.FLUID_IMPORT_HATCH[GTValues.LV].getBlock());
                    car[0] = TrainGameTest.car(helper, "rail_tanker", from.add(0, 0.5, 30));
                })
                .thenWaitUntil(() -> helper.assertTrue(station[0].isFormed(), "not formed"))
                .thenWaitUntil(() -> helper.assertTrue(car[0].isRailed(), "not on the track"))
                .thenExecute(() -> {
                    helper.assertTrue(station[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6, "drawn at " + station[0].middle());
                    helper.assertTrue(station[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                    var fluids = level.getCapability(Capabilities.FluidHandler.BLOCK, hatch, front);
                    helper.assertTrue(fluids.fill(new FluidStack(Fluids.WATER, 4000), IFluidHandler.FluidAction.EXECUTE) == 4000, "hatch refused");
                })
                .thenExecuteAfter(80, () -> helper.assertTrue(water(car[0]) == 0 && station[0].tank().getFluidAmount() == 4000,
                        "without power: car " + water(car[0]) + ", tank " + station[0].tank().getFluidAmount()))
                .thenExecute(() -> supply(level, power, front))
                .thenWaitUntil(() -> {
                    spent[0] += supply(level, power, front);
                    helper.assertTrue(water(car[0]) == 4000, "car holds " + water(car[0]));
                })
                .thenExecute(() -> {
                    helper.assertTrue(spent[0] > 0, "cost nothing");
                    level.setBlockAndUpdate(hatch, facing(GTMachines.FLUID_EXPORT_HATCH[GTValues.LV].getBlock(), front));
                })
                .thenWaitUntil(() -> {
                    supply(level, power, front);
                    helper.assertTrue(station[0].isFormed() && water(car[0]) == 0, "car still holds " + water(car[0]));
                })
                .thenWaitUntil(() -> {
                    int there = level.getCapability(Capabilities.FluidHandler.BLOCK, hatch, front).getFluidInTank(0).getAmount();
                    helper.assertTrue(there == 4000, "hatch holds " + there);
                })
                .thenExecute(() -> level.setBlockAndUpdate(middle.relative(front, 3).above(4).relative(front.getClockWise(), 2), Blocks.AIR.defaultBlockState()))
                .thenExecuteAfter(5, () -> helper.assertTrue(!station[0].isFormed(), "formed without a post"))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    helper.assertTrue(rail.remove(edge[0]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "powerline_arena", timeoutTicks = 2400)
    public static void aChargingMultiblockFillsALocomotive(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        Vec3 from = TrainGameTest.lane(helper, 8);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-8, 0, 0), from.add(8, 0, 60));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 30));
        Direction front = Direction.WEST;
        BlockPos power = middle.relative(front, 5).relative(front.getClockWise(), -1);
        int[] edge = new int[1];
        long[] spent = new long[1];
        RailCar[] car = new RailCar[1];
        RailChargerMachine[] station = new RailChargerMachine[1];
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    station[0] = (RailChargerMachine) build(level, middle, front, RailChargerMachine.SLICES, RailStations.CHARGER.getBlock(), null);
                    car[0] = TrainGameTest.car(helper, "rail_battery", from.add(0, 0.5, 30));
                    car[0].setEnergy(car[0].maxEnergy() / 2);
                })
                .thenWaitUntil(() -> helper.assertTrue(station[0].isFormed(), "not formed"))
                .thenWaitUntil(() -> helper.assertTrue(car[0].isRailed(), "not on the track"))
                .thenExecute(() -> {
                    helper.assertTrue(station[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6, "drawn at " + station[0].middle());
                    helper.assertTrue(station[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(station[0].charging().lowered(1) == 0 && car[0].rawEnergy() <= car[0].maxEnergy() / 2, "charges without power"))
                .thenWaitUntil(() -> {
                    spent[0] += supply(level, power, front);
                    helper.assertTrue(car[0].rawEnergy() > 0.999 * car[0].maxEnergy(), "energy " + car[0].rawEnergy() + ", stored " + station[0].stored());
                })
                .thenExecute(() -> {
                    // half of 2.4 MFE at 4 FE an EU
                    long used = spent[0] - station[0].stored() - GTCapabilityHelper.getEnergyContainer(level, power, front).getEnergyStored();
                    helper.assertTrue(Math.abs(used - 300_000) < 1_000, "used " + used);
                    level.setBlockAndUpdate(power, facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.HV].getBlock(), front));
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(!station[0].isFormed(), "formed with an HV hatch"))
                .thenExecute(() -> car[0].discard())
                .thenWaitUntil(() -> helper.assertTrue(rail.trains().of(car[0].getUUID()) == null, "left behind"))
                .thenExecute(() -> {
                    helper.assertTrue(rail.remove(edge[0]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    /** Chunk sent to a player before the station's first tick. */
    @GameTest(template = "powerline_arena")
    public static void aStationSentEarlyShowsItsState(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (Block station : List.of(RailStations.SHOP.getBlock(), RailStations.CRANE.getBlock(), RailStations.LOADER.getBlock(),
                RailStations.UNLOADER.getBlock(), RailStations.FLUID.getBlock(), RailStations.CHARGER.getBlock())) {
            BlockEntity machine = ((EntityBlock) station).newBlockEntity(helper.absolutePos(new BlockPos(2, 2, 2)),
                    station.defaultBlockState());
            machine.setLevel(level);
            machine.getUpdateTag(level.registryAccess());
            CompoundTag shown = machine instanceof RailShopMachine shop ? shop.shown : ((RailStationMachine) machine).shown;
            helper.assertFalse(shown.isEmpty(), station + " shows nothing");
        }
        helper.succeed();
    }

    /** Hatch and bus in the footing beside the cabinet. */
    private static RailShopMachine shop(ServerLevel level, BlockPos middle, Direction front) {
        BlockPos controller = null;
        String[][] slices = RailShopMachine.SLICES;
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                for (int x = 0; x < 16; x++) {
                    BlockPos at = middle.relative(front, x - 11).above(y).relative(front.getClockWise(), z - 10);
                    BlockState state = switch (slices[z][y].charAt(x)) {
                        case 'S' -> x == 15 && z == 9 ? facing(GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), front)
                                : x == 15 && z == 11 ? facing(GTMachines.ITEM_IMPORT_BUS[GTValues.HV].getBlock(), front)
                                : GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'F' -> frame().defaultBlockState();
                        case 'G' -> GTBlocks.CASING_STEEL_GEARBOX.getDefaultState();
                        case 'P' -> GTBlocks.CASING_STEEL_PIPE.getDefaultState();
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
        level.setBlockAndUpdate(controller, facing(RailStations.SHOP.getBlock(), front));
        return (RailShopMachine) level.getBlockEntity(controller);
    }

    /** Builds a wagon onto the first track, waits with the next while it stands there, lifts it over, repairs it. */
    @GameTest(template = "powerline_arena", timeoutTicks = 6000)
    public static void theWorkshopBuildsMovesAndRepairs(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RailLevel rail = RailLevel.get(level);
        Vec3 from = TrainGameTest.lane(helper, 9), aside = new Vec3(7, 0, 0);
        List<ChunkPos> chunks = ForcedChunks.along(from.add(-16, 0, 0), from.add(16, 0, 60));
        ForcedChunks.set(level, chunks, true);
        BlockPos middle = BlockPos.containing(from.add(0, 0, 30));
        Direction front = Direction.WEST;
        BlockPos power = middle.relative(front, 4).relative(front.getClockWise(), -1), bus = middle.relative(front, 4).relative(front.getClockWise(), 1);
        int[] edge = new int[2];
        RailShopMachine[] shop = new RailShopMachine[1];
        Hoisting.Refusal[] told = new Hoisting.Refusal[1];
        AABB hall = new AABB(middle).inflate(12);
        GTRecipe recipe = VehicleFactoryRecipes.RAIL_SHOP.get().recipeBuilder(WFCore.id("test_wagon")).EUt(30).duration(400)
                .inputItems(new ItemStack(Items.IRON_BLOCK, 4)).outputItems(PackagedVehicleItem.of(ResourceLocation.parse("combinedassault:rail_wagon"))).build();
        helper.startSequence()
                .thenWaitUntil(ForcedChunks.ticking(level, chunks))
                .thenExecute(() -> {
                    edge[1] = TrainGameTest.lay(helper, from.add(aside), 60);
                    shop[0] = shop(level, middle, front);
                })
                .thenWaitUntil(() -> helper.assertTrue(shop[0].isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(shop[0].middle().distanceTo(Vec3.atBottomCenterOf(middle)) < 1e-6 && shop[0].lift() == Direction.EAST, "drawn at " + shop[0].middle());
                    helper.assertTrue(shop[0].machinery().stream().noneMatch(at -> level.getBlockState(at).isAir()), "hides air");
                })
                .thenExecuteAfter(30, () -> {
                    supply(level, power, front);
                    shop[0].getRecipeLogic().setupRecipe(recipe);
                    helper.assertTrue(shop[0].getRecipeLogic().isIdle(), "builds without a track");
                    edge[0] = TrainGameTest.lay(helper, from, 60);
                    ItemHandlerHelper.insertItemStacked(level.getCapability(Capabilities.ItemHandler.BLOCK, bus, front), new ItemStack(Items.IRON_BLOCK, 8), false);
                })
                .thenExecuteAfter(30, () -> {
                    shop[0].getRecipeLogic().setupRecipe(recipe);
                    helper.assertTrue(shop[0].getRecipeLogic().isWorking(), "does not build");
                })
                .thenWaitUntil(() -> {
                    supply(level, power, front);
                    helper.assertTrue(car(level, hall) != null && car(level, hall).isRailed(), "no wagon, step " + shop[0].hoisting().step() + ", " + shop[0].getRecipeLogic().getProgress());
                })
                .thenExecuteAfter(100, () -> {
                    RailCar car = car(level, hall);
                    helper.assertTrue(car.position().distanceTo(Vec3.atBottomCenterOf(middle)) < 0.5, "stands at " + car.position().subtract(from));
                    shop[0].getRecipeLogic().setupRecipe(recipe);
                    helper.assertTrue(shop[0].getRecipeLogic().isIdle(), "builds into a standing car");
                })
                .thenWaitUntil(() -> {
                    supply(level, power, front);
                    helper.assertTrue(!shop[0].hoisting().busy(), "hoists busy");
                })
                .thenExecute(() -> shop[0].hoisting().shift(level, shop[0].middle(), shop[0].lift(), 0, refusal -> told[0] = refusal))
                .thenWaitUntil(() -> {
                    supply(level, power, front);
                    RailCar car = car(level, hall);
                    helper.assertTrue(told[0] == Hoisting.Refusal.NONE && !shop[0].hoisting().busy() && car.isRailed() && car.getX() - from.x > 6.9, "told " + told[0] + " at " + car.position().subtract(from));
                })
                .thenExecute(() -> {
                    RailCar car = car(level, hall);
                    VehicleSystems.cells(car).forEach(cell -> cell.members().forEach(member -> member.setHealth(member.maxHealth() * 0.6F)));
                    helper.assertTrue(damaged(car), "not damaged");
                    ItemHandlerHelper.insertItemStacked(level.getCapability(Capabilities.ItemHandler.BLOCK, bus, front),
                            new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gtceu", "steel_plate")), 32), false);
                })
                .thenWaitUntil(() -> {
                    supply(level, power, front);
                    helper.assertTrue(!damaged(car(level, hall)), "still damaged");
                })
                .thenExecute(() -> car(level, hall).discard())
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(rail.remove(edge[0]) && rail.remove(edge[1]), "track still held");
                    ForcedChunks.set(level, chunks, false);
                })
                .thenSucceed();
    }

    private static boolean damaged(RailCar car) {
        return VehicleSystems.cells(car).stream().anyMatch(cell -> cell.ratio() < 1);
    }

    private static RailCar car(ServerLevel level, AABB in) {
        return level.getEntitiesOfClass(RailCar.class, in).stream().findFirst().orElse(null);
    }

    /** A hatch holds a second of work. Returns what was missing. */
    private static long supply(ServerLevel level, BlockPos hatch, Direction front) {
        var energy = GTCapabilityHelper.getEnergyContainer(level, hatch, front);
        return energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
    }

    private static int water(RailCar car) {
        return car.cargoTank().getFluidInTank(0).getAmount();
    }
}

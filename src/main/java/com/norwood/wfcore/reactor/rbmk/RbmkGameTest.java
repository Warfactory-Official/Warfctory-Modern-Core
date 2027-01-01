package com.norwood.wfcore.reactor.rbmk;

import com.wf.wflib.hazard.api.LivingHazardProps;
import com.wf.wflib.radiation.api.RadiationField;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.RodControls;
import com.norwood.wfcore.reactor.ScramControls;
import com.wf.wflib.carry.api.Carry;
import com.wf.wflib.probe.api.ProbeActions;
import com.mojang.authlib.GameProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.IItemHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class RbmkGameTest {

    private static final BlockPos BASE = new BlockPos(4, 3, 4);
    private static final int SOURCE_AT = 3 * RbmkSim.WIDTH + 3, LEU_AT = RbmkSim.WIDTH + 1;
    private static final RbmkShape SQUARE = RbmkShape.of("PSPSPSPSP", "SFSFSFSFS", "PSPSPSPSP", "SFSFSFSFS", "PSPSPSPSP", "SFSFSFSFS",
            "PSPSPSPSP", "SFSFSFSFS", "PSPSPSPSP");
    private static final RbmkShape BENT = RbmkShape.of("RRRR   ", "RFSR   ", "RSFSSRR", "RFSFSFR", "RRRRRRR");

    /** Palette of {@link RbmkShape#slices}. */
    public static Map<Character, BlockState> palette() {
        Map<Character, BlockState> palette = new HashMap<>(Map.of('S', RbmkContent.RBMK.getBlock().defaultBlockState(),
                RbmkShape.BASE, RbmkContent.CASING.getDefaultState(), RbmkShape.WALL, RbmkContent.CASING.getDefaultState()));
        for (var block : List.of(RbmkContent.BLANK, RbmkContent.FUEL_CHANNEL, RbmkContent.STEAM_CHANNEL, RbmkContent.CONTROL_ROD, RbmkContent.AUTO_ROD,
                RbmkContent.MODERATOR, RbmkContent.REFLECTOR, RbmkContent.ABSORBER, RbmkContent.COOLER, RbmkContent.IRRADIATION_CHANNEL)) {
            palette.put((char) ('0' + RbmkContent.columnType(block.get())), block.getDefaultState());
        }
        return palette;
    }

    public static RbmkMachine build(GameTestHelper helper, BlockPos base, RbmkShape shape) {
        return ReactorTestRig.build(helper, base, RbmkMachine.class, shape.slices(), palette(), Map.of(RbmkShape.BASE, List.of(
                GTMachines.FLUID_IMPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                GTMachines.FLUID_EXPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    private static RbmkMachine build(GameTestHelper helper) {
        return build(helper, BASE, SQUARE);
    }

    private static void stack(RbmkMachine machine, int side, int back, Block block) {
        for (int up = 0; up < RbmkMachine.HEIGHT; up++) {
            machine.getLevel().setBlockAndUpdate(machine.getBlockPos().relative(machine.getFrontFacing().getClockWise(), side).above(up - 1)
                    .relative(machine.getFrontFacing().getOpposite(), back), block.defaultBlockState());
        }
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 200)
    public static void anRbmkOfAnyOutlineFormsAndGrows(GameTestHelper helper) {
        RbmkMachine machine = build(helper, BASE, BENT);
        BlockPos[] rod = new BlockPos[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    helper.assertTrue(machine.shape().wide == 7 && machine.shape().deep == 5 && machine.rodGrid() == 7, "wrong size");
                    helper.assertTrue(machine.rodChannels().size() == 5, "channels " + machine.rodChannels().size());
                    machine.seatRod(LEU_AT, RbmkContent.LEU.asStack());
                    rod[0] = machine.column(LEU_AT, 0);
                    for (int back = 0; back <= 6; back++) stack(machine, -5, back, RbmkContent.CASING.get());
                    for (int back = 1; back <= 5; back++) stack(machine, -4, back, RbmkContent.REFLECTOR.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed() && machine.shape().wide == 8, "did not grow"))
                .thenExecute(() -> {
                    int now = LEU_AT + 1;
                    helper.assertTrue(machine.column(now, 0).equals(rod[0]) && machine.rodIn(now).is(RbmkContent.LEU.get()), "rod moved");
                    stack(machine, -2, 3, RbmkContent.CASING.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(!machine.isFormed(), "formed round a hole"))
                .thenExecute(() -> stack(machine, -2, 3, RbmkContent.BLANK.get()))
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed again"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 100)
    public static void rbmkRodsGoInByHand(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rbmk"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    Carry.set(player, RbmkContent.LEU.asStack());
                    reach(player, machine, RodControls.ROD);
                    helper.assertTrue(machine.rodIn(LEU_AT).isEmpty(), "through the lid");
                    reach(player, machine, RodControls.LID);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.rodsOpen(LEU_AT), "lid shut"))
                .thenExecute(() -> {
                    helper.assertTrue(machine.rodChannels().stream().filter(each -> machine.rodsOpen(each.slot())).count() == 1, "opened others too");
                    reach(player, machine, RodControls.ROD);
                    helper.assertTrue(machine.rodIn(LEU_AT).is(RbmkContent.LEU.get()) && !Carry.carrying(player), "not put in");
                    reach(player, machine, RodControls.ROD);
                    helper.assertTrue(machine.rodIn(LEU_AT).isEmpty() && Carry.carried(player).is(RbmkContent.LEU.get()), "not taken out");
                    reach(player, machine, RodControls.LID);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.getLid(LEU_AT, 1) == 0, "lid open"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 400)
    public static void anIrradiationChannelTurnsThoriumIntoUranium(GameTestHelper helper) {
        GTRecipe recipe = Irradiation.RECIPES.recipeBuilder(WFCore.id("test_irradiation")).inputItems(TagPrefix.dust, GTMaterials.Thorium, 2)
                .outputItems(TagPrefix.dust, GTMaterials.Uranium238).outputFluids(GTMaterials.Helium.getFluid(50)).addData(Irradiation.FLUX, 300).build();
        ItemStack thorium = ChemicalHelper.get(TagPrefix.dust, GTMaterials.Thorium, 3), uranium = ChemicalHelper.get(TagPrefix.dust, GTMaterials.Uranium238);
        var manager = helper.getLevel().getRecipeManager();
        var before = List.copyOf(manager.getRecipes());
        var with = new ArrayList<>(before);
        with.add(new RecipeHolder<>(WFCore.id("test_irradiation"), recipe));
        manager.replaceRecipes(with);
        RbmkMachine machine = ReactorTestRig.build(helper, BASE, RbmkMachine.class, RbmkShape.of("RSR", "FIF", "RSR").slices(), palette(),
                Map.of(RbmkShape.BASE, List.of(
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_EXPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState(),
                        GTMachines.ITEM_IMPORT_BUS[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_EXPORT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                        GTMachines.ITEM_EXPORT_BUS[GTValues.EV].getBlock().defaultBlockState())));
        int channel = RbmkSim.WIDTH + 1;
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    IItemHandler bus = buses(helper, machine).stream().filter(each -> each.insertItem(0, thorium.copy(), true).isEmpty()).findFirst().orElseThrow();
                    bus.insertItem(0, thorium.copy(), false);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.getTargets().getStackInSlot(channel).getCount() == 2, "not taken in"))
                .thenIdle(25)
                .thenExecute(() -> {
                    helper.assertTrue(machine.getTargets().getStackInSlot(channel).getCount() == 2 && machine.level(channel) == 0, "worked without neutrons");
                    machine.seatRod(RbmkSim.WIDTH, RbmkContent.SOURCE.asStack());
                })
                .thenWaitUntil(() -> helper.assertTrue(buses(helper, machine).stream().anyMatch(bus -> holds(bus, uranium)), "nothing came out"))
                .thenExecute(() -> {
                    helper.assertTrue(machine.getTargets().getStackInSlot(channel).isEmpty(), "still holds it");
                    helper.assertTrue(buses(helper, machine).stream().anyMatch(bus -> holds(bus, thorium.copyWithCount(1))), "took too much");
                    helper.assertTrue(machine.cells("F").stream().map(pos -> helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, machine.getFrontFacing()))
                            .anyMatch(tank -> tank != null && tank.getFluidInTank(0).is(GTMaterials.Helium.getFluid()) && tank.getFluidInTank(0).getAmount() == 50), "no gas");
                    manager.replaceRecipes(before);
                })
                .thenSucceed();
    }

    private static List<IItemHandler> buses(GameTestHelper helper, RbmkMachine machine) {
        return machine.cells("F").stream().map(pos -> helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, machine.getFrontFacing()))
                .filter(bus -> bus != null && bus.getSlots() > 0).toList();
    }

    private static boolean holds(IItemHandler bus, ItemStack what) {
        for (int slot = 0; slot < bus.getSlots(); slot++) if (ItemStack.matches(bus.getStackInSlot(slot), what)) return true;
        return false;
    }

    private static void reach(FakePlayer player, RbmkMachine machine, ResourceLocation action) {
        var channel = machine.rodChannels().stream().filter(each -> each.slot() == LEU_AT).findFirst().orElseThrow();
        player.setPos(channel.top().add(1, 0, 0));
        ProbeActions.forget(player);
        ProbeActions.perform(RodControls.under(channel), -1, action, RodControls.arg(machine, channel), "", player);
    }

    private static void load(RbmkMachine machine) {
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (machine.columnType(i) == RbmkSim.FUEL) {
                machine.getRods().storage.setStackInSlot(i, i == SOURCE_AT ? RbmkContent.SOURCE.asStack() :
                        RbmkContent.LEU.asStack());
            }
        }
    }

    private static void flow(GameTestHelper helper, RbmkMachine machine, boolean watered) {
        FluidStack water = new FluidStack(GTMaterials.DistilledWater.getFluid(), 500);
        for (BlockPos pos : machine.cells("F")) {
            IFluidHandler tank = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, machine.getFrontFacing());
            if (tank == null) continue;
            tank.drain(new FluidStack(GTMaterials.Steam.getFluid(), Integer.MAX_VALUE), IFluidHandler.FluidAction.EXECUTE);
            if (watered && tank.getFluidInTank(0).getAmount() < water.getAmount()) tank.fill(water.copy(), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    private static int water(GameTestHelper helper, RbmkMachine machine, FluidStack fill) {
        for (BlockPos pos : machine.cells("F")) {
            IFluidHandler tank = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos,
                    machine.getFrontFacing());
            if (tank == null) continue;
            if (!fill.isEmpty() && tank.fill(fill.copy(), IFluidHandler.FluidAction.EXECUTE) > 0) return 1;
            if (fill.isEmpty() && tank.getFluidInTank(0).is(GTMaterials.Steam.getFluid())) {
                return tank.getFluidInTank(0).getAmount();
            }
        }
        return 0;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 100)
    public static void theRbmkForms(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        helper.succeedWhen(() -> {
            helper.assertTrue(machine.isFormed(), "not formed");
            helper.assertTrue(machine.columnType(LEU_AT) == RbmkSim.FUEL, "grid not read");
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 2400)
    public static void theRbmkMakesSteamAndAz5StopsIt(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        int[] flux = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    water(helper, machine, new FluidStack(GTMaterials.DistilledWater.getFluid(), 64_000));
                    load(machine);
                })
                .thenWaitUntil(() -> helper.assertTrue(water(helper, machine, FluidStack.EMPTY) > 0, "no steam"))
                .thenExecute(() -> {
                    flux[0] = machine.desk().getInt("flux");
                    helper.assertTrue(flux[0] > 0, "no flux");
                    var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "az5"));
                    player.setPos(machine.scramButton().add(Vec3.atLowerCornerOf(machine.getFrontFacing().getNormal()).scale(2)).subtract(0, 1.6, 0));
                    ProbeActions.forget(player);
                    ProbeActions.perform(machine.scramBlock(), -1, ScramControls.SCRAM, RodControls.arg(machine, machine.scramBlock()), "", player);
                    helper.assertTrue(!machine.isWorkingEnabled(), "not scrammed");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 1800)
    public static void lostWaterEmptiesTheSteamChannels(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> load(machine))
                .thenExecuteFor(1200, () -> flow(helper, machine, true))
                .thenExecute(() -> helper.assertTrue(machine.desk().getInt("power") > 0 && machine.voids() == 0, "empty with water: " + machine.voids()))
                .thenExecuteFor(300, () -> flow(helper, machine, false))
                .thenExecute(() -> helper.assertTrue(machine.voids() > 0.9 && machine.desk().getBoolean("dry"), "still wet: " + machine.voids()))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 400)
    public static void anOpenLidIrradiates(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        LivingEntity[] pig = new LivingEntity[1];
        double[] ground = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    load(machine);
                    pig[0] = helper.spawnWithNoFreeWill(EntityType.PIG, helper.relativeVec(Vec3.atBottomCenterOf(machine.column(LEU_AT, RbmkMachine.HEIGHT))));
                })
                .thenExecuteFor(120, () -> flow(helper, machine, true))
                .thenExecute(() -> {
                    helper.assertTrue(machine.flux(LEU_AT) > 0, "no flux");
                    LivingHazardProps.setRadiation(pig[0], 0);
                })
                .thenExecuteFor(40, () -> flow(helper, machine, true))
                .thenExecute(() -> {
                    ground[0] = LivingHazardProps.getRadiation(pig[0]);
                    double found = RadiationField.dose(helper.getLevel(), pig[0].blockPosition());
                    helper.assertTrue(LivingHazardProps.getRadiation(pig[0]) < found * 40 / 20 * 1.2 + 0.1, LivingHazardProps.getRadiation(pig[0]) + " through the lid, field " + found);
                    machine.turnLid(LEU_AT);
                })
                .thenExecuteFor(20, () -> flow(helper, machine, true))
                .thenExecute(() -> LivingHazardProps.setRadiation(pig[0], 0))
                .thenExecuteFor(40, () -> flow(helper, machine, true))
                .thenExecute(() -> {
                    double open = LivingHazardProps.getRadiation(pig[0]), least = machine.flux(LEU_AT) * RbmkContent.OPEN_DOSE.get();
                    helper.assertTrue(open - ground[0] > least, ground[0] + " shut, " + open + " open, want " + least);
                    pig[0].discard();
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 100)
    public static void theRbmkSurvivesSaveAndLoad(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> load(machine))
                .thenIdle(45)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = machine.saveWithFullMetadata(registries);
                    double worn = burnup(machine);
                    machine.getRods().storage.setStackInSlot(LEU_AT, net.minecraft.world.item.ItemStack.EMPTY);
                    machine.loadWithComponents(saved, registries);
                    helper.assertTrue(worn > 0 && burnup(machine) == worn, "wear lost");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk", timeoutTicks = 2000)
    public static void theDeskWarnsOfACoreAz5CanNotSave(GameTestHelper helper) {
        RbmkMachine machine = build(helper, BASE, RbmkShape.EXAMPLE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    load(machine);
                    for (int g = 0; g < RbmkSim.GROUPS; g++) machine.moveGroup(g, 1);
                })
                .thenExecuteFor(900, () -> {
                    flow(helper, machine, true);
                    machine.desk();
                })
                .thenExecute(() -> {
                    helper.assertTrue(!machine.desk().getBoolean("loose"), "warns of the uranium core");
                    for (int i = 0; i < RbmkSim.SIZE; i++) {
                        if (machine.columnType(i) == RbmkSim.FUEL && i != SOURCE_AT) machine.getRods().storage.setStackInSlot(i, RbmkContent.MOX.asStack());
                    }
                })
                .thenExecuteFor(500, () -> {
                    flow(helper, machine, true);
                    machine.desk();
                })
                .thenExecute(() -> helper.assertTrue(machine.desk().getBoolean("loose") && machine.desk().getString("state").equals("loose"), "no warning for MOX"))
                .thenSucceed();
    }

    private static double burnup(RbmkMachine machine) {
        return com.norwood.wfcore.reactor.ReactorFuelState.of(machine.getRods().storage.getStackInSlot(LEU_AT)).burnup();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "reactor_rbmk_melt", timeoutTicks = 2000)
    public static void aDryRbmkMeltsDown(GameTestHelper helper) {
        RbmkMachine machine = build(helper);
        double limit = RbmkContent.MAX_HEAT.get(), power = RbmkContent.BLAST_POWER.get();
        BlockPos fuel = machine.column(LEU_AT, 0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    RbmkContent.TUNING.set("column_meltdown_celsius", 150);
                    RbmkContent.TUNING.set("meltdown_blast_power", 2);
                    load(machine);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        helper.getLevel().getBlockState(fuel).is(ReactorContent.CORIUM.get()), "no corium"))
                .thenExecute(() -> {
                    RbmkContent.TUNING.set("column_meltdown_celsius", limit);
                    RbmkContent.TUNING.set("meltdown_blast_power", power);
                })
                .thenSucceed();
    }
}

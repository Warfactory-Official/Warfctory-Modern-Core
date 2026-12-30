package com.norwood.wfcore.power.steam_turbine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import java.util.Arrays;
import com.norwood.wfcore.power.climate.ClimateTestBiomes;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.mojang.authlib.GameProfile;
import com.norwood.wfcore.power.turbine.RotorControls;
import com.norwood.wfcore.power.turbine.ThrownRotorEntity;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.SteamGrade;
import com.wf.wflib.probe.api.ProbeActions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class SteamTurbineGameTest {

    private static final String BATCH = "reactor_steam_turbine";
    private static final BlockPos BASE = new BlockPos(1, 2, 6);

    private static SteamTurbineMachine build(GameTestHelper helper) {
        BlockState casing = GTBlocks.CASING_STEEL_TURBINE.getDefaultState();
        return ReactorTestRig.build(helper, BASE, SteamTurbineMachine.class, SteamTurbineSize.LARGE.slices,
                Map.of('S', SteamTurbineContent.STEAM_TURBINE.getBlock().defaultBlockState(), 'C', casing,
                        'H', casing),
                Map.of('C', List.of(GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_EXPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.ENERGY_OUTPUT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    private static void rotor(SteamTurbineMachine machine, int stage) {
        rotor(machine, stage, GTMaterials.Titanium.get());
    }

    private static void rotor(SteamTurbineMachine machine, int stage, Material material) {
        machine.getRotors().setStackInSlot(stage, TurbineRotors.rotor(material, machine.size() == SteamTurbineSize.SMALL));
    }

    private static IFluidHandler hatch(GameTestHelper helper, SteamTurbineMachine machine, int side) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, machine.cell(side, 0, 0),
                Direction.NORTH);
    }

    private static void formed(GameTestHelper helper, SteamTurbineMachine machine) {
        helper.assertTrue(machine.isFormed(), "not formed");
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void steamTurbineForms(GameTestHelper helper) {
        SteamTurbineMachine machine = build(helper);
        helper.succeedWhen(() -> formed(helper, machine));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 600)
    public static void steamTurbineMakesPowerAndExhaust(GameTestHelper helper) {
        SteamTurbineMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    rotor(machine, 2);
                    hatch(helper, machine, 0).fill(SteamGrade.HIGH_PRESSURE.stack(64_000), FluidAction.EXECUTE);
                    hatch(helper, machine, 1).fill(GTMaterials.Lubricant.getFluid(1_000), FluidAction.EXECUTE);
                    machine.setValve(100);
                    machine.setSpeed(0.69);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(machine.getOutput() > 0, "no power, speed " + machine.getSpeed());
                    FluidStack exhaust = hatch(helper, machine, 2).getFluidInTank(0);
                    helper.assertTrue(exhaust.is(SteamGrade.LOW.fluid()), "no exhaust: " + exhaust);
                })
                .thenSucceed();
    }

    private static void onSite(GameTestHelper helper, ResourceKey<Biome> biome, int... expected) {
        ClimateTestBiomes.paint(helper, new BlockPos(5, 3, 8), biome);
        SteamTurbineMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    helper.assertTrue(Arrays.equals(machine.climate, expected), "site " + Arrays.toString(machine.climate));
                    rotor(machine, 2);
                    rotor(machine, 3);
                    hatch(helper, machine, 0).fill(SteamGrade.HIGH_PRESSURE.stack(64_000), FluidAction.EXECUTE);
                    hatch(helper, machine, 1).fill(GTMaterials.Lubricant.getFluid(1_000), FluidAction.EXECUTE);
                    machine.setValve(100);
                    machine.setSpeed(0.69);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.getOutput() > 0, "no power, speed " + machine.getSpeed()))
                .thenExecute(() -> ClimateTestBiomes.paint(helper, new BlockPos(5, 3, 8), Biomes.PLAINS))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_hot", timeoutTicks = 600)
    public static void hotSiteCostsWater(GameTestHelper helper) {
        onSite(helper, Biomes.DESERT, -30, -100, 0);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_cold", timeoutTicks = 600)
    public static void coldSiteSpinsUpSlowerForMorePower(GameTestHelper helper) {
        onSite(helper, Biomes.SNOWY_PLAINS, 30, 0, 200);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void steamTurbineStrongRotorTakesFarMoreSteam(GameTestHelper helper) {
        SteamTurbineMachine machine = build(helper);
        int[] titanium = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    rotor(machine, 1);
                    hatch(helper, machine, 0).fill(SteamGrade.SUPERHEATED.stack(64_000), FluidAction.EXECUTE);
                    machine.setValve(100);
                })
                .thenExecuteAfter(3, () -> {
                    titanium[0] = machine.getSteamUse();
                    helper.assertTrue(titanium[0] > 0, "titanium takes no steam");
                    rotor(machine, 1, GTMaterials.HSSE.get());
                })
                .thenExecuteAfter(3, () -> helper.assertTrue(machine.getSteamUse() > 8 * titanium[0],
                        "titanium " + titanium[0] + ", HSS-E " + machine.getSteamUse()))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void steamTurbineKeepsStateOverReload(GameTestHelper helper) {
        SteamTurbineMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    rotor(machine, 0);
                    machine.setValve(40);
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = machine.saveWithFullMetadata(registries);
                    machine.setValve(0);
                    machine.getRotors().setStackInSlot(0, ItemStack.EMPTY);
                    machine.loadWithComponents(saved, registries);
                    helper.assertTrue(machine.getValve() == 40, "valve " + machine.getValve());
                    helper.assertTrue(!machine.getRotors().getStackInSlot(0).isEmpty(), "rotor lost");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_throw", timeoutTicks = 200)
    public static void steamTurbineOverspeedThrowsTheRotor(GameTestHelper helper) {
        double power = SteamTurbineContent.BURST_POWER.get(), debris = SteamTurbineContent.DEBRIS.get();
        SteamTurbineContent.TUNING.set("throw_explosion_power", 1);
        SteamTurbineContent.TUNING.set("throw_debris_blocks", 0);
        SteamTurbineMachine machine = build(helper);
        BlockPos controller = machine.getBlockPos();
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    rotor(machine, 3);
                    machine.setSpeed(1.4);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        helper.getLevel().getBlockEntity(controller) != machine, "still standing"))
                .thenExecute(() -> {
                    List<ThrownRotorEntity> thrown = helper.getLevel().getEntitiesOfClass(ThrownRotorEntity.class, new AABB(controller).inflate(16));
                    helper.assertTrue(thrown.size() == 1 && TurbineRotors.isLarge(thrown.getFirst().rotor()), "flying rotors: " + thrown.size());
                    thrown.forEach(Entity::discard);
                    SteamTurbineContent.TUNING.set("throw_explosion_power", power);
                    SteamTurbineContent.TUNING.set("throw_debris_blocks", debris);
                })
                .thenSucceed();
    }

    private static SteamTurbineMachine buildSmall(GameTestHelper helper) {
        BlockState casing = GTBlocks.CASING_BRONZE_BRICKS.getDefaultState();
        return ReactorTestRig.build(helper, new BlockPos(6, 2, 5), SteamTurbineMachine.class, SteamTurbineSize.SMALL.slices,
                Map.of('S', SteamTurbineContent.SMALL.getBlock().defaultBlockState(), 'C', casing, 'H', casing),
                Map.of('C', List.of(GTMachines.FLUID_IMPORT_HATCH[GTValues.ULV].getBlock().defaultBlockState(),
                        GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock().defaultBlockState())));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 600)
    public static void smallSteamTurbineRunsOnPlainSteam(GameTestHelper helper) {
        SteamTurbineMachine machine = buildSmall(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    rotor(machine, 1, GTMaterials.Bronze.get());
                    hatch(helper, machine, 0).fill(SteamGrade.LOW.stack(8_000), FluidAction.EXECUTE);
                    machine.setValve(100);
                    machine.setSpeed(0.7);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.getOutput() > 0, "no power, speed " + machine.getSpeed()))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void turbineRotorsSwapByProbeOnlyAtRest(GameTestHelper helper) {
        SteamTurbineMachine machine = buildSmall(helper);
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fitter"));
        Runnable fit = () -> {
            BlockPos block = RotorControls.block(player, player.getEyePosition(), machine, 1);
            ProbeActions.forget(player);
            ProbeActions.perform(block, -1, RotorControls.ROTOR, RotorControls.arg(machine, block, 1, false), "", player);
        };
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    Vec3 rotor = machine.rotorAt(1);
                    player.setPos(rotor.x + 2.5, machine.getBlockPos().getY(), rotor.z);
                    player.getInventory().clearContent();
                    player.getInventory().add(TurbineRotors.rotor(GTMaterials.Titanium.get(), false));
                    fit.run();
                    helper.assertTrue(machine.getRotors().getStackInSlot(1).isEmpty(), "took a large rotor");
                    player.getInventory().add(TurbineRotors.rotor(GTMaterials.Invar.get(), true));
                    machine.setSpeed(0.5);
                    fit.run();
                    helper.assertTrue(machine.getRotors().getStackInSlot(1).isEmpty(), "fitted while turning");
                    machine.setSpeed(0);
                    fit.run();
                    helper.assertTrue(machine.rack().metal(1) != null, "not fitted at rest");
                    player.getInventory().clearContent();
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_spent", timeoutTicks = 200)
    public static void spentRotorLeavesAndTheTurbineStays(GameTestHelper helper) {
        SteamTurbineMachine machine = buildSmall(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    rotor(machine, 1, GTMaterials.Bronze.get());
                    ItemStack worn = machine.getRotors().getStackInSlot(1).copy();
                    worn.setDamageValue(worn.getMaxDamage() - 1);
                    machine.getRotors().setStackInSlot(1, worn);
                    machine.setSpeed(0.6);
                    machine.setValve(100);
                    hatch(helper, machine, 0).fill(SteamGrade.LOW.stack(8_000), FluidAction.EXECUTE);
                    machine.rack().wear(1, 0.98);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.getRotors().getStackInSlot(1).isEmpty(), "still fitted"))
                .thenExecute(() -> {
                    helper.assertTrue(machine.isFormed() && !machine.isWorkingEnabled(), "turbine lost or still switched on");
                    List<ThrownRotorEntity> thrown = helper.getLevel().getEntitiesOfClass(ThrownRotorEntity.class, new AABB(machine.getBlockPos()).inflate(16));
                    helper.assertTrue(thrown.size() == 1, "flying rotors: " + thrown.size());
                    thrown.forEach(Entity::discard);
                })
                .thenSucceed();
    }
}

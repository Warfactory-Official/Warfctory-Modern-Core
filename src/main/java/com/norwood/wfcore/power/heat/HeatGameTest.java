package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.climate.ClimateSettings;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.SteamGrade;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import com.wf.wflib.probe.api.ProbeActions;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import com.norwood.wfcore.common.data.WFMachines;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import java.util.function.Consumer;
import java.util.Set;
import java.util.HashSet;
import com.norwood.wfcore.common.sound.WFSounds;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.sounds.SoundEvent;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class HeatGameTest {

    private static final String BATCH = "reactor_heat";
    private static final BlockPos BASE = new BlockPos(8, 3, 8);
    private static final int BRASS_HEAT = 975, STEEL_HEAT = 1420;

    private static <T extends HeaterMachine> T bed(GameTestHelper helper, HeatBed kind, Class<T> type, BlockState hatch, int level) {
        T bed = ReactorTestRig.build(helper, BASE.offset(-(kind.width / 2), 0, -(kind.width / 2)), type, kind.slices,
                Map.of('S', HeatContent.BEDS.get(kind).getBlock().defaultBlockState(), 'C', kind.casing.get().defaultBlockState(), 'B', kind.casing.get().defaultBlockState(),
                        'F', kind.glowing.get().defaultBlockState(), 'K', kind.core.get().defaultBlockState()),
                Map.of('C', List.of(hatch)));
        helper.assertTrue(bed.isFormed(), kind + " not formed");
        bed.setLevelSetting(level);
        return bed;
    }

    private static FirePitMachine pit(GameTestHelper helper, int air) {
        return bed(helper, HeatBed.BRICK, FirePitMachine.class, HeatBed.BRICK.casing.get().defaultBlockState(), air);
    }

    private static FireboxMachine firebox(GameTestHelper helper, HeatBed kind, int damper) {
        if (kind == HeatBed.BRICK) {
            FirePitMachine pit = pit(helper, damper);
            pit.fuels.setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
            return pit;
        }
        FireboxMachine firebox = bed(helper, kind, FireboxMachine.class, GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), damper);
        for (var part : firebox.getParts()) {
            if (part instanceof ItemBusPartMachine bus) bus.getInventory().setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
        }
        return firebox;
    }

    private static BoilerMachine boiler(GameTestHelper helper, BoilerKind kind, BlockState... hatches) {
        BlockState casing = kind.casing.get().defaultBlockState();
        BoilerMachine boiler = ReactorTestRig.build(helper, BASE.offset(-(kind.width / 2), 2, -(kind.width / 2)), BoilerMachine.class, kind.slices,
                Map.of('S', HeatContent.BOILERS.get(kind).getBlock().defaultBlockState(), 'C', casing, 'D', casing, 'H', casing, 'P', kind.pipe.get().defaultBlockState()),
                Map.of('C', List.of(hatches)));
        helper.assertTrue(boiler.isFormed(), kind + " not formed");
        return boiler;
    }

    /** Fills {@code in} and empties everything else of the boiler; returns what came out. */
    private static FluidStack serve(BoilerMachine boiler, FluidStack in) {
        FluidStack out = FluidStack.EMPTY;
        for (var part : boiler.getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) {
                    for (var tank : ((NotifiableFluidTank) cap).getStorages()) {
                        if (handlers.getHandlerIO() == IO.IN) tank.fill(in.copy(), IFluidHandler.FluidAction.EXECUTE);
                        else out = tank.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
                    }
                }
            }
        }
        return out;
    }

    private static BlockState input(int tier) {
        return GTMachines.FLUID_IMPORT_HATCH[tier].getBlock().defaultBlockState();
    }

    private static BlockState output(int tier) {
        return GTMachines.FLUID_EXPORT_HATCH[tier].getBlock().defaultBlockState();
    }

    /** After a second of running, {@code boiler} makes {@code grade} out of {@code rate} EU/t. */
    private static void makes(GameTestHelper helper, HeaterMachine bed, BoilerMachine boiler, FluidStack in, SteamGrade grade, double euPerMb, double rate) {
        int[] made = new int[1];
        int start = 60, end = 160;
        int[] tick = new int[1];
        helper.onEachTick(() -> {
            FluidStack out = serve(boiler, in);
            helper.assertTrue(out.isEmpty() || out.getFluid() == grade.fluid(), "made " + out);
            if (++tick[0] > start && tick[0] <= end) made[0] += out.getAmount();
        });
        helper.runAfterDelay(end + 5, () -> {
            double got = made[0] * euPerMb / (end - start);
            helper.assertTrue(Math.abs(got - rate) < rate * 0.05, got + " EU/t instead of " + rate);
            helper.assertTrue(boiler.readout(BoilerMachine.STATE) == BoilerMachine.RUNNING, "state " + boiler.readout(BoilerMachine.STATE));
            helper.assertTrue(boiler.readout(BoilerMachine.SUPPLY) > 500, "supply " + boiler.readout(BoilerMachine.SUPPLY));
            int state = bed.readout(HeaterMachine.STATE);
            helper.assertTrue(state == HeaterMachine.RUNNING || state == HeaterMachine.TOO_HIGH, "bed state " + state);
            helper.assertTrue(bed.readout(HeaterMachine.FUEL) > 0 && bed.readout(HeaterMachine.MADE) > 0.8 * rate, "bed makes " + bed.readout(HeaterMachine.MADE));
            boolean pit = bed instanceof FirePitMachine;
            for (BlockPos pos : bed.cells(pit ? "K" : "F")) {
                helper.assertTrue(helper.getLevel().getBlockState(pos).getValue(pit ? BlockStateProperties.LIT : GTBlockStateProperties.ACTIVE), "does not glow");
            }
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_deep", timeoutTicks = 300)
    public static void aDeepBoilerMakesLessSteamOfTheSameHeat(GameTestHelper helper) {
        double free = ClimateSettings.DEPTH_FREE.get(), full = ClimateSettings.DEPTH_FULL.get();
        ClimateSettings.TUNING.set("boiler_depth_without_loss", -2_000);
        ClimateSettings.TUNING.set("boiler_depth_of_most_loss", -1_000);
        FireboxMachine pit = firebox(helper, HeatBed.BRICK, 6);
        BoilerMachine boiler = boiler(helper, BoilerKind.SMALL, input(GTValues.LV), output(GTValues.LV));
        ClimateSettings.TUNING.set("boiler_depth_without_loss", free);
        ClimateSettings.TUNING.set("boiler_depth_of_most_loss", full);
        int most = (int) Math.round(0.85 * BoilerKind.SMALL.rate.get() / SteamGrade.LOW.euPerMb);
        helper.assertTrue(boiler.fullSteamRate() == most, "promises " + boiler.fullSteamRate() + ", not " + most);
        int[] made = new int[1], tick = new int[1];
        helper.onEachTick(() -> {
            int out = serve(boiler, new FluidStack(Fluids.WATER, 8_000)).getAmount();
            if (++tick[0] > 60 && tick[0] <= 160) made[0] += out;
        });
        helper.runAfterDelay(165, () -> {
            helper.assertTrue(Math.abs(made[0] / 100.0 - most) < 0.05 * most, made[0] / 100.0 + " mB/t instead of " + most);
            helper.assertTrue(pit.readout(HeaterMachine.MADE) > 0.8 * BoilerKind.SMALL.rate.get(), "saves heat: " + pit.readout(HeaterMachine.MADE));
            helper.succeed();
        });
    }

    private static PrimitiveAlloyerMachine alloyer(GameTestHelper helper) {
        BlockState brick = GTBlocks.CASING_PRIMITIVE_BRICKS.getDefaultState();
        PrimitiveAlloyerMachine alloyer = ReactorTestRig.build(helper, BASE.offset(-1, 2, -1), PrimitiveAlloyerMachine.class, PrimitiveAlloyerMachine.SLICES,
                Map.of('S', WFMachines.PRIMITIVE_ALLOYER.getBlock().defaultBlockState(), 'C', brick, 'D', brick, 'K', brick),
                Map.of('C', List.of(GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), GTMachines.FLUID_EXPORT_HATCH[GTValues.LV].getBlock().defaultBlockState())));
        helper.assertTrue(alloyer.isFormed(), "alloyer not formed");
        alloyer.hearth.warm(BRASS_HEAT);
        for (var part : alloyer.getParts()) {
            if (part instanceof ItemBusPartMachine bus) {
                bus.getInventory().setStackInSlot(0, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Copper, 48));
                bus.getInventory().setStackInSlot(1, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Zinc, 16));
            }
        }
        return alloyer;
    }

    /** Every stack on a fuelled fire pit except those in {@code bedless}. */
    private static LargeBlastFurnaceMachine blastFurnace(GameTestHelper helper, int sides, int air, int bedless, BlockState... hatches) {
        for (int stack = 0; stack < BlastFurnaceShape.STACKS; stack++) {
            if (!BlastFurnaceShape.has(sides, stack) || (bedless & 1 << stack) != 0) continue;
            HeatBed kind = HeatBed.BRICK;
            FirePitMachine pit = ReactorTestRig.build(helper, BASE.offset(BlastFurnaceShape.APART * stack - 6, 0, -1), FirePitMachine.class, kind.slices,
                    Map.of('S', HeatContent.BEDS.get(kind).getBlock().defaultBlockState(), 'C', kind.casing.get().defaultBlockState(), 'B', kind.casing.get().defaultBlockState(),
                            'F', kind.glowing.get().defaultBlockState(), 'K', kind.core.get().defaultBlockState()), Map.of());
            helper.assertTrue(pit.isFormed(), "pit " + stack + " not formed");
            pit.setLevelSetting(air);
            pit.fuels.setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
        }
        BlockState brick = GTBlocks.CASING_PRIMITIVE_BRICKS.getDefaultState();
        int from = BlastFurnaceShape.has(sides, 0) ? 0 : BlastFurnaceShape.APART;
        LargeBlastFurnaceMachine furnace = ReactorTestRig.build(helper, BASE.offset(from - 6, 2, -1), LargeBlastFurnaceMachine.class, BlastFurnaceShape.slices(sides),
                Map.of('S', WFMachines.LARGE_BLAST_FURNACE.getBlock().defaultBlockState(), 'B', brick, 'C', brick), Map.of('C', List.of(hatches)));
        helper.assertTrue(furnace.isFormed(), "furnace not formed");
        for (Hearth hearth : furnace.hearths) hearth.warm(STEEL_HEAT);
        furnace.charge.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        furnace.charge.setStackInSlot(1, new ItemStack(Items.COAL, 64));
        return furnace;
    }

    private static void smeltsAt(GameTestHelper helper, LargeBlastFurnaceMachine furnace, int percent) {
        helper.runAfterDelay(100, () -> {
            int speed = furnace.readout(LargeBlastFurnaceMachine.SPEED), done = furnace.getRecipeLogic().getProgress();
            helper.assertTrue(speed <= percent * 1.02 && speed >= percent * 0.6, "speed " + speed + ", state " + furnace.readout(LargeBlastFurnaceMachine.STATE));
            helper.runAfterDelay(100, () -> {
                int steps = furnace.getRecipeLogic().getProgress() - done;
                helper.assertTrue(steps <= percent * 1.02 && steps >= percent * 0.7, steps + " steps in 100 ticks");
                helper.succeed();
            });
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void oneBlastStackRunsOnOnePit(GameTestHelper helper) {
        LargeBlastFurnaceMachine furnace = blastFurnace(helper, BlastFurnaceShape.NONE, 6, 0);
        helper.assertTrue(furnace.getRecipeLogic() != null && !furnace.has(0) && !furnace.has(2), "has side stacks");
        smeltsAt(helper, furnace, 100);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void threeBlastStacksAddUp(GameTestHelper helper) {
        smeltsAt(helper, blastFurnace(helper, BlastFurnaceShape.BOTH, 6, 0), 300);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void aStackWithoutABedAddsNothing(GameTestHelper helper) {
        LargeBlastFurnaceMachine furnace = blastFurnace(helper, BlastFurnaceShape.BOTH, 6, 1);
        helper.runAfterDelay(90, () -> helper.assertTrue(furnace.readout(LargeBlastFurnaceMachine.HEARTH) == LargeBlastFurnaceMachine.BEDLESS, "sees a bed"));
        smeltsAt(helper, furnace, 200);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void aBlastFurnaceMakesIngots(GameTestHelper helper) {
        LargeBlastFurnaceMachine furnace = blastFurnace(helper, BlastFurnaceShape.BOTH, 6, 0);
        furnace.charge.setStackInSlot(0, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.WroughtIron, 8));
        furnace.charge.setStackInSlot(1, ChemicalHelper.get(TagPrefix.gem, GTMaterials.Coke, 8));
        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.made.getStackInSlot(0).is(ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Steel).getItem()), "made " + furnace.made.getStackInSlot(0));
            helper.assertTrue(helper.getTick() > 150, "too fast: " + helper.getTick());
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void aFluidHatchTakesLiquidSteel(GameTestHelper helper) {
        LargeBlastFurnaceMachine furnace = blastFurnace(helper, BlastFurnaceShape.BOTH, 6, 0, output(GTValues.LV));
        furnace.charge.setStackInSlot(0, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.WroughtIron, 8));
        furnace.charge.setStackInSlot(1, ChemicalHelper.get(TagPrefix.gem, GTMaterials.Coke, 8));
        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.readout(LargeBlastFurnaceMachine.OUTLET) > 0, "no liquid steel, made " + furnace.made.getStackInSlot(0));
            helper.assertTrue(!furnace.made.getStackInSlot(0).is(ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Steel).getItem()), "ingots too");
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void aBlastFurnaceGrowsAndShrinks(GameTestHelper helper) {
        LargeBlastFurnaceMachine furnace = blastFurnace(helper, BlastFurnaceShape.BOTH, 6, 0);
        BlockPos loose = furnace.base(2).above(BlastFurnaceShape.height(2) - 1).north();
        helper.getLevel().removeBlock(loose, false);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(furnace.isFormed() && furnace.has(0) && !furnace.has(2), "did not shrink");
            helper.getLevel().setBlockAndUpdate(loose, GTBlocks.CASING_PRIMITIVE_BRICKS.getDefaultState());
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(furnace.isFormed() && furnace.has(0) && furnace.has(2), "did not grow");
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void aFirePitMeltsBrass(GameTestHelper helper) {
        firebox(helper, HeatBed.BRICK, 3);
        PrimitiveAlloyerMachine alloyer = alloyer(helper);
        helper.succeedWhen(() -> {
            helper.assertTrue(alloyer.readout(PrimitiveAlloyerMachine.OUTLET) > 500, "no brass, state " + alloyer.readout(PrimitiveAlloyerMachine.STATE));
            helper.assertTrue(alloyer.metal() == GTMaterials.Brass.getFluid(), "melts " + alloyer.metal());
            helper.assertTrue(helper.getTick() > 70, "faster than the pit's heat allows: " + helper.getTick());
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void bronzeIsMostlyCopper(GameTestHelper helper) {
        electricBed(helper, 1000);
        PrimitiveAlloyerMachine alloyer = alloyer(helper);
        for (var part : alloyer.getParts()) {
            if (part instanceof ItemBusPartMachine bus) bus.getInventory().setStackInSlot(1, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Tin, 16));
        }
        helper.succeedWhen(() -> {
            helper.assertTrue(alloyer.readout(PrimitiveAlloyerMachine.OUTLET) > 500, "no bronze, state " + alloyer.readout(PrimitiveAlloyerMachine.STATE));
            helper.assertTrue(alloyer.metal() == GTMaterials.Bronze.getFluid(), "melts " + alloyer.metal());
            for (var part : alloyer.getParts()) {
                if (part instanceof ItemBusPartMachine bus) helper.assertTrue(bus.getInventory().getStackInSlot(0).isEmpty() && bus.getInventory().getStackInSlot(1).isEmpty(), "metal left over");
            }
        });
    }

    private static ElectricHeaterMachine electricBed(GameTestHelper helper, int celsius) {
        ElectricHeaterMachine bed = bed(helper, HeatBed.ELECTRIC, ElectricHeaterMachine.class, GTMachines.ENERGY_INPUT_HATCH[GTValues.HV].getBlock().defaultBlockState(), 8);
        helper.onEachTick(() -> {
            for (var part : bed.getParts()) {
                if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.setEnergyStored(hatch.energyContainer.getEnergyCapacity());
            }
        });
        bed.setThermostat(celsius);
        return bed;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void theRightHeatWastesNothing(GameTestHelper helper) {
        ElectricHeaterMachine bed = electricBed(helper, 1000);
        PrimitiveAlloyerMachine alloyer = alloyer(helper);
        int[] brass = new int[1];
        helper.onEachTick(() -> {
            for (var part : alloyer.getParts()) {
                if (part instanceof ItemBusPartMachine bus) {
                    bus.getInventory().setStackInSlot(0, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Copper, 64));
                    bus.getInventory().setStackInSlot(1, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Zinc, 64));
                    continue;
                }
                for (var handlers : part.getRecipeHandlers()) {
                    for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) {
                        brass[0] += ((NotifiableFluidTank) cap).getStorages()[0].drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE).getAmount();
                    }
                }
            }
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(bed.readout(HeaterMachine.STATE) == HeaterMachine.RUNNING && bed.isBurning(), "bed state " + bed.readout(HeaterMachine.STATE));
            helper.assertTrue(alloyer.readout(PrimitiveAlloyerMachine.LOST) == 0 && alloyer.slag.getStackInSlot(0).isEmpty(), "slag at " + alloyer.hearth.celsius());
            helper.assertTrue(brass[0] >= 8 * 64 * 144, "only " + brass[0] + " mB of brass");
            helper.assertTrue(Math.abs(alloyer.hearth.celsius() - 1000) < 12, "not held: " + alloyer.hearth.celsius());
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void tooMuchHeatBurnsMetalToSlag(GameTestHelper helper) {
        electricBed(helper, 1800);
        PrimitiveAlloyerMachine alloyer = alloyer(helper);
        alloyer.hearth.warm(1800);
        for (var part : alloyer.getParts()) {
            if (part instanceof ItemBusPartMachine bus) {
                bus.getInventory().setStackInSlot(0, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Copper, 3 * 16));
                bus.getInventory().setStackInSlot(1, ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Zinc, 16));
            }
        }
        helper.runAfterDelay(150, () -> {
            int slag = alloyer.slag.getStackInSlot(0).getCount(), brass = 0;
            for (var part : alloyer.getParts()) {
                for (var handlers : part.getRecipeHandlers()) {
                    for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) brass += ((NotifiableFluidTank) cap).getStorages()[0].getFluidAmount();
                }
            }
            int whole = 4 * 16;
            helper.assertTrue(slag == (int) (0.4 * whole), slag + " slag");
            helper.assertTrue(brass == 144 * (whole - slag), brass + " mB of brass with " + slag + " slag");
            helper.assertTrue(alloyer.slag.getStackInSlot(0).is(HeatContent.SLAG.get("brass").get()), "wrong slag");
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void noFirePitIsEverPerfect(GameTestHelper helper) {
        FirePitMachine pit = pit(helper, 6);
        helper.runAfterDelay(5, () -> {
            int[][] wanted = { { 900, 1050 }, { 950, 1100 }, { 1080, 1230 }, { 1400, 1550 } };
            for (int[] range : wanted) {
                HeatRange metal = new HeatRange(range[0], range[1]);
                for (int level = 1; level <= pit.maxLevel(); level++) {
                    pit.setLevelSetting(level);
                    double off = 0;
                    for (int time = 0; time < 220; time++) {
                        double celsius = pit.temperature() + pit.flicker(time);
                        off += 1 - metal.speed(celsius) + metal.loss(celsius);
                        helper.assertTrue(range[0] < 1400 || metal.loss(celsius) == 0, "burns steel at " + celsius);
                    }
                    helper.assertTrue(off > 0, "perfect at " + pit.temperature() + " for " + range[0]);
                }
                double least = 1;
                for (int level = 1; level <= pit.maxLevel(); level++) {
                    pit.setLevelSetting(level);
                    double off = 0;
                    for (int time = 0; time < 220; time++) off += (1 - metal.speed(pit.temperature() + pit.flicker(time)) + metal.loss(pit.temperature() + pit.flicker(time))) / 220;
                    least = Math.min(least, off);
                }
                helper.assertTrue(least < 0.17, "hopeless for " + range[0] + ": " + least);
            }
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void noTwoBedsBurnAlike(GameTestHelper helper) {
        for (int temper = 1; temper < 0xFFFF; temper += 97) {
            for (HeatBed kind : new HeatBed[] { HeatBed.BRICK, HeatBed.STEEL, HeatBed.OIL }) {
                HeatContent.Fire fire = HeatContent.FIRES.get(kind);
                int most = kind == HeatBed.OIL ? 8 : 6;
                double step = (fire.high().get() - fire.low().get()) / (most - 1), off = fire.quirk().get();
                for (int level = 2; level <= most; level++) {
                    helper.assertTrue(step + off * (HeaterMachine.quirk(temper, level) - HeaterMachine.quirk(temper, level - 1)) > 20, kind + " " + temper + " is no hotter at " + level);
                }
            }
        }
        FirePitMachine pit = pit(helper, 3);
        helper.runAfterDelay(5, () -> {
            double before = pit.temperature();
            helper.assertTrue(Math.abs(before - 880) <= 40 && before != 880, "at " + before);
            helper.assertTrue(pit.output(77, pit.maxLevel()) == 1, "full pit is not exact");
            var world = helper.getLevel();
            var again = (FirePitMachine) BlockEntity.loadStatic(pit.getBlockPos(), pit.getBlockState(), pit.saveWithFullMetadata(world.registryAccess()), world.registryAccess());
            again.setLevel(world);
            again.tickReactor(world);
            helper.assertTrue(again.temperature() == before, "after loading at " + again.temperature());
            for (int temper = 1; temper < 0xFFFF; temper += 97) {
                for (int level = 1; level < pit.maxLevel(); level++) {
                    double share = pit.output(temper, level);
                    helper.assertTrue(Math.abs(share - 1) <= 0.08 && share != 1, temper + " makes " + share);
                    helper.assertTrue(level * share < (level + 1) * pit.output(temper, level + 1), temper + " makes less at " + (level + 1));
                }
            }
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void anAlloyerWaitsForItsFire(GameTestHelper helper) {
        FireboxMachine pit = firebox(helper, HeatBed.BRICK, 3);
        PrimitiveAlloyerMachine alloyer = alloyer(helper);
        helper.runAfterDelay(50, () -> pit.setWorkingEnabled(false));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(alloyer.readout(PrimitiveAlloyerMachine.STATE) == PrimitiveAlloyerMachine.COLD, "state " + alloyer.readout(PrimitiveAlloyerMachine.STATE));
            int melted = alloyer.readout(PrimitiveAlloyerMachine.PROGRESS);
            helper.assertTrue(melted > 200 && melted < 1000, "melted " + melted);
            pit.setWorkingEnabled(true);
        });
        helper.runAfterDelay(110, () -> helper.succeedWhen(() -> helper.assertTrue(alloyer.readout(PrimitiveAlloyerMachine.OUTLET) > 500, "does not go on")));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void aBedTellsWhatIsWrong(GameTestHelper helper) {
        FirePitMachine pit = pit(helper, 3);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(pit.readout(HeaterMachine.STATE) == HeaterMachine.NO_FUEL, "empty: " + pit.readout(HeaterMachine.STATE));
            helper.assertTrue(!helper.getLevel().getBlockState(pit.base()).getValue(BlockStateProperties.LIT), "burns without fuel");
            pit.fuels.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        });
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(pit.readout(HeaterMachine.STATE) == HeaterMachine.UNUSED, "no boiler: " + pit.readout(HeaterMachine.STATE));
            pit.setLevelSetting(0);
        });
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(pit.readout(HeaterMachine.STATE) == HeaterMachine.TURNED_DOWN, "shut: " + pit.readout(HeaterMachine.STATE));
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void smokeNeedsAWayOut(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        for (BlockPos at : BlockPos.betweenClosed(4, 3, 4, 10, 8, 10)) {
            boolean wall = at.getX() % 6 == 4 || at.getZ() % 6 == 4 || at.getY() == 3 || at.getY() == 8;
            helper.setBlock(at, !wall ? Blocks.AIR : at.getY() == 8 ? Blocks.GLASS : Blocks.STONE);
        }
        BlockPos mouth = helper.absolutePos(new BlockPos(7, 5, 7)), high = new BlockPos(4, 7, 7), low = new BlockPos(4, 4, 7);
        helper.assertTrue(!Flue.draws(world, mouth), "draws through glass");
        helper.assertTrue(Flue.room(world, mouth).size() == 100, "room of " + Flue.room(world, mouth).size());

        RoomSmoke smoke = new RoomSmoke();
        int half = (int) (100 / HeatContent.SMOKE_BLOCKS.get());
        for (int i = 0; i < half; i++) smoke.tick(world, List.of(mouth), 10);
        helper.assertTrue(smoke.reaches(mouth.above(2).getCenter()) && !smoke.reaches(mouth.below().getCenter()), "half full: " + smoke.level());
        for (int i = 0; i <= half; i++) smoke.tick(world, List.of(mouth), 10);
        helper.assertTrue(smoke.reaches(mouth.below().getCenter()), "full: " + smoke.level());

        helper.setBlock(low, Blocks.AIR);
        helper.assertTrue(!Flue.draws(world, mouth), "sinks");
        helper.setBlock(high, Blocks.GLASS_PANE);
        helper.assertTrue(!Flue.draws(world, mouth), "draws through a pane");
        helper.setBlock(high, Blocks.IRON_BARS);
        helper.assertTrue(Flue.draws(world, mouth), "bars hold it");
        for (int i = 0; i < 10 + 2 * HeatContent.SMOKE_CLEARS.asInt(); i++) smoke.tick(world, List.of(mouth), 10);
        helper.assertTrue(smoke.level() == 0, "stays: " + smoke.level());
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void aFullBedKeepsBurningAndLosesHeat(GameTestHelper helper) {
        FirePitMachine pit = pit(helper, 6);
        pit.fuels.setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
        double full = HeatContent.BUFFER.get(), lost = full * HeatContent.BUFFER_LOSS.get();
        double[] before = new double[2];
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(pit.heat() > 0.99 * full, "not full: " + pit.heat());
            before[0] = pit.fuel;
        });
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(Math.abs(before[0] - pit.fuel - 40 * lost) < 2 * lost, "burnt " + (before[0] - pit.fuel));
            helper.assertTrue(pit.isBurning() && helper.getLevel().getBlockState(pit.base()).getValue(BlockStateProperties.LIT), "fire is out");
            pit.setLevelSetting(0);
            before[1] = pit.heat();
        });
        helper.runAfterDelay(260, () -> {
            helper.assertTrue(pit.heat() < 0.75 * before[1], "keeps " + pit.heat());
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void theCoverIsTheThrottle(GameTestHelper helper) {
        FirePitMachine pit = pit(helper, 4);
        BlockPos cover = pit.getBlockPos().below();
        helper.assertTrue(helper.getLevel().getBlockState(cover).getValue(PitCoverBlock.AIR) == 4, "cover does not follow the level");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockHitResult hit = new BlockHitResult(cover.getCenter(), Direction.NORTH, cover, false);
        helper.getLevel().getBlockState(cover).useWithoutItem(helper.getLevel(), player, hit);
        helper.assertTrue(pit.getLevelSetting() == 5, "click: " + pit.getLevelSetting());
        player.setShiftKeyDown(true);
        for (int i = 0; i < 2; i++) helper.getLevel().getBlockState(cover).useWithoutItem(helper.getLevel(), player, hit);
        helper.assertTrue(pit.getLevelSetting() == 3 && helper.getLevel().getBlockState(cover).getValue(PitCoverBlock.AIR) == 3, "sneak: " + pit.getLevelSetting());
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void firstSteamFromCokeBricksAndBronze(GameTestHelper helper) {
        FireboxMachine bed = firebox(helper, HeatBed.BRICK, 6);
        makes(helper, bed, boiler(helper, BoilerKind.SMALL, input(GTValues.ULV), output(GTValues.ULV)), new FluidStack(Fluids.WATER, 4_000), SteamGrade.LOW, 0.5, 96);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void aSteelBedRunsASteelBoiler(GameTestHelper helper) {
        FireboxMachine bed = firebox(helper, HeatBed.STEEL, 6);
        makes(helper, bed, boiler(helper, BoilerKind.STEEL, input(GTValues.LV), output(GTValues.LV)), new FluidStack(Fluids.WATER, 4_000), SteamGrade.HIGH_PRESSURE, 2, 900);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void anOilBedRunsATungstensteelBoiler(GameTestHelper helper) {
        OilBurnerMachine bed = bed(helper, HeatBed.OIL, OilBurnerMachine.class, input(GTValues.HV), 8);
        helper.onEachTick(() -> {
            for (var part : bed.getParts()) {
                for (var handlers : part.getRecipeHandlers()) {
                    for (Object cap : handlers.getCapability(FluidRecipeCapability.CAP)) {
                        ((NotifiableFluidTank) cap).getStorages()[0].fill(new FluidStack(GTMaterials.LightFuel.getFluid(), 4_000), IFluidHandler.FluidAction.EXECUTE);
                    }
                }
            }
        });
        makes(helper, bed, boiler(helper, BoilerKind.TUNGSTENSTEEL, input(GTValues.HV), output(GTValues.HV)), new FluidStack(Fluids.WATER, 4_000), SteamGrade.SUPERHEATED, 8, 3_200);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void anElectricBedRunsASuperheater(GameTestHelper helper) {
        ElectricHeaterMachine bed = bed(helper, HeatBed.ELECTRIC, ElectricHeaterMachine.class, GTMachines.ENERGY_INPUT_HATCH[GTValues.HV].getBlock().defaultBlockState(), 8);
        helper.onEachTick(() -> {
            for (var part : bed.getParts()) {
                if (part instanceof EnergyHatchPartMachine hatch) hatch.energyContainer.setEnergyStored(hatch.energyContainer.getEnergyCapacity());
            }
        });
        makes(helper, bed, boiler(helper, BoilerKind.SUPERHEATER, input(GTValues.HV), output(GTValues.HV)), SteamGrade.HIGH_PRESSURE.stack(8_000), SteamGrade.SUPERHEATED, 6, 900);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void everyBoilerFormsAndTurnsItsGrades(GameTestHelper helper) {
        for (BoilerKind kind : BoilerKind.values()) {
            BoilerMachine boiler = boiler(helper, kind, input(GTValues.LV), output(GTValues.LV));
            SteamGrade first = boiler.grade();
            for (int i = 0; i <= kind.strongest.ordinal(); i++) {
                helper.assertTrue(boiler.grade().ordinal() <= kind.strongest.ordinal(), kind + " makes " + boiler.grade());
                boiler.turnGrade();
            }
            helper.assertTrue(boiler.grade() == first, kind + " ends at " + boiler.grade());
            for (String cells : new String[] { "S", "CDHP" }) boiler.cells(cells).forEach(pos -> helper.getLevel().removeBlock(pos, false));
        }
        helper.succeed();
    }

    private static StirlingMachine stirling(GameTestHelper helper, Material metal, int bar) {
        BlockState casing = GTBlocks.CASING_BRONZE_BRICKS.getDefaultState();
        StirlingMachine engine = ReactorTestRig.build(helper, BASE.offset(-1, 2, -1), StirlingMachine.class, StirlingMachine.SLICES,
                Map.of('S', StirlingContent.STIRLING.getBlock().defaultBlockState(), 'C', casing, 'H', casing),
                Map.of('C', List.of(GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock().defaultBlockState())));
        helper.assertTrue(engine.isFormed(), "stirling not formed");
        engine.plungerSlot().setStackInSlot(0, StirlingContent.plunger(metal));
        engine.setPressure(bar);
        return engine;
    }

    private static long stored(StirlingMachine engine) {
        return engine.getParts().stream().filter(EnergyHatchPartMachine.class::isInstance).mapToLong(part -> ((EnergyHatchPartMachine) part).energyContainer.getEnergyStored()).sum();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1200)
    public static void aStirlingOnAFirePitRuns(GameTestHelper helper) {
        pit(helper, 2).fuels.setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
        StirlingMachine engine = stirling(helper, GTMaterials.Bronze.get(), 3);
        helper.succeedWhen(() -> {
            helper.assertTrue(engine.readout(StirlingMachine.STATE) == StirlingMachine.RUNNING && engine.speed() > 0.5, "state " + engine.readout(StirlingMachine.STATE) + ", speed " + engine.speed());
            int made = engine.readout(StirlingMachine.OUTPUT), hot = engine.readout(StirlingMachine.CELSIUS);
            helper.assertTrue(made > 30 && made < 110 && hot < engine.readout(StirlingMachine.LIMIT), made + " tenths of an EU/t at " + hot);
            helper.assertTrue(stored(engine) > 0, "nothing in the hatch");
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1200)
    public static void tooMuchHeatShattersTheHotEnd(GameTestHelper helper) {
        firebox(helper, HeatBed.BRICK, 6);
        StirlingMachine engine = stirling(helper, GTMaterials.Bronze.get(), 6);
        boolean[] warned = new boolean[1];
        helper.succeedWhen(() -> {
            warned[0] |= engine.readout(StirlingMachine.STATE) == StirlingMachine.TOO_HOT;
            helper.assertTrue(engine.plungerSlot().getStackInSlot(0).isEmpty(), "still whole at " + engine.readout(StirlingMachine.CELSIUS));
            helper.assertTrue(warned[0], "no warning");
            helper.assertTrue(engine.stopped() && engine.isFormed(), "speed " + engine.speed());
            helper.assertTrue(engine.readout(StirlingMachine.STATE) == StirlingMachine.NO_PLUNGER, "state " + engine.readout(StirlingMachine.STATE));
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1200)
    public static void aBiggerBedDoesNotMakeAStirlingStronger(GameTestHelper helper) {
        firebox(helper, HeatBed.STEEL, 1);
        StirlingMachine engine = stirling(helper, GTMaterials.Steel.get(), StirlingMachine.MOST_BAR);
        int[] most = new int[1];
        helper.onEachTick(() -> most[0] = Math.max(most[0], engine.readout(StirlingMachine.OUTPUT)));
        helper.runAfterDelay(1_000, () -> {
            helper.assertTrue(engine.readout(StirlingMachine.STATE) == StirlingMachine.RUNNING, "state " + engine.readout(StirlingMachine.STATE));
            helper.assertTrue(most[0] > 120 && most[0] < 200, most[0] + " tenths of an EU/t");
            helper.succeed();
        });
    }

    private static void reach(ServerPlayer player, StirlingMachine engine, int side, boolean take) {
        Vec3 at = engine.head(side);
        player.setPos(at.x - 1.2, engine.getBlockPos().getY(), at.z);
        ProbeActions.forget(player);
        ProbeActions.perform(engine.headBlock(side), -1, StirlingControls.PLUNGER, StirlingControls.arg(engine, side, take), "", player);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1600)
    public static void handsSwapPlungersOfAStoppedStirling(GameTestHelper helper) {
        pit(helper, 2).fuels.setStackInSlot(0, new ItemStack(Items.COAL_BLOCK, 64));
        StirlingMachine engine = stirling(helper, GTMaterials.Bronze.get(), 3);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fitter"));
        ItemStack steel = StirlingContent.plunger(GTMaterials.Steel.get());
        var slot = engine.plungerSlot();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!engine.stopped(), "stands still"))
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.MAIN_HAND, steel.copy());
                    reach(player, engine, 0, false);
                    helper.assertTrue(!ItemStack.isSameItemSameComponents(slot.getStackInSlot(0), steel), "swapped while turning");
                    engine.setWorkingEnabled(false);
                })
                .thenWaitUntil(() -> helper.assertTrue(engine.stopped(), "still turning"))
                .thenExecute(() -> {
                    for (int side = 0; side < StirlingMachine.HEADS; side++) {
                        player.getInventory().clearContent();
                        player.setItemInHand(InteractionHand.MAIN_HAND, steel.copy());
                        reach(player, engine, side, false);
                        helper.assertTrue(ItemStack.isSameItemSameComponents(slot.getStackInSlot(0), steel), "not swapped at " + side);
                        helper.assertTrue(player.getInventory().countItem(steel.getItem()) == 1, "the old ones are lost at " + side);
                    }
                    player.getInventory().clearContent();
                    reach(player, engine, 0, true);
                    helper.assertTrue(slot.getStackInSlot(0).isEmpty() && player.getInventory().countItem(steel.getItem()) == 1, "not taken out");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 1200)
    public static void aBoilerWithoutAnOutletBursts(GameTestHelper helper) {
        firebox(helper, HeatBed.BRICK, 6);
        BoilerMachine boiler = boiler(helper, BoilerKind.SMALL, input(GTValues.LV));
        serve(boiler, new FluidStack(Fluids.WATER, 4_000));
        Set<SoundEvent> left = new HashSet<>(List.of(WFSounds.BOILER_WARM_UP.get(), WFSounds.BOILER_GROAN.get(), WFSounds.BOILER_VALVE.get(), WFSounds.BOILER_BURST.get()));
        Consumer<PlayLevelSoundEvent.AtPosition> ear = event -> {
            if (event.getLevel() == helper.getLevel() && event.getPosition().closerThan(boiler.getBlockPos().getCenter(), 8)) left.remove(event.getSound().value());
        };
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, ear);
        helper.succeedWhen(() -> {
            helper.assertTrue(boiler.isBurst() && boiler.readout(BoilerMachine.STATE) == BoilerMachine.BURST, "did not burst");
            NeoForge.EVENT_BUS.unregister(ear);
            helper.assertTrue(left.isEmpty(), "not heard: " + left);
        });
    }
}

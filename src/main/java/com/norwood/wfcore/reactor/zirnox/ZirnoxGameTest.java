package com.norwood.wfcore.reactor.zirnox;

import net.minecraft.world.entity.EntityType;
import com.norwood.wfcore.reactor.OpenCore;
import java.util.UUID;
import com.wf.wflib.carry.api.Carry;
import com.wf.wflib.hazard.api.LivingHazardProps;
import com.wf.wflib.probe.api.ProbeActions;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.RodHands;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.RodControls;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.screen.ControlScreenBlock;
import com.norwood.wfcore.screen.ControlScreenBlockEntity;
import com.norwood.wfcore.screen.ScreenContent;
import com.norwood.wfcore.screen.ScreenLog;
import com.norwood.wfcore.screen.ScreenPages;

import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ZirnoxGameTest {

    private static final String BATCH = "reactor_zirnox";
    private static final BlockPos BASE = new BlockPos(6, 2, 2);

    private static ZirnoxMachine build(GameTestHelper helper) {
        BlockState casing = ZirnoxContent.CASING.getDefaultState();
        BlockState graphite = ZirnoxContent.GRAPHITE.getDefaultState();
        return ReactorTestRig.build(helper, BASE, ZirnoxMachine.class, ZirnoxMachine.SLICES,
                Map.of('S', ZirnoxContent.ZIRNOX.getBlock().defaultBlockState(), 'C', casing, 'F', casing, 'X', casing,
                        'H', graphite, 'W', WFBlocks.CONCRETE_BASE.getDefaultState(),
                        'G', GTBlocks.CASING_GRATE.getDefaultState(), 'P', GTBlocks.CASING_STEEL_PIPE.getDefaultState(),
                        'B', ChemicalHelper.getBlock(TagPrefix.frameGt, GTMaterials.Steel).defaultBlockState()),
                Map.of('C', List.of(casing, casing,
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_IMPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.FLUID_EXPORT_HATCH[GTValues.HV].getBlock().defaultBlockState(),
                        GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
    }

    private static void fuel(ZirnoxMachine machine) {
        var rod = BuiltInRegistries.ITEM.get(WFCore.id("zirnox_rod_uranium"));
        for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
            machine.getRods().setStackInSlot(slot, new ItemStack(rod));
        }
    }

    private static IFluidHandler hatch(GameTestHelper helper, ZirnoxMachine machine, int side) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, machine.cell(side, 1, 0), Direction.NORTH);
    }

    private static void supply(GameTestHelper helper, ZirnoxMachine machine) {
        hatch(helper, machine, 2).fill(GTMaterials.DistilledWater.getFluid(8_000), FluidAction.EXECUTE);
        hatch(helper, machine, 3).fill(GTMaterials.CarbonDioxide.getFluid(16_000), FluidAction.EXECUTE);
    }

    private static void formed(GameTestHelper helper, ZirnoxMachine machine) {
        helper.assertTrue(machine.isFormed(), "not formed");
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void zirnoxForms(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        helper.succeedWhen(() -> formed(helper, machine));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void zirnoxMakesSteam(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    supply(helper, machine);
                    fuel(machine);
                })
                .thenWaitUntil(() -> {
                    FluidStack steam = hatch(helper, machine, 4).getFluidInTank(0);
                    helper.assertTrue(steam.getAmount() > 0, "no steam, heat " + machine.getHeat());
                })
                .thenSucceed();
    }

    private static void turn(ServerPlayer player, ZirnoxMachine machine, BlockPos stand) {
        player.setPos(Vec3.atBottomCenterOf(stand));
        ProbeActions.forget(player);
        ProbeActions.perform(machine.valveBlock(), -1, ZirnoxControls.TURN, RodControls.arg(machine, machine.valveBlock()), "", player);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void zirnoxValveReleasesGas(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "valve"));
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> supply(helper, machine))
                .thenWaitUntil(() -> helper.assertTrue(machine.getCo2() >= 3_000, "no gas: " + machine.getCo2()))
                .thenExecute(() -> {
                    int before = machine.getCo2(), once = ZirnoxContent.VENT.asInt();
                    turn(player, machine, machine.cell(12, 2, 6));
                    helper.assertTrue(machine.getCo2() == before, "turned from the far side");
                    turn(player, machine, machine.cell(0, 2, 6));
                    helper.assertTrue(machine.getCo2() == before - once, "gas " + before + " -> " + machine.getCo2());
                    helper.assertTrue(machine.getCo2Target() <= before - once, "refills to " + machine.getCo2Target());
                    for (int i = 0; i < 20; i++) turn(player, machine, machine.cell(0, 2, 6));
                    helper.assertTrue(machine.getCo2() == 0, "not emptied: " + machine.getCo2());
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void zirnoxScramButtonStopsAndStarts(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "scram"));
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    push(player, machine, machine.cell(6, 2, 12));
                    helper.assertTrue(machine.isWorkingEnabled(), "pressed from behind");
                    push(player, machine, machine.cell(6, 1, -2));
                    helper.assertFalse(machine.isWorkingEnabled(), "still running");
                    push(player, machine, machine.cell(6, 1, -2));
                    helper.assertTrue(machine.isWorkingEnabled(), "not started again");
                })
                .thenSucceed();
    }

    private static void push(ServerPlayer player, ZirnoxMachine machine, BlockPos stand) {
        player.setPos(Vec3.atBottomCenterOf(stand));
        ProbeActions.forget(player);
        ProbeActions.perform(machine.scramBlock(), -1, ScramControls.SCRAM, RodControls.arg(machine, machine.scramBlock()), "", player);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void zirnoxOnAScreen(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "screen"));
        BlockPos corner = machine.cell(5, 0, -6);
        int[] target = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    fuel(machine);
                    BlockState panel = ScreenContent.SCREEN.getDefaultState().setValue(ControlScreenBlock.FACING, Direction.SOUTH);
                    for (int x = 0; x < 3; x++) {
                        for (int y = 0; y < 2; y++) helper.getLevel().setBlockAndUpdate(corner.relative(ControlScreenBlock.right(panel), x).above(y), panel);
                    }
                    ItemStack stick = ScreenContent.STICK.asStack();
                    use(player, stick, machine.getBlockPos(), Direction.NORTH);
                    use(player, stick, corner, Direction.SOUTH);
                    ControlScreenBlockEntity screen = screen(helper, corner);
                    helper.assertTrue(screen.width() == 3 && screen.height() == 2, "screen " + screen.width() + "x" + screen.height());
                    helper.assertTrue(screen.links().size() == 1, "links: " + screen.links());
                    use(player, stick, corner, Direction.SOUTH);
                    helper.assertTrue(screen.links().size() == 1, "linked twice");
                })
                .thenWaitUntil(() -> {
                    var data = screen(helper, corner).data();
                    helper.assertTrue(data != null && data.getByteArray("trend").length > 0, "no data");
                    helper.assertTrue(data.getByteArray("rods").length == ZirnoxSim.SLOTS && data.getByteArray("rods")[0] > 0, "no rods");
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    target[0] = machine.getCo2Target();
                    press(player, helper, corner, ZirnoxPage.STOP);
                    press(player, helper, corner, ZirnoxPage.LESS);
                })
                .thenWaitUntil(() -> {
                    helper.assertFalse(machine.isWorkingEnabled(), "still running");
                    helper.assertTrue(machine.getCo2Target() < target[0], "target " + machine.getCo2Target());
                    helper.assertFalse(screen(helper, corner).data().getBoolean("on"), "screen shows it running");
                    helper.assertTrue(ScreenLog.read(screen(helper, corner).data()).getCompound(0).getString("key").equals("scrammed"), "not in the log");
                })
                .thenExecute(() -> helper.getLevel().destroyBlock(machine.getBlockPos(), false))
                .thenWaitUntil(() -> helper.assertTrue(screen(helper, corner).data() == null, "still shows the lost reactor"))
                .thenExecute(() -> {
                    player.setShiftKeyDown(true);
                    use(player, ScreenContent.STICK.asStack(), corner, Direction.SOUTH);
                    helper.assertTrue(screen(helper, corner).links().isEmpty(), "still linked");
                })
                .thenSucceed();
    }

    private static ControlScreenBlockEntity screen(GameTestHelper helper, BlockPos corner) {
        ControlScreenBlockEntity screen = ControlScreenBlock.leader(helper.getLevel(), corner);
        helper.assertTrue(screen != null, "panels are no screen");
        return screen;
    }

    private static void use(ServerPlayer player, ItemStack stack, BlockPos pos, Direction side) {
        stack.onItemUseFirst(new UseOnContext(player.level(), player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false)));
    }

    private static void press(ServerPlayer player, GameTestHelper helper, BlockPos corner, int button) {
        ControlScreenBlockEntity screen = screen(helper, corner);
        float density = ScreenPages.density(screen.width(), screen.height());
        ScreenPages.Button at = ZirnoxPage.buttons(screen.data(), screen.unitsWide(), screen.unitsHigh()).get(button);
        BlockState state = screen.getBlockState();
        double along = (at.x() + at.width() / 2) / density + ControlScreenBlockEntity.BEZEL - 0.5;
        double up = screen.height() - ControlScreenBlockEntity.BEZEL - (at.y() + at.height() / 2) / density - 0.5;
        Vec3 point = Vec3.atCenterOf(screen.getBlockPos()).relative(ControlScreenBlock.right(state), along).add(0, up, 0);
        BlockPos hit = BlockPos.containing(point);
        helper.getLevel().getBlockState(hit).useWithoutItem(helper.getLevel(), player,
                new BlockHitResult(point, state.getValue(ControlScreenBlock.FACING), hit, false));
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void zirnoxScramStopsHeating(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        double[] heat = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> fuel(machine))
                .thenIdle(20)
                .thenExecute(() -> {
                    machine.setWorkingEnabled(false);
                    heat[0] = machine.getHeat();
                    helper.assertTrue(heat[0] > 0, "never heated");
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(machine.getHeat() <= heat[0], "heated while scrammed"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void zirnoxKeepsStateOverReload(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> fuel(machine))
                .thenIdle(20)
                .thenExecute(() -> {
                    machine.setWorkingEnabled(false);
                    double heat = machine.getHeat();
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = machine.saveWithFullMetadata(registries);
                    machine.adjustTarget(-3);
                    int lowered = machine.getCo2Target();
                    machine.getRods().setStackInSlot(0, ItemStack.EMPTY);
                    machine.loadWithComponents(saved, registries);
                    helper.assertTrue(machine.getHeat() == heat, "heat " + machine.getHeat());
                    helper.assertTrue(machine.getCo2Target() != lowered, "target not restored");
                    helper.assertTrue(!machine.getRods().getStackInSlot(0).isEmpty(), "rods lost");
                })
                .thenSucceed();
    }

    private static void reach(ServerPlayer player, ZirnoxMachine machine, int slot) {
        var channel = machine.rodChannels().get(slot);
        BlockPos block = RodControls.under(channel);
        player.setPos(Vec3.atBottomCenterOf(machine.cell(4, 15, 6)));
        ProbeActions.forget(player);
        ProbeActions.perform(block, -1, RodControls.ROD, RodControls.arg(machine, channel), "", player);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void zirnoxRodsGoThroughTheRoofByHand(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rods"));
        var rod = BuiltInRegistries.ITEM.get(WFCore.id("zirnox_rod_uranium"));
        var spent = BuiltInRegistries.ITEM.get(WFCore.id("zirnox_rod_uranium_depleted"));
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenIdle(5)
                .thenExecute(() -> {
                    BlockPos hole = machine.cell(6, 14, 6);
                    helper.assertTrue(helper.getLevel().getBlockState(hole).is(Blocks.BARRIER), "closed cover carries nobody");
                    Carry.set(player, new ItemStack(rod));
                    reach(player, machine, 13);
                    helper.assertTrue(machine.rodIn(13).isEmpty(), "through the closed cover");
                    BlockPos under = machine.coverBlock(-1);
                    ProbeActions.forget(player);
                    ProbeActions.perform(under, -1, ZirnoxControls.COVER, RodControls.arg(machine, under), "", player);
                })
                .thenIdle(35)
                .thenExecute(() -> {
                    helper.assertTrue(helper.getLevel().getBlockState(machine.cell(6, 14, 6)).isAir(), "hole still shut");
                    Carry.set(player, new ItemStack(spent));
                    reach(player, machine, 13);
                    helper.assertTrue(machine.rodIn(13).isEmpty(), "took a spent rod");
                    Carry.set(player, new ItemStack(rod));
                    for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
                        reach(player, machine, slot);
                        helper.assertTrue(machine.rodIn(slot).is(rod), "out of reach: " + slot);
                        helper.assertTrue(Carry.carried(player).isEmpty(), "still carried");
                        if (slot == ZirnoxSim.SLOTS - 1) break;
                        reach(player, machine, slot);
                        helper.assertTrue(machine.rodIn(slot).isEmpty(), "still in " + slot);
                        helper.assertTrue(Carry.carried(player).is(rod), "not in the arms");
                    }
                    ItemStack worn = new ItemStack(rod);
                    new ReactorFuelState(0.999999, 0, 20, 20).write(worn);
                    machine.getRods().setStackInSlot(13, worn);
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.rodIn(13).is(spent), "not burned out: " + machine.rodIn(13)))
                .thenExecute(() -> {
                    helper.assertTrue(machine.wanted(13) == rod, "forgot what it burned");
                    Carry.set(player, new ItemStack(rod));
                    reach(player, machine, 13);
                    helper.assertTrue(machine.rodIn(13).is(spent) && Carry.carried(player).is(rod), "pulled with full arms");
                    Carry.set(player, ItemStack.EMPTY);
                    reach(player, machine, 13);
                    helper.assertTrue(machine.rodIn(13).isEmpty() && Carry.carried(player).is(spent), "spent rod stuck");
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 60)
    public static void anOpenCoreIrradiatesOnlyWhoIsAbove(GameTestHelper helper) {
        Vec3 mouth = helper.absoluteVec(new Vec3(8.5, 6, 8.5));
        var near = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 6, 9.5));
        var far = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 6, 12.5));
        var below = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 4, 8.5));
        OpenCore.radiate(helper.getLevel(), List.of(new OpenCore.Opening(mouth, 10)));
        double close = LivingHazardProps.getRadiation(near), away = LivingHazardProps.getRadiation(far);
        helper.assertTrue(close > 0 && away > 0 && close > 10 * away, close + " near, " + away + " far");
        helper.assertTrue(LivingHazardProps.getRadiation(below) == 0, "through the floor");
        near.discard();
        far.discard();
        below.discard();
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void onlyAnOpenCoverOverBurningRodsRadiates(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> {
                    for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
                        machine.getRods().setStackInSlot(slot, new ItemStack(BuiltInRegistries.ITEM.get(WFCore.id("zirnox_rod_uranium"))));
                    }
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(machine.isReacting() && machine.openings().isEmpty(), "through the cover");
                    machine.turnCover();
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.rodsOpen(0), "cover shut"))
                .thenExecute(() -> {
                    double rad = machine.openings().getFirst().rad();
                    helper.assertTrue(rad > 20 && rad < 200, "rad " + rad);
                    machine.setWorkingEnabled(false);
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(machine.openings().isEmpty(), "radiates while stopped"))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 100)
    public static void aRodInTheArmsIrradiates(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack rod = new ItemStack(BuiltInRegistries.ITEM.get(WFCore.id("zirnox_rod_uranium_depleted")));
        helper.assertTrue(rod.is(Carry.CARRY_ONLY), "fits a pocket");
        LivingHazardProps.setRadiation(player, 0);
        player.tickCount = 300;
        player.setData(Carry.CARRIED, rod);
        helper.succeedWhen(() -> {
            RodHands.onPlayerTick(new PlayerTickEvent.Post(player));
            helper.assertTrue(LivingHazardProps.getRadiation(player) > 0, "no dose");
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH + "_burst", timeoutTicks = 600)
    public static void zirnoxWithoutCoolingBursts(GameTestHelper helper) {
        double hold = ZirnoxContent.HOLD.get(), power = ZirnoxContent.BURST_POWER.get(), debris = ZirnoxContent.DEBRIS.get();
        ZirnoxContent.TUNING.set("burst_alarm_ticks", 60);
        ZirnoxContent.TUNING.set("burst_explosion_power", 1);
        ZirnoxContent.TUNING.set("burst_debris_blocks", 0);
        ZirnoxMachine machine = build(helper);
        BlockPos core = machine.cell(6, 1, 6);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> fuel(machine))
                .thenWaitUntil(() -> helper.assertTrue(
                        helper.getLevel().getBlockState(core).is(ZirnoxContent.WRECK.get()), "no wreck"))
                .thenExecute(() -> helper.assertTrue(helper.getLevel().getBlockState(core.north())
                        .is(ReactorContent.CORIUM.get()), "no corium"))
                .thenExecute(() -> {
                    ZirnoxContent.TUNING.set("burst_alarm_ticks", hold);
                    ZirnoxContent.TUNING.set("burst_explosion_power", power);
                    ZirnoxContent.TUNING.set("burst_debris_blocks", debris);
                })
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 900)
    public static void zirnoxAlarmLeavesTimeToScram(GameTestHelper helper) {
        ZirnoxMachine machine = build(helper);
        helper.startSequence()
                .thenWaitUntil(() -> formed(helper, machine))
                .thenExecute(() -> fuel(machine))
                .thenWaitUntil(() -> helper.assertTrue(machine.getBurstIn() > 0, "no alarm"))
                .thenExecute(() -> helper.assertTrue(machine.getBurstIn() >= 30, "alarm at " + machine.getBurstIn() + " s"))
                .thenIdle(500)
                .thenExecute(() -> {
                    helper.assertTrue(!machine.isRemoved() && machine.getBurstIn() > 0, "burst before 30 s");
                    machine.setWorkingEnabled(false);
                })
                .thenIdle(120)
                .thenExecute(() -> helper.assertTrue(!machine.isRemoved() && machine.getBurstIn() == 0,
                        "scram did not save it: " + machine.getBurstIn()))
                .thenSucceed();
    }
}

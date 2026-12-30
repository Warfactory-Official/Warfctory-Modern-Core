package com.norwood.wfcore.reactor.screens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.mojang.authlib.GameProfile;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.norwood.wfcore.reactor.ScramHost;
import com.norwood.wfcore.reactor.pile.PileMachine;
import com.norwood.wfcore.reactor.pwr.PwrMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkGameTest;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkShape;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.norwood.wfcore.reactor.watz.WatzGameTest;
import com.norwood.wfcore.reactor.watz.WatzMachine;
import com.norwood.wfcore.screen.ControlScreenBlock;
import com.norwood.wfcore.screen.ControlScreenBlockEntity;
import com.norwood.wfcore.screen.ScreenContent;
import com.norwood.wfcore.screen.ScreenLink;
import com.norwood.wfcore.screen.ScreenLog;
import com.norwood.wfcore.screen.ScreenPages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ReactorScreensGameTest {

    private static final String BATCH = "reactor_screens";
    private static final BlockPos BASE = new BlockPos(4, 3, 5), SCREEN = new BlockPos(3, 3, 1);
    private static final int WIDE = 4, HIGH = 3;

    /** A screen linked to {@code machine}, and somebody in front of it. */
    private record Desk(GameTestHelper helper, MetaMachine machine, ReactorPage<?> page, ServerPlayer player) {

        ControlScreenBlockEntity screen() {
            ControlScreenBlockEntity screen = ControlScreenBlock.leader(helper.getLevel(), helper.absolutePos(SCREEN));
            helper.assertTrue(screen != null, "panels are no screen");
            return screen;
        }

        CompoundTag data() {
            CompoundTag data = screen().data();
            helper.assertTrue(data != null, "no data");
            return data;
        }

        boolean on() {
            return ((ScramHost) machine).isWorkingEnabled();
        }

        void press(int key) {
            press(player, key);
        }

        void press(ServerPlayer who, int key) {
            ControlScreenBlockEntity screen = screen();
            float density = ScreenPages.density(screen.width(), screen.height());
            ScreenPages.Button at = ScreenPages.buttons(data(), screen.unitsWide(), screen.unitsHigh()).stream().filter(button -> button.id() == key).findFirst()
                    .orElseThrow(() -> new IllegalStateException("no key " + key));
            BlockState state = screen.getBlockState();
            double along = (at.x() + at.width() / 2) / density + ControlScreenBlockEntity.BEZEL - 0.5;
            double up = screen.height() - ControlScreenBlockEntity.BEZEL - (at.y() + at.height() / 2) / density - 0.5;
            Vec3 point = Vec3.atCenterOf(screen.getBlockPos()).relative(ControlScreenBlock.right(state), along).add(0, up, 0);
            click(who, ItemStack.EMPTY, new BlockHitResult(point, state.getValue(ControlScreenBlock.FACING), BlockPos.containing(point), false));
        }

        void stick(ServerPlayer who, ItemStack stick, BlockPos at, Direction side) {
            click(who, stick, new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5), side, at, false));
        }

        /** As the packet of a real click does it, so that events can refuse. */
        private void click(ServerPlayer who, ItemStack held, BlockHitResult hit) {
            who.setItemInHand(InteractionHand.MAIN_HAND, held);
            who.gameMode.useItemOn(who, helper.getLevel(), held, InteractionHand.MAIN_HAND, hit);
        }
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    private static Desk desk(GameTestHelper helper, MetaMachine machine, ReactorPage<?> page) {
        BlockState panel = ScreenContent.SCREEN.getDefaultState().setValue(ControlScreenBlock.FACING, Direction.SOUTH);
        for (int x = 0; x < WIDE; x++) {
            for (int y = 0; y < HIGH; y++) helper.getLevel().setBlockAndUpdate(helper.absolutePos(SCREEN).relative(ControlScreenBlock.right(panel), x).above(y), panel);
        }
        return new Desk(helper, machine, page, player(helper, "operator"));
    }

    /** Links, checks what every page has, runs {@code first}, presses STOP twice and START. */
    private static void runs(Desk desk, Consumer<CompoundTag> first, Consumer<CompoundTag> then) {
        GameTestHelper helper = desk.helper;
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!(desk.machine instanceof ReactorMachine reactor) || reactor.isFormed(), "not formed"))
                .thenExecute(() -> {
                    ItemStack stick = ScreenContent.STICK.asStack();
                    desk.stick(desk.player, stick, desk.machine.getBlockPos(), Direction.NORTH);
                    helper.assertTrue(stick.has(ScreenContent.LINK.get()), "stick took no link");
                    desk.stick(desk.player, stick, helper.absolutePos(SCREEN), Direction.SOUTH);
                    helper.assertTrue(desk.screen().links().size() == 1, "links: " + desk.screen().links());
                })
                .thenWaitUntil(() -> helper.assertTrue(desk.data().getByteArray("trend").length > 0, "no graph"))
                .thenIdle(25)
                .thenExecute(() -> {
                    CompoundTag data = desk.data();
                    helper.assertTrue(data.getString("page").equals(desk.page.id), "page " + data.getString("page"));
                    helper.assertTrue(data.getByteArray("tiles").length == desk.page.tiles.size(), "warnings do not match their names");
                    helper.assertTrue(!data.getString("state").isEmpty() && !data.getString("big").isEmpty(), "nothing to read from afar");
                    fits(helper, desk.page, data);
                    first.accept(data);
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    then.accept(desk.data());
                    desk.press(ReactorPage.STOP);
                })
                .thenWaitUntil(() -> helper.assertTrue(!desk.on() && !desk.data().getBoolean("on"), "still running"))
                .thenExecute(() -> desk.press(ReactorPage.STOP))
                .thenIdle(15)
                .thenExecute(() -> helper.assertTrue(!desk.on(), "a second STOP started it"))
                .thenWaitUntil(() -> helper.assertTrue(!ScreenLog.read(desk.data()).isEmpty(), "nothing in the log"))
                .thenExecute(() -> desk.press(ReactorPage.START))
                .thenWaitUntil(() -> helper.assertTrue(desk.on(), "did not start"))
                .thenSucceed();
    }

    /** Keys inside the glass and off each other, on every size of screen. */
    private static void fits(GameTestHelper helper, ReactorPage<?> page, CompoundTag data) {
        for (int wide = 1; wide <= ControlScreenBlock.MAX_WIDTH; wide++) {
            for (int high = 1; high <= ControlScreenBlock.MAX_HEIGHT; high++) {
                float density = ScreenPages.density(wide, high), width = (wide - 2 * ControlScreenBlockEntity.BEZEL) * density, height = (high - 2 * ControlScreenBlockEntity.BEZEL) * density;
                String size = page.id + " at " + wide + "x" + high;
                ReactorPage.Plan plan = page.plan(data, width, height);
                List<ScreenPages.Button> keys = ScreenPages.buttons(data, width, height);
                if (wide >= 3 && high >= 2 && high <= wide + 1 && wide <= 3 * high) helper.assertTrue(plan != null, size + " shows only the state");
                helper.assertTrue(plan == null == keys.isEmpty(), size + ": keys without a page");
                if (plan == null) continue;
                helper.assertTrue(plan.graphTop() >= 1 + plan.readings() + 2 && plan.log() >= 0 && plan.right() >= 28, size + ": " + plan);
                helper.assertTrue(plan.tile() * data.getInt("wide") <= (plan.map() - 2) * ScreenPages.COLUMN, size + ": map too wide, " + plan);
                helper.assertTrue(plan.tile() * data.getInt("high") <= (plan.main() - 2) * ScreenPages.ROW, size + ": map too high, " + plan);
                Set<Integer> ids = new HashSet<>();
                for (ScreenPages.Button key : keys) {
                    helper.assertTrue(ids.add(key.id()), size + ": key twice " + key);
                    helper.assertTrue(key.x() >= plan.map() * ScreenPages.COLUMN && key.x() + key.width() <= width && key.y() + key.height() <= (2 + plan.main()) * ScreenPages.ROW,
                            size + ": key outside " + key);
                    helper.assertTrue(ScreenPages.at(keys, key.x() + key.width() / 2, key.y() + key.height() / 2) == key.id(), size + ": key covered " + key);
                }
            }
        }
    }

    private static int count(byte[] cells, byte value) {
        int found = 0;
        for (byte cell : cells) if (cell == value) found++;
        return found;
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.get(WFCore.id(id)).defaultBlockState();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void rbmkOnAScreen(GameTestHelper helper) {
        RbmkMachine machine = RbmkGameTest.build(helper, BASE, RbmkShape.EXAMPLE);
        Desk desk = desk(helper, machine, ReactorPages.RBMK);
        runs(desk, data -> {
            helper.assertTrue(data.getInt("wide") == machine.shape().wide && data.getByteArray("fill").length == machine.shape().wide * machine.shape().deep, "wrong map");
            helper.assertTrue(data.getString("view").equals("heat"), "view " + data.getString("view"));
            desk.press(20);
            desk.press(20);
            desk.press(30);
            desk.press(12);
        }, data -> {
            helper.assertTrue(data.getByteArray("targets")[0] == 10, "group at " + data.getByteArray("targets")[0]);
            helper.assertTrue(data.getString("view").equals("rods"), "view " + data.getString("view"));
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void watzOnAScreen(GameTestHelper helper) {
        List<WatzMachine> stack = WatzGameTest.build(helper, 3, true);
        WatzMachine middle = stack.get(1);
        Desk desk = desk(helper, middle, ReactorPages.WATZ);
        runs(desk, data -> {
            var bars = data.getList("bars", Tag.TAG_COMPOUND);
            helper.assertTrue(bars.size() == 5 && bars.getCompound(1).getString("key").equals("#3") && bars.getCompound(3).getString("key").equals("#1"), "rows " + bars);
            desk.press(10);
        }, data -> {
            helper.assertTrue(middle.readout(WatzMachine.SETTING) == WatzMachine.PUMP_STEPS - 1 && data.getString("speed").equals("75%"), "pump at " + data.getString("speed"));
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void pwrOnAScreen(GameTestHelper helper) {
        String[] front = { "CCCCCCCCC", "CCCCSCCCC", "CGGCBCGGC", "CGGCCCGGC", "CGGCCCGGC", "CCCCCCCCC", "CCCCCCCCC" };
        String[] back = front.clone(), core = { "CCCCCCCCC", "CFRFRFRFC", "CXXXXXXXC", "CNNNNNNNC", "CXXXXXQHC", "CFFFFFFFC", "CCCCCCCCC" };
        back[1] = "CCCCCCCCC";
        back[2] = "CGGCCCGGC";
        BlockState casing = block("pwr_casing");
        Map<Character, BlockState> palette = Map.of('C', casing, 'B', casing, 'G', GTBlocks.CASING_LAMINATED_GLASS.getDefaultState(), 'S', block("pwr"), 'F', block("pwr_fuel_channel"),
                'R', block("pwr_control_channel"), 'X', block("pwr_heat_exchanger"), 'N', block("pwr_coolant_channel"), 'Q', block("pwr_neutron_source"), 'H', block("pwr_heat_sink"));
        PwrMachine machine = ReactorTestRig.build(helper, BASE, PwrMachine.class, new String[][] { front, core, core, core, core, core, back }, palette, Map.of('C', List.of(
                GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.FLUID_IMPORT_HATCH[GTValues.LV].getBlock().defaultBlockState(), GTMachines.FLUID_EXPORT_HATCH[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
        Desk desk = desk(helper, machine, ReactorPages.PWR);
        runs(desk, data -> {
            helper.assertTrue(data.getInt("wide") == 7 && data.getInt("high") == 5 && data.getString("layer").equals("3/5"), "wrong core " + data);
            helper.assertTrue(count(data.getByteArray("fill"), PageData.BLUE) + count(data.getByteArray("fill"), PageData.RED) == 35, "coolant channels missing");
            desk.press(11);
            desk.press(20);
            desk.press(20);
            desk.press(22);
        }, data -> {
            helper.assertTrue(data.getString("layer").equals("4/5"), "layer " + data.getString("layer"));
            helper.assertTrue(data.getList("text", Tag.TAG_STRING).getString(1).equals("S"), "mirrored: " + data.getList("text", Tag.TAG_STRING));
            helper.assertTrue(machine.readout(PwrMachine.TARGET) == 81, "rods set to " + machine.readout(PwrMachine.TARGET));
        });
    }

    /** The pile of the structure preview: x across from the left end of the front, z into it. */
    private static char pile(int x, int y, int z) {
        int size = 7;
        boolean fuel = x % 2 == 1 && y % 2 == 1 && x < size && y < size;
        if (z < 0) return x >= 0 && fuel ? 'L' : ' ';
        boolean vent = (y == 2 || y == 4) && (z == 2 || z == 4), bank = (x == 2 || x == 4) && z % 2 == 1 && z < size - 1;
        if (x < 0) return vent ? 'W' : ' ';
        if (y == size) return bank ? 'R' : ' ';
        if (x == 3 && y == 0 && z == 0) return 'S';
        boolean side = x == 0 || x == size - 1, end = z == 0 || z == size - 1, top = y == size - 1;
        if (side && end || top && (side || end)) return 'X';
        if (fuel && end) return 'F';
        if (vent && side) return 'V';
        if (bank && top) return 'C';
        return side || end || top || y == 0 ? 'B' : 'G';
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void pileOnAScreen(GameTestHelper helper) {
        String[][] slices = new String[8][8];
        for (int z = 0; z < 8; z++) {
            for (int y = 0; y < 8; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < 8; x++) row.append(pile(x - 1, y, z - 1));
                slices[z][y] = row.toString();
            }
        }
        Map<Character, BlockState> palette = new HashMap<>(Map.of('S', block("chicago_pile"), 'B', block("pile_brick"), 'X', block("pile_brick"), 'G', block("pile_graphite"),
                'F', block("pile_fuel_port"), 'V', block("pile_vent_port"), 'C', block("pile_control_port"), 'L', block("pile_loader"), 'W', block("pile_vent"), 'R', block("pile_control_drive")));
        palette.forEach((c, state) -> helper.assertTrue(!state.isAir(), "no block for " + c));
        PileMachine machine = ReactorTestRig.build(helper, BASE, PileMachine.class, slices, palette, Map.of('B', List.of(
                GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock().defaultBlockState(), GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock().defaultBlockState(),
                GTMachines.FLUID_IMPORT_HATCH[GTValues.LV].getBlock().defaultBlockState(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock().defaultBlockState())));
        Desk desk = desk(helper, machine, ReactorPages.PILE);
        int[] target = new int[1];
        runs(desk, data -> {
            byte[] fill = data.getByteArray("fill"), frame = data.getByteArray("frame");
            helper.assertTrue(data.getInt("wide") == 7 && data.getInt("high") == 7 && fill.length == 49, "wrong front");
            List<Integer> channels = new ArrayList<>();
            for (int i = 0; i < frame.length; i++) if (frame[i] != PageData.NONE) channels.add(i);
            helper.assertTrue(channels.equals(List.of(8, 10, 12, 22, 24, 26, 36, 38, 40)), "channels at " + channels);
            target[0] = machine.getRodTarget();
            desk.press(20);
            desk.press(23);
            desk.press(23);
            desk.press(11);
        }, data -> {
            helper.assertTrue(machine.getRodTarget() == Math.min(100, target[0] + 10) - 20, "rods set to " + machine.getRodTarget());
            helper.assertTrue(data.getString("view").equals("rods"), "view " + data.getString("view"));
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void researchReactorOnAScreen(GameTestHelper helper) {
        BlockPos foot = helper.absolutePos(new BlockPos(8, 3, 8));
        helper.getLevel().setBlockAndUpdate(foot, block("research_reactor").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        ResearchReactorMachine machine = (ResearchReactorMachine) helper.getLevel().getBlockEntity(foot);
        machine.fuelSlots().setStackInSlot(1, new ItemStack(BuiltInRegistries.ITEM.get(WFCore.id("plate_fuel_u235"))));
        Desk desk = desk(helper, machine, ReactorPages.RESEARCH);
        runs(desk, data -> {
            helper.assertTrue(data.getIntArray("kinds").length == 12 && data.getIntArray("kinds")[1] != 0 && data.getIntArray("kinds")[0] == 0, "plates");
            helper.assertTrue(data.getList("bars", Tag.TAG_COMPOUND).size() == ResearchReactorMachine.CAPSULES, "capsules");
            desk.press(20);
            desk.press(20);
            desk.press(22);
        }, data -> helper.assertTrue(machine.readout(ResearchReactorMachine.TARGET) == 19, "rods set to " + machine.readout(ResearchReactorMachine.TARGET)));
    }

    /** What a land claim does: refuses the click of one player. */
    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 300)
    public static void aRefusedClickNeitherLinksNorStops(GameTestHelper helper) {
        WatzMachine machine = WatzGameTest.build(helper, 1, true).getFirst();
        Desk desk = desk(helper, machine, ReactorPages.WATZ);
        ServerPlayer stranger = player(helper, "stranger");
        Consumer<PlayerInteractEvent.RightClickBlock> claim = event -> {
            if (event.getEntity() == stranger) event.setCanceled(true);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, claim);
                    ItemStack stick = ScreenContent.STICK.asStack();
                    desk.stick(stranger, stick, machine.getBlockPos(), Direction.NORTH);
                    helper.assertTrue(!stick.has(ScreenContent.LINK.get()), "stranger copied the link");
                    desk.stick(desk.player, stick, machine.getBlockPos(), Direction.NORTH);
                    desk.stick(stranger, stick, helper.absolutePos(SCREEN), Direction.SOUTH);
                    helper.assertTrue(desk.screen().links().isEmpty(), "stranger linked the screen");
                    desk.stick(desk.player, stick, helper.absolutePos(SCREEN), Direction.SOUTH);
                })
                .thenWaitUntil(desk::data)
                .thenExecute(() -> desk.press(stranger, ReactorPage.STOP))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(desk.on(), "stranger stopped it");
                    desk.press(ReactorPage.STOP);
                })
                .thenWaitUntil(() -> helper.assertTrue(!desk.on(), "operator cannot stop it"))
                .thenExecute(() -> NeoForge.EVENT_BUS.unregister(claim))
                .thenSucceed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 400)
    public static void brokenAndUnloadedReactorsGiveNoSignal(GameTestHelper helper) {
        WatzMachine machine = WatzGameTest.build(helper, 1, true).getFirst();
        Desk desk = desk(helper, machine, ReactorPages.WATZ);
        BlockPos wall = machine.getBlockPos().above(), far = machine.getBlockPos().offset(4000, 0, 4000);
        BlockState casing = helper.getLevel().getBlockState(wall);
        ItemStack stick = ScreenContent.STICK.asStack();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isFormed(), "not formed"))
                .thenExecute(() -> {
                    desk.stick(desk.player, stick, machine.getBlockPos(), Direction.NORTH);
                    desk.stick(desk.player, stick, helper.absolutePos(SCREEN), Direction.SOUTH);
                })
                .thenWaitUntil(desk::data)
                .thenExecute(() -> helper.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(desk.screen().data() == null, "shows a broken reactor"))
                .thenExecute(() -> {
                    ItemStack fresh = ScreenContent.STICK.asStack();
                    desk.stick(desk.player, fresh, machine.getBlockPos(), Direction.NORTH);
                    helper.assertTrue(!fresh.has(ScreenContent.LINK.get()), "links a broken reactor");
                    helper.getLevel().setBlockAndUpdate(wall, casing);
                })
                .thenWaitUntil(desk::data)
                .thenExecute(() -> {
                    stick.set(ScreenContent.LINK.get(), new ScreenLink(GlobalPos.of(helper.getLevel().dimension(), far), "block.wfcore.watz"));
                    desk.stick(desk.player, stick, helper.absolutePos(SCREEN), Direction.SOUTH);
                    helper.assertTrue(desk.screen().links().size() == 2 && desk.screen().tab() == 1, "second link");
                })
                .thenIdle(50)
                .thenExecute(() -> {
                    helper.assertTrue(desk.screen().data() == null, "data out of nowhere");
                    helper.assertTrue(!helper.getLevel().isLoaded(far), "loads the reactor's chunk");
                })
                .thenSucceed();
    }
}

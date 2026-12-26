package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import org.jetbrains.annotations.Nullable;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widgets.layout.Flow;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.wflib.drone.api.CrateEntity;
import com.wf.wflib.drone.api.DroneDispatchers;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.drone.api.DroneProgram;
import com.wf.wflib.drone.api.DroneStation;
import com.wf.wflib.drone.api.DroneTask;
import com.wf.wflib.drone.api.DroneTracker;
import com.wf.wflib.drone.api.Exchange;
import com.wf.wflib.drone.api.ExchangeMode;
import com.wf.wflib.drone.api.MineLoad;
import com.wf.wflib.drone.api.SimDrone;
import com.wf.wflib.drone.api.SimDroneManager;
import com.wf.wflib.drone.api.DroneState;
import com.wf.wflib.drone.api.StationCode;
import com.wf.wflib.drone.api.StationData;
import com.wf.wflib.drone.api.StationRecord;
import com.wf.wflib.drone.api.StrappedExplosive;
import com.wf.wflib.drone.exchange.ExchangeManager;
import com.wf.wflib.mine.api.MineItem;

/** Flies what the PDA sends it on, and trades with other stations. */
public class DronePortMachine extends DroneBaseMachine implements DroneStation {

    static final String[][] SLICES = {
            {"SSSSSSSSS", "TTTTTTTTT", "TTTTTTTTT", "TTTGGGTTT", "F        ", "F        ", "F        "},
            {"STTTTTTTS", "T       D", "T       D", "TVVVVVVVT", " P     P ", "         ", "         "},
            {"STTTTTTTS", "T       D", "T       D", "TVVVVVVVT", "         ", "         ", "         "},
            {"STTTTTTTS", "T       D", "T       D", "TVVGGGVVT", "         ", "         ", "         "},
            {"STTTTTTTS", "T       C", "T       T", "TVVGGGVVT", "         ", "         ", "         "},
            {"STTTTTTTS", "T       D", "T       D", "TVVGGGVVT", "         ", "         ", "         "},
            {"STTTTTTTS", "T       D", "T       D", "TVVVVVVVT", "         ", "         ", "         "},
            {"STTTTTTTS", "T       D", "T       D", "TVVVVVVVT", " P     P ", "         ", "         "},
            {"SSSSSSSSS", "TTTTTTTTT", "TTTTTTTTT", "TTTTTTTTT", "F        ", "F        ", "F        "}
    };
    private static final int MAX_FLIGHT = HANGAR;
    private static final int LAUNCH_INTERVAL = 60;
    /** A drone is on the arms this long before it goes below. */
    private static final int DWELL = 60;
    private static final double REACH = 16;
    private static final int DOCK_INTERVAL = 5;
    /** Clunk 0.95 s into the recordings, arms in place at 1.3 s of the clip. */
    private static final int CLAMP = 7;
    private static final int CONTACT = 33;

    @SaveField
    private int flight = 1;
    @SaveField
    private int altitude = 40;
    @SaveField
    private String partner = "";
    @Nullable
    private String code;
    private boolean onDeck;
    /** Client: ticks since the arms were called. */
    private int clamped;

    public DronePortMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "GDP");
    }

    @Override
    public BlockPos dispatchPos() {
        return cell(4, 3, 4);
    }

    private Vec3 deck() {
        return Vec3.atBottomCenterOf(dispatchPos().above());
    }

    @Nullable
    @Override
    public UUID side() {
        return owner();
    }

    private String code(ServerLevel level) {
        if (code == null) {
            code = StationData.get(level).register(level, dispatchPos());
        }
        return code;
    }

    @Override
    protected void tickBase(ServerLevel level) {
        DroneDispatchers.add(level, this);
        if (getOffsetTimer() % DOCK_INTERVAL != 0) {
            return;
        }
        onDeck = false;
        Vec3 deck = deck();
        UUID side = side();
        for (DroneEntity drone : List.copyOf(DroneTracker.drones(level))) {
            Vec3 off = drone.position().subtract(deck);
            if (drone.stock() == null || !drone.parked() || off.horizontalDistance() > REACH || Math.abs(off.y) > REACH
                    || !DroneDispatchers.permits(drone.getTeamId(), side)) {
                continue;
            }
            onDeck = true;
            if (drone.flight().stateTicks() >= DWELL + 40) {
                if (drone.hold().hasCargo()) {
                    sound(WFSounds.DRONE_CARGO_LIFT.get(), lift());
                }
                dock(drone);
            }
        }
    }

    @Override
    protected boolean working(ServerLevel level) {
        return onDeck;
    }

    @Override
    protected void stop(ServerLevel level) {
        DroneDispatchers.remove(level, this);
        onDeck = false;
        code = null;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (!busy()) {
            if (clamped > CLAMP) {
                local(WFSounds.DRONE_ARMS_OPEN.get(), deck());
            }
            clamped = 0;
            return;
        }
        clamped++;
        if (clamped == CLAMP) {
            local(WFSounds.DRONE_ARMS_CLOSE.get(), deck());
        } else if (clamped == CONTACT) {
            MachineLoop.play(WFSounds.DRONE_CHARGE.get(), deck(), this::busy);
        }
    }

    private Vec3 lift() {
        return Vec3.atCenterOf(cell(4, 3, 0));
    }

    //////////////////// bus ////////////////////

    private interface Match {

        boolean test(ItemStack stack);
    }

    private static boolean cargo(ItemStack stack) {
        return !DroneItems.is(stack) && !(stack.getItem() instanceof MineItem) && StrappedExplosive.of(stack) == null;
    }

    private ItemStack first(Match match) {
        for (BusContainer bus : inputs) {
            for (int i = 0; i < bus.getContainerSize(); i++) {
                if (!bus.getItem(i).isEmpty() && match.test(bus.getItem(i))) {
                    return bus.getItem(i).copyWithCount(1);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private int count(ItemStack like) {
        int count = 0;
        for (BusContainer bus : inputs) {
            for (int i = 0; i < bus.getContainerSize(); i++) {
                if (ItemStack.isSameItemSameComponents(bus.getItem(i), like)) {
                    count += bus.getItem(i).getCount();
                }
            }
        }
        return count;
    }

    private void take(ItemStack like, int count) {
        for (BusContainer bus : inputs) {
            for (int i = 0; i < bus.getContainerSize() && count > 0; i++) {
                if (ItemStack.isSameItemSameComponents(bus.getItem(i), like)) {
                    count -= bus.removeItem(i, count).getCount();
                }
            }
        }
    }

    /** One crate's worth off the bus. */
    private NonNullList<ItemStack> crate(boolean take) {
        NonNullList<ItemStack> crate = NonNullList.withSize(CrateEntity.SLOTS, ItemStack.EMPTY);
        int slot = 0;
        for (BusContainer bus : inputs) {
            for (int i = 0; i < bus.getContainerSize() && slot < crate.size(); i++) {
                ItemStack there = bus.getItem(i);
                if (!there.isEmpty() && cargo(there)) {
                    crate.set(slot++, there.copy());
                    if (take) {
                        bus.setItem(i, ItemStack.EMPTY);
                    }
                }
            }
        }
        return crate;
    }

    //////////////////// flights ////////////////////

    private static DroneMission.Result refused(String why) {
        return new DroneMission.Result(List.of(), 0, why);
    }

    @Override
    public List<DroneTask.Kind> offers() {
        List<DroneTask.Kind> kinds = new ArrayList<>(4);
        if (!isFormed() || flyable() == 0) {
            return kinds;
        }
        kinds.add(DroneTask.Kind.LOITER);
        if (!first(DronePortMachine::cargo).isEmpty()) {
            kinds.add(DroneTask.Kind.DELIVER);
        }
        if (!first(stack -> StrappedExplosive.of(stack) != null).isEmpty()) {
            kinds.add(DroneTask.Kind.STRIKE);
        }
        if (!first(stack -> stack.getItem() instanceof MineItem).isEmpty()) {
            kinds.add(DroneTask.Kind.MINELAY);
        }
        return kinds;
    }

    @Override
    public DroneMission.Result dispatch(ServerPlayer by, DroneTask.Kind kind, Vec3 at) {
        return dispatch(by, DroneProgram.of(List.of(kind.at(at))));
    }

    @Override
    public DroneMission.Result dispatch(ServerPlayer by, DroneProgram program) {
        if (program.isEmpty()) {
            return refused("empty program");
        }
        Set<DroneTask.Kind> kinds = EnumSet.noneOf(DroneTask.Kind.class);
        program.tasks().forEach(task -> kinds.add(task.kind()));
        List<DroneTask.Kind> offered = offers();
        if (offered.isEmpty()) {
            return refused(drones() == 0 ? "no drones in the hangar" : "not enough charge");
        }
        for (DroneTask.Kind kind : kinds) {
            if (kind != DroneTask.Kind.MOVE_TO && kind != DroneTask.Kind.EXFIL && !offered.contains(kind)) {
                return refused("nothing on the input bus to " + kind.id() + " with");
            }
        }
        DroneMission run = new DroneMission();
        run.operator = by.getUUID();
        run.program = program;
        return launch(run, flight, kinds.contains(DroneTask.Kind.DELIVER), kinds.contains(DroneTask.Kind.STRIKE),
                kinds.contains(DroneTask.Kind.MINELAY));
    }

    private DroneMission.Result launch(DroneMission run, int wanted, boolean cargo, boolean strike, boolean mines) {
        ServerLevel level = (ServerLevel) getLevel();
        int count = Math.min(wanted, flyable());
        ItemStack charge = strike ? first(stack -> StrappedExplosive.of(stack) != null) : ItemStack.EMPTY;
        ItemStack mine = mines ? first(stack -> stack.getItem() instanceof MineItem) : ItemStack.EMPTY;
        if (strike) {
            count = Math.min(count, count(charge));
        }
        if (mines) {
            count = Math.min(count, count(mine));
        }
        count = crew(run, count);
        if (count == 0) {
            return refused("no drone ready");
        }
        int rack = 0;
        if (strike) {
            run.charge = (CompoundTag) charge.save(level.registryAccess());
        }
        if (mines) {
            rack = Math.min(MineLoad.DEFAULT_MINES, count(mine) / count);
            run.mines = MineLoad.of(((MineItem) mine.getItem()).preset().id(), rack);
        }
        run.exfil = deck();
        run.cruiseAltitude = altitude;
        run.oneDeck = true;
        run.launchInterval = LAUNCH_INTERVAL;
        CompoundTag crate = null;
        if (cargo) {
            crate = new CompoundTag();
            ContainerHelper.saveAllItems(crate, crate(false), level.registryAccess());
        }
        DroneMission.Result result = run.dispatch(level, deck(), crate);
        if (result.ok()) {
            pay(run);
            sound(WFSounds.DRONE_LAUNCH_WARNING.get(), deck());
            take(charge, strike ? count : 0);
            take(mine, rack * count);
            if (cargo) {
                crate(true);
                sound(WFSounds.DRONE_CARGO_LIFT.get(), lift());
            }
        }
        return result;
    }

    //////////////////// trade ////////////////////

    @Override
    public List<? extends Container> stores() {
        return containers();
    }

    private void trade() {
        ServerLevel level = (ServerLevel) getLevel();
        String to = StationCode.normalise(partner);
        if (!isFormed() || !StationCode.valid(to)) {
            refuse("enter the other station's code");
            return;
        }
        if (first(DronePortMachine::cargo).isEmpty() || flyable() == 0) {
            refuse("needs goods on the input bus and a charged drone");
            return;
        }
        String own = code(level);
        ExchangeManager.Result arranged = ExchangeManager.arrange(level.getServer(), own, to, true, false);
        if (!arranged.ok()) {
            refuse(arranged.error());
            return;
        }
        Exchange exchange = arranged.exchange();
        DroneMission.Result result = launch(meeting(exchange, own, false), 1, true, false, false);
        if (result.ok()) {
            exchange.party(own).markDispatched();
            note = "goods on their way";
        } else {
            ExchangeManager.cancel(level.getServer(), exchange, "nothing launched");
            refuse(result.error());
        }
    }

    private static DroneMission meeting(Exchange exchange, String own, boolean collecting) {
        DroneMission run = new DroneMission();
        run.mode = ExchangeMode.HANDSHAKE;
        run.destination = exchange.rendezvous();
        run.exchangeId = exchange.id();
        run.stationCode = own;
        run.collecting = collecting;
        return run;
    }

    @Nullable
    @Override
    public String dispatchCollection(Exchange exchange, StationRecord station) {
        return launch(meeting(exchange, station.code(), true), 1, false, false, false).error();
    }

    private void accept() {
        ServerLevel level = (ServerLevel) getLevel();
        String from = StationCode.normalise(partner);
        StationData stations = StationData.get(level);
        String own = code(level);
        note = !StationCode.valid(from) ? "enter the other station's code"
                : stations.byCode(own).allows(from) ? (stations.revoke(own, from) ? "no longer accepts " + StationCode.pretty(from) : "")
                : stations.allow(own, from) ? "accepts goods from " + StationCode.pretty(from) : "";
    }

    /** Only drones that call this deck home. */
    private void recall() {
        ServerLevel level = (ServerLevel) getLevel();
        Vec3 deck = deck();
        int count = 0;
        for (DroneEntity drone : List.copyOf(DroneTracker.drones(level))) {
            if (deck.distanceTo(drone.route().getExfil()) < 1 && !drone.parked() && drone.recall(deck)) {
                count++;
            }
        }
        for (SimDrone drone : List.copyOf(SimDroneManager.tier(level).view())) {
            if (deck.distanceTo(drone.exfil) < 1) {
                drone.destination = null;
                drone.state = DroneState.EXFIL;
                count++;
            }
        }
        note = count + " called back";
    }

    //////////////////// screen ////////////////////

    @Override
    protected void status(List<Component> lines, ServerLevel level) {
        lines.add(Component.translatable("wfcore.gui.drone_port.code", StationCode.pretty(code(level))));
        List<DroneTask.Kind> offers = offers();
        if (offers.isEmpty()) {
            lines.add(Component.translatable("wfcore.gui.drone_port.grounded"));
        } else {
            Component ready = Component.empty();
            for (DroneTask.Kind kind : offers) {
                ready = ready.copy().append(ready.getSiblings().isEmpty() ? "" : ", ")
                        .append(Component.translatable("wfcore.gui.drone_port.kind." + kind.id()));
            }
            lines.add(Component.translatable("wfcore.gui.drone_port.ready", ready));
        }
    }

    @Override
    protected void controls(Flow column, PosGuiData data, PanelSyncManager sync) {
        column.child(row().child(label("wfcore.gui.drone_port.flight"))
                .child(number(20, 1, MAX_FLIGHT, () -> flight, v -> { flight = v; setChanged(); }))
                .child(label("wfcore.gui.drone_port.altitude"))
                .child(number(30, 10, 120, () -> altitude, v -> { altitude = v; setChanged(); })));
        column.child(row().child(label("wfcore.gui.drone_port.partner"))
                .child(text(80, () -> partner, v -> { partner = v; setChanged(); })));
        column.child(row().child(button("wfcore.gui.drone_port.trade", 50, this::trade))
                .child(button("wfcore.gui.drone_port.accept", 50, this::accept))
                .child(button("wfcore.gui.drone_port.recall", 50, this::recall)));
    }
}

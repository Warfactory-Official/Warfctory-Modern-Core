package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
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
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widgets.layout.Flow;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.wflib.cam.api.FeedTarget;
import com.wf.wflib.compat.api.WarforgeCompat;
import com.wf.wflib.recon.api.ReconOwners;
import com.wf.wflib.drone.api.CrateEntity;
import com.wf.wflib.drone.api.DroneDispatchers;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.drone.api.DroneModels;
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
import com.wf.wflib.drone.api.ExchangeData;
import com.wf.wflib.drone.api.ExchangeManager;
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
    /** Both ports set, each naming the other: a list entry only lets goods in. */
    @SaveField
    private boolean swap;
    private static final int CONTACTS_INTERVAL = 40;
    @Nullable
    private List<PortView.Contact> contacts;
    private long contactsAt;
    @Nullable
    private String code;
    private boolean onDeck;
    private long lentAt;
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
        code(level);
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
        kinds.add(DroneTask.Kind.MOVE_TO);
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
        return dispatch(by, program, ExchangeMode.DIRECT);
    }

    @Override
    public DroneMission.Result dispatch(ServerPlayer by, DroneProgram program, ExchangeMode mode) {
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
        run.mode = mode;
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

    /**
     * One drone to hold over {@code at} until it is taken over there or recalled.
     *
     * @param large the widest in the hangar, else the smallest
     * @return null = none ready, or the one before has just left the deck
     */
    @Nullable
    DroneEntity lend(Vec3 at, double height, boolean large) {
        ServerLevel level = (ServerLevel) getLevel();
        if (!isFormed() || flyable() == 0 || level.getGameTime() < lentAt + LAUNCH_INTERVAL) {
            return null;
        }
        ItemStack best = ItemStack.EMPTY;
        double most = 0;
        for (int i = 0; i < HANGAR; i++) {
            ItemStack there = hangar.getStackInSlot(i);
            if (DroneItems.model(there) != null) {
                double width = DroneModels.dimensions(DroneItems.model(there)).x * (large ? 1 : -1);
                if (best.isEmpty() || width > most) {
                    best = there;
                    most = width;
                }
            }
        }
        DroneMission run = new DroneMission();
        run.modelId = DroneItems.model(best);
        run.stock = List.of((CompoundTag) best.copyWithCount(1).save(level.registryAccess()));
        run.program = DroneProgram.of(List.of(new DroneTask.Loiter(at, 0, 0)));
        run.exfil = deck();
        run.cruiseAltitude = height;
        run.oneDeck = true;
        DroneMission.Result result = run.dispatch(level, deck(), null);
        if (!result.ok()) {
            return null;
        }
        pay(run);
        lentAt = level.getGameTime();
        sound(WFSounds.DRONE_LAUNCH_WARNING.get(), deck());
        return (DroneEntity) result.drones().getFirst();
    }

    //////////////////// trade ////////////////////

    @Override
    public List<? extends Container> stores() {
        return containers();
    }

    void trade() {
        ServerLevel level = (ServerLevel) getLevel();
        String to = StationCode.normalise(partner);
        if (!isFormed() || !StationCode.valid(to)) {
            deny("no_code");
            return;
        }
        if (first(DronePortMachine::cargo).isEmpty()) {
            deny("no_goods");
            return;
        }
        if (flyable() == 0) {
            deny(drones() == 0 ? "no_drones" : "no_charge");
            return;
        }
        String own = code(level);
        DronePortMachine theirs = port(level, to);
        if (swap) {
            String missing = theirs == null ? "asleep" : !theirs.swap || !own.equals(StationCode.normalise(theirs.partner)) ? "not_set"
                    : theirs.first(DronePortMachine::cargo).isEmpty() || theirs.flyable() == 0 ? "not_ready"
                    : !room(theirs.crate(false)) ? "own_full" : null;
            if (missing != null) {
                deny(missing);
                return;
            }
        }
        if (theirs != null && !theirs.room(crate(false))) {
            deny("full");
            return;
        }
        ExchangeManager.Result arranged = ExchangeManager.arrange(level.getServer(), own, to, true, swap,
                swap || friendly(level, to));
        if (!arranged.ok()) {
            deny(Component.translatable(NOTE + "refused"), Component.literal(arranged.error()));
            return;
        }
        Exchange exchange = arranged.exchange();
        int items = crate(false).stream().mapToInt(ItemStack::getCount).sum();
        String error = swap ? theirs.bring(exchange, to) : null;
        if (error == null) {
            error = bring(exchange, own);
        }
        if (error != null) {
            ExchangeManager.cancel(level.getServer(), exchange, "nothing launched");
            deny(Component.translatable(NOTE + "refused"), Component.literal(error));
            return;
        }
        say(DroneScreen.GOOD, swap ? "swapping" : "sent", StationCode.pretty(to), items);
        if (swap) {
            theirs.say(DroneScreen.GOOD, "swapping", StationCode.pretty(own), items);
        }
    }

    private boolean friendly(ServerLevel level, String code) {
        StationRecord record = StationData.get(level).byCode(code);
        return record != null && record.dimension().equals(level.dimension())
                && WarforgeCompat.areFactionsAllied(side(), ReconOwners.owningAt(level, record.pos()));
    }

    /** Own faction first, then by name. */
    private List<PortView.Contact> contacts(ServerLevel level) {
        if (contacts != null && getOffsetTimer() - contactsAt < CONTACTS_INTERVAL) {
            return contacts;
        }
        UUID side = side();
        String own = code(level);
        contactsAt = getOffsetTimer();
        contacts = side == null ? List.of() : StationData.get(level).all().stream()
                .filter(record -> !record.code().equals(own) && friendly(level, record.code()))
                .map(record -> {
                    UUID theirs = ReconOwners.owningAt(level, record.pos());
                    return new PortView.Contact(Objects.requireNonNullElse(WarforgeCompat.factionName(theirs), "?"),
                            StationCode.pretty(record.code()), WarforgeCompat.factionColour(theirs, 0xFFFFFF), theirs.equals(side));
                })
                .sorted(Comparator.comparing(PortView.Contact::own).reversed()
                        .thenComparing(PortView.Contact::faction).thenComparing(PortView.Contact::code))
                .limit(PortView.CONTACTS).toList();
        return contacts;
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        if (getLevel() instanceof ServerLevel level) {
            StationData.get(level).forget(level.dimension(), dispatchPos());
        }
    }

    /** Null: not loaded. */
    @Nullable
    private static DronePortMachine port(ServerLevel level, String code) {
        StationRecord record = StationData.get(level).byCode(code);
        return record != null && record.dimension().equals(level.dimension())
                && DroneStation.at(level, record.pos()) instanceof DronePortMachine port ? port : null;
    }

    /** @return null on success, else why no drone went */
    @Nullable
    private String bring(Exchange exchange, String own) {
        DroneMission.Result result = launch(meeting(exchange, own, false), 1, true, false, false);
        if (result.ok()) {
            exchange.party(own).markDispatched();
        }
        return result.ok() ? null : result.error();
    }

    private boolean room(List<ItemStack> goods) {
        List<ItemStack> there = new ArrayList<>();
        for (BusContainer bus : outputs) {
            for (int i = 0; i < bus.getContainerSize(); i++) {
                there.add(bus.getItem(i).copy());
            }
        }
        for (ItemStack stack : goods) {
            int left = stack.getCount();
            for (int i = 0; i < there.size() && left > 0; i++) {
                ItemStack at = there.get(i);
                if (at.isEmpty() || ItemStack.isSameItemSameComponents(at, stack)) {
                    int fits = Math.min(left, stack.getMaxStackSize() - at.getCount());
                    if (fits > 0) {
                        there.set(i, stack.copyWithCount(at.getCount() + fits));
                        left -= fits;
                    }
                }
            }
            if (left > 0) {
                return false;
            }
        }
        return true;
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

    void accept() {
        ServerLevel level = (ServerLevel) getLevel();
        String from = StationCode.normalise(partner);
        if (!StationCode.valid(from)) {
            deny("no_code");
        } else if (StationData.get(level).allow(code(level), from)) {
            say(DroneScreen.GOOD, "accepts", StationCode.pretty(from));
        }
    }

    void revoke() {
        ServerLevel level = (ServerLevel) getLevel();
        String from = shown(accepted(level));
        if (!from.isEmpty() && StationData.get(level).revoke(code(level), from)) {
            say(DroneScreen.PLAIN, "revoked", StationCode.pretty(from));
        }
    }

    void nextAccepted() {
        shown++;
    }

    private List<String> accepted(ServerLevel level) {
        return StationData.get(level).byCode(code(level)).allowed().stream().sorted().toList();
    }

    private String shown(List<String> codes) {
        return codes.isEmpty() ? "" : codes.get(shown % codes.size());
    }

    /** Only drones that call this deck home. */
    void recall() {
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
        say(DroneScreen.PLAIN, "recalled", count);
    }

    //////////////////// screen ////////////////////

    private static final String NOTE = "wfcore.gui.drone_port.note.";

    private int tone;
    @Nullable
    private Component title;
    private Component help = Component.empty();
    private int shown;

    private void say(int tone, String key, Object... args) {
        this.tone = tone;
        title = Component.translatable(NOTE + key);
        help = Component.translatable(NOTE + key + ".help", args);
    }

    private void deny(String key) {
        deny(Component.translatable(NOTE + key), Component.translatable(NOTE + key + ".help"));
    }

    private void deny(Component title, Component help) {
        refuse("");
        tone = DroneScreen.BAD;
        this.title = title;
        this.help = help;
    }

    void flight(int by) {
        flight = Math.clamp(flight + by, 1, MAX_FLIGHT);
        setChanged();
    }

    void altitude(int by) {
        altitude = Math.clamp(altitude + by, 10, 120);
        setChanged();
    }

    String partner() {
        return partner;
    }

    void partner(String code) {
        partner = code;
        setChanged();
    }

    void swap(boolean on) {
        swap = on;
        title = null;
        setChanged();
    }

    /** Drones in the air from here that may be watched. */
    List<FeedTarget> cameras(ServerLevel level) {
        Vec3 deck = deck();
        return DroneTracker.drones(level).stream()
                .filter(drone -> !drone.parked() && !drone.orders().isClassified() && deck.distanceTo(drone.route().getExfil()) < 1)
                .map(DroneEntity::getUUID).sorted().map(FeedTarget::ofDrone).toList();
    }

    List<PortView.Flight> flights(ServerLevel level) {
        List<PortView.Flight> flights = new ArrayList<>();
        Vec3 deck = deck();
        for (DroneEntity drone : DroneTracker.drones(level)) {
            if (drone.parked() || deck.distanceTo(drone.route().getExfil()) >= 1) {
                continue;
            }
            UUID id = drone.orders().getExchangeId();
            Exchange exchange = id == null ? null : ExchangeData.get(level).byId(id);
            Exchange.Party other = exchange == null ? null : exchange.other(drone.orders().getStationCode());
            if (other != null) {
                flights.add(new PortView.Flight(Component.translatable(
                        drone.orders().isCollecting() ? "wfcore.gui.drone_port.flight.collect" : "wfcore.gui.drone_port.flight.goods",
                        StationCode.pretty(other.code())), -1, -1));
            } else if (drone.orders().isClassified()) {
                // No phase either: the turn for home times the distance.
                flights.add(new PortView.Flight(Component.translatable("wfcore.gui.drone_port.flight.confidential"), -1, -1));
            } else {
                flights.add(flight(drone.flight().getDroneState(), drone.orders().getProgram(), drone.position(),
                        drone.route().getDestination(), deck));
            }
        }
        for (SimDrone drone : SimDroneManager.tier(level).view()) {
            if (deck.distanceTo(drone.exfil) < 1) {
                flights.add(flight(drone.state, drone.program, drone.pos, drone.destination, deck));
            }
        }
        return flights.size() > PortView.FLIGHTS ? flights.subList(0, PortView.FLIGHTS) : flights;
    }

    private static PortView.Flight flight(DroneState state, DroneProgram program, Vec3 at, @Nullable Vec3 to, Vec3 deck) {
        DroneTask task = program.current();
        boolean home = state == DroneState.EXFIL || task == null || to == null;
        double out = at.distanceTo(deck), left = home ? 0 : at.distanceTo(to);
        return new PortView.Flight(Component.translatable("wfcore.gui.drone_port.flight." + (home ? "home" : task.kind().id())),
                (int) out, home ? -1 : (int) (100 * out / Math.max(1, out + left)));
    }

    PortView view() {
        ServerLevel level = (ServerLevel) getLevel();
        if (!isFormed()) {
            return PortView.EMPTY;
        }
        List<PortView.Flight> flights = flights(level);
        List<PortView.Goods> goods = new ArrayList<>();
        for (ItemStack stack : crate(false)) {
            if (!stack.isEmpty()) {
                goods.add(new PortView.Goods(stack));
            }
        }
        int none = drones() == 0 ? PortView.NO_DRONES : flyable() == 0 ? PortView.NO_CHARGE : PortView.READY;
        List<Integer> jobs = List.of(none, none != PortView.READY || !goods.isEmpty() ? none : PortView.NO_LOAD,
                none != PortView.READY || !first(stack -> StrappedExplosive.of(stack) != null).isEmpty() ? none : PortView.NO_LOAD,
                none != PortView.READY || !first(stack -> stack.getItem() instanceof MineItem).isEmpty() ? none : PortView.NO_LOAD);
        List<String> codes = accepted(level);
        String key = NOTE + (none == PortView.NO_DRONES && flights.isEmpty() ? "no_drones" : none == PortView.NO_CHARGE ? "no_charge" : "idle");
        return new PortView(StationCode.pretty(code(level)), stored(), drones(), flyable(), List.copyOf(flights), jobs,
                goods.size(), List.copyOf(goods.subList(0, Math.min(goods.size(), PortView.GOODS))), swap, flight, altitude,
                codes.isEmpty() ? "" : StationCode.pretty(shown(codes)), codes.size(), contacts(level),
                title != null ? tone : none == PortView.READY || !flights.isEmpty() ? DroneScreen.PLAIN : DroneScreen.BAD,
                title != null ? title : Component.translatable(key), title != null ? help : Component.translatable(key + ".help"));
    }

    @Override
    public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        return isFormed() ? DronePortGui.build(this, sync) : super.buildUI(data, sync, settings);
    }
}

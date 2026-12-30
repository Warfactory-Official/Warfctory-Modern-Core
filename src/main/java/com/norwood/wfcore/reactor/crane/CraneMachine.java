package com.norwood.wfcore.reactor.crane;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.ScreenSource;
import com.norwood.wfcore.sensor.client.MotorLoop;

import org.jetbrains.annotations.Nullable;

import static com.norwood.wfcore.reactor.crane.CraneContent.*;

/** Console and rod container, one structure; the runways overhead are any {@link Gantry} it finds. */
public class CraneMachine extends ReactorMachine implements ScreenSource {

    /** {@code K} console, {@code C} casing or hatch, {@code X} rim. */
    public static final String[][] SLICES = {
            { "  KKK  ", "  KSK  ", "  KKK  " },
            { "CCCCCCC", "CCCCCCC", "XXXXXXX" },
            { "CCCCCCC", "C     C", "X     X" },
            { "CCCCCCC", "C     C", "X     X" },
            { "CCCCCCC", "CCCCCCC", "XXXXXXX" } };

    /** Rods per side of the container. */
    public static final int SIDE = 16;
    /** Slots of the store: fresh side, spent side, grab. */
    private static final int SPENT = SIDE;
    public static final int HELD = 2 * SIDE;
    /** Fresh rods of one kind while the crane serves several reactors, so that no kind takes all places. */
    private static final int MOST_ALIKE = SIDE / 2;
    /** Mast travel with the grab, and the rod in it, inside the cask. */
    public static final double DRAWN = -4.8;
    /** Of the console's glass and desk, from the middle of its floor: right, up, towards the operator. */
    public static final double GLASS_HALF = 1.1875, GLASS_LOW = 1.1875, GLASS_HIGH = 2.25, GLASS_AT = 0.09;
    public static final double[] STICKS = { -0.25, 0.75 };
    public static final double DESK = 0.94, STICK_AT = 0.3;
    public static final float DENSITY = 256;

    private static final double STICK_WIDE = 0.4, STICK_DEEP = 0.2, REACH = 6;
    private static final int SURVEY = 40, STOCK = 10, SYNC = 2, PAGE = 5, CLOSE = 12;
    /** Ticks a key works for, ticks the crane waits after the last one. */
    private static final int KEY_HELD = 6, HANDS_ON = 100;
    private static final int WORK = 12;
    private static final double NEAR = 0.35;
    /** Blocks a reactor's controller may stand outside the runways. */
    private static final int AROUND = 16;

    /** @param reactor null = the container */
    private record Spot(@Nullable BlockPos reactor, int slot, double bridge, double trolley, double top) {}

    /** @param to null = stays in the grab */
    private record Mission(Spot from, @Nullable Spot to) {}

    private record Order(BlockPos reactor, int slot, boolean load) {}

    /** @param machine null = another region ticks it: {@code rods} is a copy */
    private record Target(BlockPos pos, @Nullable ReactorMachine machine, Rods rods, List<RodHost.Channel> channels,
                          Predicate<ItemStack> burns, Predicate<BlockPos> footprint, AABB bounds, String name, int grid,
                          Vec3 centre, double pitch, boolean covered) {

        static Target of(ReactorMachine machine, RodHost host, List<RodHost.Channel> channels, boolean copy) {
            return new Target(machine.getBlockPos(), copy ? null : machine, copy ? Copy.of(host, channels) : new Live(host), channels,
                    host::burns, machine.footprint(), machine.structureBounds(),
                    machine.getBlockState().getBlock().getDescriptionId(), host.rodGrid(), host.rodCentre(), host.rodPitch(), host.coversRods());
        }

        /** Channel under {@code at}, -1 = none. */
        int slotAt(Vec3 at) {
            for (RodHost.Channel channel : channels) {
                if (Math.max(Math.abs(channel.top().x - at.x), Math.abs(channel.top().z - at.z)) < pitch / 2) return channel.slot();
            }
            return -1;
        }

        boolean live() {
            return machine == null || machine.isFormed() && !machine.isRemoved();
        }
    }

    private interface Rods {

        ItemStack rodIn(int slot);

        byte rodShare(int slot);

        Item wanted(int slot);
    }

    private record Live(RodHost host) implements Rods {

        @Override
        public ItemStack rodIn(int slot) {
            return host.rodIn(slot);
        }

        @Override
        public byte rodShare(int slot) {
            return host.rodShare(slot);
        }

        @Override
        public Item wanted(int slot) {
            return host.wanted(slot);
        }
    }

    private record Copy(ItemStack[] stacks, byte[] shares, Item[] kinds) implements Rods {

        static Copy of(RodHost host, List<RodHost.Channel> channels) {
            int size = 0;
            for (RodHost.Channel channel : channels) size = Math.max(size, channel.slot() + 1);
            Copy copy = new Copy(new ItemStack[size], new byte[size], new Item[size]);
            for (RodHost.Channel channel : channels) {
                int slot = channel.slot();
                copy.stacks[slot] = host.rodIn(slot).copy();
                copy.shares[slot] = host.rodShare(slot);
                copy.kinds[slot] = host.wanted(slot);
            }
            return copy;
        }

        @Override
        public ItemStack rodIn(int slot) {
            return stacks[slot];
        }

        @Override
        public byte rodShare(int slot) {
            return shares[slot];
        }

        @Override
        public Item wanted(int slot) {
            return kinds[slot];
        }
    }

    /** Ticks between two askings for the cover of a reactor in another region. */
    private static final int COVER = 5;

    static volatile CraneRegions regions = new CraneRegions() {};

    @SaveField
    private final CustomItemStackHandler store = new CustomItemStackHandler(HELD + 1);
    @SaveField
    private int[] cooling = new int[HELD + 1];
    @SaveField
    @SyncToClient
    private double bridge, trolley, drop = DRAWN;
    @SaveField
    @SyncToClient
    private boolean automatic = true;
    @SyncToClient
    private int[] span = new int[0];
    @SyncToClient
    private int[] kinds = new int[HELD + 1];
    @SyncToClient
    private CompoundTag page = new CompoundTag();

    @Nullable
    private Gantry gantry;
    private String fault = "no_runway";
    /** Why it stands still, empty = it does not have to. */
    private String stop = "";
    private List<Target> targets = List.of();
    private List<Target> remote = List.of();
    private Predicate<BlockPos> own = pos -> false;
    private boolean asked;
    @Nullable
    private BoundingBox[] refused;
    private int refusedAt;
    private final Deque<Order> orders = new ArrayDeque<>();
    @Nullable
    private Mission mission;
    private int age, pause, chosen, tool = CranePage.SWAP;
    private int key, keyLeft, handsOn;
    private boolean moved;

    private final double[] shown = { Double.NaN, 0, 0 }, before = new double[3];
    @Nullable
    private int coverAsked = -RodHost.UNCOVERED;
    private int coverSlot = -1;
    private volatile boolean coverOpen;
    private Gantry shownGantry;
    private int[] unpacked = new int[0];

    public CraneMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "KS");
    }

    @Nullable
    public Gantry gantry() {
        if (!isRemote()) return gantry;
        if (unpacked != span) {
            unpacked = span;
            shownGantry = Gantry.unpack(span);
        }
        return shownGantry;
    }

    CustomItemStackHandler store() {
        return store;
    }

    ItemStack held() {
        return store.getStackInSlot(HELD);
    }

    /** Upper end of the rod in the grab. */
    Vec3 grabAt() {
        return gantry.point(trolley, gantry.hook() - drop, bridge);
    }

    int cooling(int slot) {
        return cooling[slot];
    }

    String state() {
        return gantry == null ? fault : stop.equals("blocked") ? stop : handsOn > 0 ? "by_hand" : !stop.isEmpty() ? stop : mission != null ? "working" : automatic ? "idle" : "waiting";
    }

    public Direction viewerRight() {
        return getFrontFacing().getCounterClockWise();
    }

    public Vec3 consoleFloor() {
        return Vec3.atBottomCenterOf(cell(3, 0, 0));
    }

    /** Middle of the container's floor. */
    public Vec3 rack() {
        return Vec3.atBottomCenterOf(cell(3, 1, 2)).relative(getFrontFacing().getOpposite(), 0.5);
    }

    /** Upper end of the rod in {@code slot} of the container. */
    public Vec3 stand(int slot) {
        int i = slot % SIDE;
        double right = (slot >= SPENT ? 0.5 : -2.5) + (i % 4 + 0.5) / 2, back = -1 + (i / 4 + 0.5) / 2;
        return rack().relative(viewerRight(), right).relative(getFrontFacing().getOpposite(), back).add(0, Gantry.ROD, 0);
    }

    private Spot spot(int slot) {
        Vec3 top = stand(slot);
        return new Spot(null, slot, gantry.bridgeOf(top), gantry.trolleyOf(top), top.y);
    }

    private Spot spot(Target target, RodHost.Channel channel) {
        Vec3 top = channel.top();
        return new Spot(target.pos, channel.slot(), gantry.bridgeOf(top), gantry.trolleyOf(top), top.y);
    }

    private boolean reaches(Vec3 top) {
        double deep = gantry.hook() - top.y;
        return gantry.spans(top) && deep >= 0 && deep <= MAST.get();
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (age++ % SURVEY == 0) survey(level);
        else refresh(level);
        moved = false;
        stop = "";
        if (age % STOCK == 0) cool();
        if (gantry != null) {
            if (age % STOCK == 0) stock();
            if (drop > DRAWN) uncovered();
            drive(level);
        }
        if (moved) {
            setChanged();
            if (age % SYNC == 0) sync("bridge", "trolley", "drop");
        } else if (age % STOCK == 0) {
            sync("bridge", "trolley", "drop");
        }
        if (age % PAGE == 0) show(level);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (!isRemote()) count();
    }

    private void sync(String... fields) {
        for (String field : fields) syncDataHolder.markClientSyncFieldDirty(field);
    }

    /** Regions split since the survey: a reactor read directly may no longer be this thread's. */
    private void refresh(ServerLevel level) {
        for (Target target : targets) {
            if (target.machine != null && !regions.mayTouch(level, target.pos)) {
                survey(level);
                return;
            }
        }
    }

    /** Runways and reactors as they are now. */
    private void survey(ServerLevel level) {
        BlockPos base = cell(3, 0, 2);
        Gantry.Search search = gantry == null ? Gantry.find(level, base) : gantry.again(level, base);
        Gantry next = search.found();
        fault = search.fault();
        if (next != null && !reachesStore(next)) {
            next = null;
            fault = "off_container";
        }
        if (next == null ? gantry != null : !next.equals(gantry)) {
            gantry = next;
            mission = null;
            span = next == null ? new int[0] : next.pack();
            sync("span");
            if (next != null) {
                if (bridge == 0 && trolley == 0) {
                    bridge = next.bridgeOf(rack());
                    trolley = next.trolleyOf(rack());
                }
                bridge = Mth.clamp(bridge, next.bridgeFrom(), next.bridgeTo());
                trolley = Mth.clamp(trolley, next.trolleyFrom(), next.trolleyTo());
                sync("bridge", "trolley", "drop");
            }
        }
        own = footprint();
        if (gantry == null) {
            targets = remote = List.of();
        } else {
            reactors(level);
        }
    }

    private boolean reachesStore(Gantry gantry) {
        for (int slot : new int[] { 0, SIDE - 1, SPENT, HELD - 1 }) {
            Vec3 top = stand(slot);
            if (!gantry.spans(top) || gantry.hook() - top.y > MAST.get()) return false;
        }
        return true;
    }

    private void reactors(ServerLevel level) {
        List<Target> found = new ArrayList<>();
        List<ChunkPos> foreign = new ArrayList<>();
        AABB under = gantry.bounds().inflate(AROUND, 0, AROUND);
        for (int x = SectionPos.blockToSectionCoord(under.minX); x <= SectionPos.blockToSectionCoord(under.maxX); x++) {
            for (int z = SectionPos.blockToSectionCoord(under.minZ); z <= SectionPos.blockToSectionCoord(under.maxZ); z++) {
                ChunkPos at = new ChunkPos(x, z);
                if (regions.mayTouch(level, at.getWorldPosition())) {
                    reactors(level, at, false, found);
                } else {
                    foreign.add(at);
                }
            }
        }
        remote = remote.stream().filter(target -> foreign.contains(new ChunkPos(target.pos))).toList();
        merge(found);
        if (!foreign.isEmpty()) regions.onServerThread("rod crane survey", () -> fetch(level, foreign));
    }

    private void reactors(ServerLevel level, ChunkPos at, boolean copy, List<Target> found) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(at.x, at.z);
        if (chunk == null) return;
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            if (!(entity instanceof RodHost host) || !(entity instanceof ReactorMachine machine) || !machine.isFormed()) continue;
            List<RodHost.Channel> channels = host.rodChannels();
            if (channels.stream().noneMatch(channel -> reaches(channel.top()))) continue;
            found.add(Target.of(machine, host, channels, copy));
        }
    }

    private boolean leased(ServerLevel level) {
        regions.lease(level, getBlockPos());
        return !isRemoved() && isFormed() && gantry != null;
    }

    private void fetch(ServerLevel level, List<ChunkPos> foreign) {
        if (!leased(level)) return;
        List<Target> found = new ArrayList<>();
        for (ChunkPos at : foreign) {
            regions.lease(level, at.getWorldPosition());
            reactors(level, at, true, found);
        }
        remote = found;
        merge(new ArrayList<>(targets.stream().filter(target -> target.machine != null).toList()));
    }

    private void merge(List<Target> local) {
        local.addAll(remote);
        local.sort((a, b) -> a.pos.compareTo(b.pos));
        targets = local.size() > CranePage.MOST_REACTORS ? List.copyOf(local.subList(0, CranePage.MOST_REACTORS)) : local;
    }

    private void stock() {
        int free = free(0);
        if (free >= 0 && !targets.isEmpty()) {
            ItemStack rod = hatches.take(each -> burns(each) && (targets.size() == 1 || standing(each) < MOST_ALIKE));
            if (!rod.isEmpty()) put(free, rod);
        }
        for (int slot = SPENT; slot < HELD; slot++) {
            ItemStack rod = store.getStackInSlot(slot);
            if (rod.isEmpty() || cooling[slot] > 0) continue;
            if (hatches.give(rod.copy()).isEmpty()) put(slot, ItemStack.EMPTY);
            break;
        }
    }

    private void cool() {
        for (int slot = 0; slot < HELD; slot++) {
            if (cooling[slot] == 0) continue;
            cooling[slot] = Math.max(0, cooling[slot] - STOCK);
            setChanged();
        }
    }

    private int standing(ItemStack rod) {
        int alike = 0;
        for (int slot = 0; slot < SIDE; slot++) {
            if (store.getStackInSlot(slot).is(rod.getItem())) alike++;
        }
        return alike;
    }

    private boolean burns(ItemStack rod) {
        for (Target target : targets) {
            if (target.burns.test(rod)) return true;
        }
        return false;
    }

    private void put(int slot, ItemStack rod) {
        store.setStackInSlot(slot, rod);
        count();
        setChanged();
    }

    private void count() {
        int[] now = new int[HELD + 1];
        for (int slot = 0; slot < now.length; slot++) now[slot] = Item.getId(store.getStackInSlot(slot).getItem());
        kinds = now;
        sync("kinds");
    }

    private int standing(int from) {
        int rods = 0;
        for (int slot = from; slot < from + SIDE; slot++) if (!store.getStackInSlot(slot).isEmpty()) rods++;
        return rods;
    }

    /** First empty place from {@code from} on that side; -1 = full. */
    private int free(int from) {
        return first(from, ItemStack::isEmpty);
    }

    private int first(int from, Predicate<ItemStack> wanted) {
        for (int slot = from; slot < from + SIDE; slot++) {
            if (wanted.test(store.getStackInSlot(slot))) return slot;
        }
        return -1;
    }

    @Nullable
    private Target target(BlockPos reactor) {
        for (Target target : targets) {
            if (target.live() && target.pos.equals(reactor)) return target;
        }
        return null;
    }

    private void drive(ServerLevel level) {
        if (keyLeft > 0) {
            keyLeft--;
            steer();
            return;
        }
        if (handsOn > 0) handsOn--;
        if (asked) return;
        if (pause > 0) {
            pause--;
            return;
        }
        if (mission == null && handsOn == 0) mission = next();
        if (mission == null) {
            if (handsOn == 0) hoist(DRAWN);
            return;
        }
        Spot spot = held().isEmpty() ? mission.from : mission.to;
        if (spot == null) {
            mission = null;
            return;
        }
        if (Math.abs(bridge - spot.bridge) > 1e-6 || Math.abs(trolley - spot.trolley) > 1e-6) {
            if (hoist(DRAWN)) roll(spot.bridge - bridge, spot.trolley - trolley);
        } else if (hoist(gantry.hook() - spot.top)) {
            work(level, spot);
        }
    }

    private boolean powered() {
        if (hatches.consume(EU.asInt())) return true;
        stop = "no_power";
        return false;
    }

    /** True once there. */
    private boolean hoist(double to) {
        if (drop == to) return true;
        if (to > drop && !uncovered()) return false;
        move(bridge, trolley, Mth.clamp(to, drop - HOIST.get(), drop + HOIST.get()));
        return false;
    }

    /** Keeps the cover of the reactor below open. True if nothing is in the way. */
    private boolean uncovered() {
        Vec3 at = grabAt();
        for (Target target : targets) {
            AABB in = target.bounds;
            if (!target.covered || !target.live() || at.x < in.minX || at.x > in.maxX || at.z < in.minZ || at.z > in.maxZ) continue;
            int slot = target.slotAt(at);
            if (target.machine instanceof RodHost host) return host.uncoverRods(slot);
            if (age - coverAsked >= RodHost.UNCOVERED || slot != coverSlot) coverOpen = false;
            if (age - coverAsked >= COVER || slot != coverSlot) {
                coverAsked = age;
                coverSlot = slot;
                ServerLevel level = (ServerLevel) getLevel();
                regions.onServerThread("rod crane cover", () -> {
                    if (!leased(level)) return;
                    regions.lease(level, target.pos);
                    coverOpen = level.isLoaded(target.pos) && level.getBlockEntity(target.pos) instanceof RodHost host && host.uncoverRods(slot);
                });
            }
            return coverOpen;
        }
        return true;
    }

    private void roll(double alongLeft, double acrossLeft) {
        move(Mth.clamp(bridge + Mth.clamp(alongLeft, -BRIDGE.get(), BRIDGE.get()), gantry.bridgeFrom(), gantry.bridgeTo()),
                Mth.clamp(trolley + Mth.clamp(acrossLeft, -TROLLEY.get(), TROLLEY.get()), gantry.trolleyFrom(), gantry.trolleyTo()),
                drop);
    }

    private void move(double toBridge, double toTrolley, double toDrop) {
        if (!clear(toBridge, toTrolley, toDrop)) {
            stop = "blocked";
        } else if (powered()) {
            bridge = toBridge;
            trolley = toTrolley;
            drop = toDrop;
            moved = true;
        }
    }

    /** Only cells not filled already are looked at, so that the crane can back away from a block set into it. */
    private boolean clear(double toBridge, double toTrolley, double toDrop) {
        boolean rod = !held().isEmpty();
        BoundingBox[] now = gantry.occupied(bridge, trolley, drop, rod), next = gantry.occupied(toBridge, toTrolley, toDrop, rod);
        if (Arrays.equals(now, next)) return true;
        if (Arrays.equals(refused, next) && age - refusedAt < STOCK) return false;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (BoundingBox box : next) {
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    for (int z = box.minZ(); z <= box.maxZ(); z++) {
                        if (filled(now, at.set(x, y, z)) || !solid(at)) continue;
                        refused = next;
                        refusedAt = age;
                        return false;
                    }
                }
            }
        }
        refused = null;
        return true;
    }

    private static boolean filled(BoundingBox[] boxes, BlockPos at) {
        for (BoundingBox box : boxes) {
            if (box.isInside(at)) return true;
        }
        return false;
    }

    private boolean solid(BlockPos at) {
        Level level = getLevel();
        if (level.isOutsideBuildHeight(at)) return false;
        if (!level.isLoaded(at)) return true;
        if (level.getBlockState(at).getCollisionShape(level, at).isEmpty() || own.test(at)) return false;
        for (Target target : targets) {
            if (target.footprint.test(at)) return false;
        }
        return true;
    }

    private void work(ServerLevel level, Spot spot) {
        pause = WORK;
        if (spot.reactor == null) {
            exchange(level, spot, null);
        } else if (regions.mayTouch(level, spot.reactor)) {
            exchange(level, spot, host(level, spot));
        } else {
            ask(level, spot);
        }
    }

    /** Nothing moves until the server thread has both sides: no rod is ever in neither or in both. */
    private void ask(ServerLevel level, Spot spot) {
        asked = true;
        Mission of = mission;
        regions.onServerThread("rod crane exchange", () -> {
            boolean standing = leased(level);
            asked = false;
            if (!standing || mission != of) return;
            regions.lease(level, spot.reactor);
            exchange(level, spot, host(level, spot));
            recopy(level, spot.reactor);
        });
    }

    private void recopy(ServerLevel level, BlockPos reactor) {
        List<Target> next = new ArrayList<>(remote);
        next.replaceAll(target -> target.pos.equals(reactor) && level.getBlockEntity(reactor) instanceof ReactorMachine machine &&
                machine instanceof RodHost host && machine.isFormed() ? Target.of(machine, host, host.rodChannels(), true) : target);
        remote = next;
        List<Target> local = new ArrayList<>(targets.stream().filter(target -> target.machine != null).toList());
        merge(local);
    }

    @Nullable
    private static RodHost host(ServerLevel level, Spot spot) {
        return level.isLoaded(spot.reactor) && level.getBlockEntity(spot.reactor) instanceof ReactorMachine machine &&
                machine.isFormed() && machine instanceof RodHost host &&
                host.rodChannels().stream().anyMatch(channel -> channel.slot() == spot.slot) ? host : null;
    }

    private void exchange(ServerLevel level, Spot spot, @Nullable RodHost host) {
        if (held().isEmpty()) {
            ItemStack rod = pick(spot, host);
            if (rod.isEmpty() || mission.to == null) mission = null;
            if (rod.isEmpty()) return;
            put(HELD, rod);
            if (mission != null && mission.to.reactor == null) {
                Spot to = stash(rod);
                mission = to == null ? null : new Mission(mission.from, to);
            }
            sound(level, WFSounds.CRANE_GRAB.get());
            if (spot.reactor != null) sound(level, WFSounds.ROD_REMOVE.get());
        } else {
            mission = null;
            if (!seat(spot, host, held())) return;
            put(HELD, ItemStack.EMPTY);
            sound(level, spot.reactor != null ? WFSounds.ROD_INSERT.get() : WFSounds.CRANE_GRAB.get());
        }
    }

    private void sound(ServerLevel level, SoundEvent sound) {
        Vec3 at = grabAt();
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1.5F, 1);
    }

    private ItemStack pick(Spot spot, @Nullable RodHost host) {
        if (spot.reactor == null) {
            ItemStack rod = store.getStackInSlot(spot.slot).copy();
            if (!rod.isEmpty()) {
                cooling[HELD] = cooling[spot.slot];
                cooling[spot.slot] = 0;
                put(spot.slot, ItemStack.EMPTY);
            }
            return rod;
        }
        if (host == null) return ItemStack.EMPTY;
        ItemStack rod = host.pullRod(spot.slot);
        if (!rod.isEmpty()) {
            cooling[HELD] = burns(rod) ? 0 : 20 * COOLING.asInt();
            ((ReactorMachine) host).setChanged();
        }
        return rod;
    }

    private boolean seat(Spot spot, @Nullable RodHost host, ItemStack rod) {
        if (spot.reactor == null) {
            if (!store.getStackInSlot(spot.slot).isEmpty()) return false;
            cooling[spot.slot] = cooling[HELD];
            cooling[HELD] = 0;
            put(spot.slot, rod.copy());
            return true;
        }
        if (host == null || !host.burns(rod) || !host.rodIn(spot.slot).isEmpty()) return false;
        host.seatRod(spot.slot, rod.copy());
        ((ReactorMachine) host).setChanged();
        return true;
    }

    /** What to do next; leaves in {@code stop} why there is nothing. */
    @Nullable
    private Mission next() {
        if (!held().isEmpty()) {
            Spot stash = stash(held());
            return stash == null ? null : new Mission(stash, stash);
        }
        while (!orders.isEmpty()) {
            Order order = orders.peek();
            Target target = target(order.reactor);
            if (target == null || target.rods.rodIn(order.slot).isEmpty() != order.load) {
                orders.poll();
                continue;
            }
            Mission mission = order.load ? load(target, order.slot, target.burns) : unload(target, order.slot);
            if (mission != null) orders.poll();
            return mission;
        }
        for (Target target : targets) {
            if (!automatic || !target.live()) continue;
            for (RodHost.Channel channel : target.channels) {
                if (!reaches(channel.top())) continue;
                int slot = channel.slot();
                byte share = target.rods.rodShare(slot);
                Mission mission = share == RodHost.SPENT ? unload(target, slot) : share != RodHost.NO_ROD ? null :
                        load(target, slot, rod -> rod.is(target.rods.wanted(slot)));
                if (mission != null) return mission;
                if (stop.equals("no_fresh")) stop = "";
            }
        }
        return null;
    }

    @Nullable
    private Spot stash(ItemStack rod) {
        int free = burns(rod) ? free(0) : -1;
        if (free < 0) free = free(SPENT);
        if (free < 0) stop = "spent_full";
        return free < 0 ? null : spot(free);
    }

    @Nullable
    private Mission unload(Target target, int slot) {
        Spot to = stash(target.rods.rodIn(slot));
        return to == null ? null : new Mission(spot(target, channel(target, slot)), to);
    }

    @Nullable
    private Mission load(Target target, int slot, Predicate<ItemStack> wanted) {
        int from = first(0, rod -> !rod.isEmpty() && wanted.test(rod));
        if (from < 0) stop = "no_fresh";
        return from < 0 ? null : new Mission(spot(from), spot(target, channel(target, slot)));
    }

    private static RodHost.Channel channel(Target target, int slot) {
        for (RodHost.Channel channel : target.channels) {
            if (channel.slot() == slot) return channel;
        }
        throw new IllegalStateException("no channel " + slot);
    }

    private void steer() {
        Direction right = viewerRight(), ahead = getFrontFacing().getOpposite();
        if (key == CranePage.UP) {
            hoist(DRAWN);
        } else if (key == CranePage.DOWN) {
            Spot under = under(spot -> true);
            hoist(under == null ? 0 : gantry.hook() - under.top);
        } else if (hoist(DRAWN)) {
            Direction way = switch (key) {
                case CranePage.LEFT -> right.getOpposite();
                case CranePage.RIGHT -> right;
                case CranePage.AHEAD -> ahead;
                default -> ahead.getOpposite();
            };
            int step = way.getAxisDirection().getStep();
            if (way.getAxis() == gantry.along()) roll(step, 0);
            else roll(0, step);
        }
    }

    /** Nearest place under the grab, null = none close enough. */
    @Nullable
    private Spot under(Predicate<Spot> wanted) {
        List<Spot> spots = new ArrayList<>();
        for (int slot = 0; slot < HELD; slot++) spots.add(spot(slot));
        for (Target target : targets) {
            for (RodHost.Channel channel : target.channels) {
                if (target.live() && reaches(channel.top())) spots.add(spot(target, channel));
            }
        }
        Spot best = null;
        double least = NEAR;
        for (Spot spot : spots) {
            double off = Math.hypot(spot.bridge - bridge, spot.trolley - trolley);
            if (off < least && wanted.test(spot)) {
                best = spot;
                least = off;
            }
        }
        return best;
    }

    private boolean filled(Spot spot) {
        Target target = spot.reactor == null ? null : target(spot.reactor);
        return !(target == null ? store.getStackInSlot(spot.slot) : target.rods.rodIn(spot.slot)).isEmpty();
    }

    @Override
    public String screenPage() {
        return CranePage.ID;
    }

    @Override
    public double screenTrend() {
        return 0;
    }

    @Override
    public void pressScreen(int button) {
        if (getLevel() instanceof ServerLevel level) refresh(level);
        if (gantry == null) return;
        if (button >= CranePage.ROD) {
            order(button - CranePage.ROD);
        } else if (button >= CranePage.REACTOR) {
            chosen = button - CranePage.REACTOR;
        } else if (button == CranePage.GRAB) {
            boolean full = !held().isEmpty();
            Spot under = under(spot -> filled(spot) != full);
            mission = under == null ? null : new Mission(under, full ? under : null);
            handsOn = HANDS_ON;
        } else if (button >= CranePage.LEFT) {
            key = button;
            keyLeft = KEY_HELD;
            handsOn = HANDS_ON;
            mission = null;
        } else if (button == CranePage.AUTO) {
            automatic = !automatic;
            sync("automatic");
            setChanged();
        } else if (button == CranePage.CLEAR) {
            orders.clear();
            if (held().isEmpty()) mission = null;
        } else {
            tool = button;
        }
    }

    private void order(int cell) {
        Target target = chosen();
        if (target == null) return;
        for (RodHost.Channel channel : target.channels) {
            if (cell(target, channel) != cell || !reaches(channel.top())) continue;
            BlockPos at = target.pos;
            orders.removeIf(order -> order.reactor.equals(at) && order.slot == channel.slot());
            boolean empty = target.rods.rodIn(channel.slot()).isEmpty();
            if (!empty && tool != CranePage.LOAD) orders.add(new Order(at, channel.slot(), false));
            if (tool != CranePage.UNLOAD && (empty || tool == CranePage.SWAP)) orders.add(new Order(at, channel.slot(), true));
        }
    }

    @Nullable
    private Target chosen() {
        return targets.isEmpty() ? null : targets.get(Math.min(chosen, targets.size() - 1));
    }

    /** Where {@code point} is as the operator sees it: to the right, ahead. */
    private double[] seen(Vec3 point) {
        Vec3 off = point.subtract(rack());
        Direction right = viewerRight(), ahead = getFrontFacing().getOpposite();
        return new double[] { off.x * right.getStepX() + off.z * right.getStepZ(), off.x * ahead.getStepX() + off.z * ahead.getStepZ() };
    }

    private int cell(Target target, RodHost.Channel channel) {
        double[] at = seen(channel.top()), middle = seen(target.centre);
        int grid = target.grid, half = grid / 2;
        return (half - (int) Math.round((at[1] - middle[1]) / target.pitch)) * grid + half + (int) Math.round((at[0] - middle[0]) / target.pitch);
    }

    /** Left, top, right, bottom in thousandths of the ground under the crane. */
    private int[] box(Vec3 a, Vec3 b) {
        AABB ground = gantry.bounds();
        double[] low = seen(ground.getMinPosition()), high = seen(ground.getMaxPosition()), from = seen(a), to = seen(b);
        double left = Math.min(low[0], high[0]), far = Math.max(low[1], high[1]);
        double wide = Math.abs(high[0] - low[0]), deep = Math.abs(high[1] - low[1]);
        double[] box = { (Math.min(from[0], to[0]) - left) / wide, (far - Math.max(from[1], to[1])) / deep,
                (Math.max(from[0], to[0]) - left) / wide, (far - Math.min(from[1], to[1])) / deep };
        return Arrays.stream(box).mapToInt(v -> (int) Math.round(1000 * Math.clamp(v, 0, 1))).toArray();
    }

    @Override
    public void writeScreen(CompoundTag out) {
        if (getLevel() instanceof ServerLevel level) refresh(level);
        out.putString("state", state());
        out.putBoolean("auto", automatic);
        out.putInt("tool", tool);
        out.putInt("orders", orders.size());
        out.putInt("fresh", standing(0));
        out.putInt("spent", standing(SPENT));
        out.putString("held", held().isEmpty() ? "" : held().getDescriptionId());
        int hot = 0, soonest = Integer.MAX_VALUE;
        for (int slot = SPENT; slot < HELD; slot++) {
            if (cooling[slot] == 0) continue;
            hot++;
            soonest = Math.min(soonest, cooling[slot]);
        }
        out.putInt("hot", hot);
        out.putInt("cool", hot == 0 ? 0 : (soonest + 19) / 20);
        if (gantry == null) return;
        out.putFloat("deep", (float) Math.max(0, drop));
        out.putFloat("mast", (float) MAST.get());
        Vec3 grab = gantry.point(trolley, 0, bridge);
        out.putIntArray("grab", box(grab, grab));
        out.putIntArray("store", box(rack().relative(viewerRight(), -3.5).relative(getFrontFacing(), 2), rack().relative(viewerRight(), 3.5).relative(getFrontFacing(), -2)));
        List<Integer> boxes = new ArrayList<>();
        for (Target target : targets) {
            AABB bounds = target.bounds;
            for (int side : box(bounds.getMinPosition(), bounds.getMaxPosition())) boxes.add(side);
        }
        out.putIntArray("reactors", boxes);
        Target target = chosen();
        if (target == null || !target.live()) return;
        byte[] rods = new byte[target.grid * target.grid], marks = new byte[rods.length];
        int[] kinds = new int[rods.length];
        Arrays.fill(rods, CranePage.NO_CHANNEL);
        Spot goal = mission == null ? null : held().isEmpty() ? mission.from : mission.to, under = under(spot -> true);
        for (RodHost.Channel channel : target.channels) {
            int cell = cell(target, channel);
            BlockPos at = target.pos;
            rods[cell] = target.rods.rodShare(channel.slot());
            kinds[cell] = Item.getId(target.rods.rodIn(channel.slot()).getItem());
            boolean ordered = orders.stream().anyMatch(order -> order.reactor.equals(at) && order.slot == channel.slot());
            marks[cell] = (byte) ((reaches(channel.top()) ? 0 : 1) | (ordered || is(goal, at, channel) ? 2 : 0) | (is(under, at, channel) ? 4 : 0));
        }
        out.putInt("chosen", targets.indexOf(target));
        out.putString("reactor", target.name);
        out.putInt("grid", target.grid);
        out.putByteArray("rods", rods);
        out.putIntArray("kinds", kinds);
        out.putByteArray("marks", marks);
    }

    private static boolean is(@Nullable Spot spot, BlockPos reactor, RodHost.Channel channel) {
        return spot != null && reactor.equals(spot.reactor) && spot.slot == channel.slot();
    }

    /** Page of the console's own glass, sent only while somebody is close enough to read it. */
    private void show(ServerLevel level) {
        Vec3 at = consoleFloor();
        if (level.getNearestPlayer(at.x, at.y, at.z, CLOSE, false) == null) return;
        CompoundTag next = new CompoundTag();
        writeScreen(next);
        next.putInt("time", (int) (level.getDayTime() % 24_000) / 100 * 100);
        next.putString("page", CranePage.ID);
        if (next.equals(page)) return;
        page = next;
        sync("page");
    }

    public CompoundTag page() {
        return page;
    }

    public static float unitsWide() {
        return (float) (2 * GLASS_HALF) * DENSITY;
    }

    public static float unitsHigh() {
        return (float) (GLASS_HIGH - GLASS_LOW) * DENSITY;
    }

    /** Where {@code player} looks at the glass, in units from its top left; null = elsewhere. */
    @Nullable
    public float[] glass(Player player) {
        double[] at = aim(player, GLASS_AT, false);
        return at == null || Math.abs(at[0]) > GLASS_HALF || at[1] < GLASS_LOW || at[1] > GLASS_HIGH ? null :
                new float[] { (float) (at[0] + GLASS_HALF) * DENSITY, (float) (GLASS_HIGH - at[1]) * DENSITY };
    }

    /** Button of {@link CranePage} for the stick {@code player} points at, -1 = none. */
    public int stick(Player player) {
        double[] at = aim(player, DESK, true);
        if (at == null || Math.abs(at[1] - STICK_AT) > STICK_DEEP + 0.05) return -1;
        for (int i = 0; i < STICKS.length; i++) {
            double right = (at[0] - STICKS[i]) / STICK_WIDE, near = (at[1] - STICK_AT) / STICK_DEEP;
            if (Math.abs(right) > 1) continue;
            boolean sideways = Math.abs(right) > Math.abs(near);
            if (i == 0) return sideways ? right > 0 ? CranePage.RIGHT : CranePage.LEFT : near > 0 ? CranePage.BACK : CranePage.AHEAD;
            return sideways ? CranePage.GRAB : near > 0 ? CranePage.UP : CranePage.DOWN;
        }
        return -1;
    }

    /** Hits the upright plane {@code at} before the console (right, up) or the level one {@code at} above its floor (right, near). */
    @Nullable
    private double[] aim(Player player, double at, boolean level) {
        Vec3 eye = player.getEyePosition().subtract(consoleFloor()), look = player.getViewVector(1);
        Direction right = viewerRight(), near = getFrontFacing();
        double[] from = { eye.x * right.getStepX() + eye.z * right.getStepZ(), eye.y, eye.x * near.getStepX() + eye.z * near.getStepZ() };
        double[] way = { look.x * right.getStepX() + look.z * right.getStepZ(), look.y, look.x * near.getStepX() + look.z * near.getStepZ() };
        int axis = level ? 1 : 2;
        double steps = (at - from[axis]) / way[axis];
        if (way[axis] >= 0 || steps < 0 || steps > REACH) return null;
        return new double[] { from[0] + way[0] * steps, from[level ? 2 : 1] + way[level ? 2 : 1] * steps };
    }

    /** The player used a block of the console; false = pointed at nothing on it. */
    boolean use(Player player) {
        if (!isFormed()) return false;
        float[] at = glass(player);
        int button = at == null ? stick(player) : ScreenPages.at(ScreenPages.buttons(page, unitsWide(), unitsHigh()), at[0], at[1]);
        if (button >= 0 && !isRemote()) {
            pressScreen(button);
            if (button < CranePage.LEFT || button >= CranePage.GRAB) {
                getLevel().playSound(null, getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.3F, 1.4F);
            }
        }
        return at != null || button >= 0;
    }

    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        if (context.getHand() == InteractionHand.MAIN_HAND && !context.getPlayer().isShiftKeyDown() && use(context.getPlayer())) {
            return InteractionResult.sidedSuccess(isRemote());
        }
        return super.onUse(context);
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        for (int slot = 0; slot <= HELD; slot++) {
            Containers.dropItemStack(getLevel(), getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ(), store.getStackInSlot(slot));
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        double[] now = { bridge, trolley, drop };
        for (int i = 0; i < now.length; i++) {
            if (Double.isNaN(shown[0])) System.arraycopy(now, 0, shown, 0, now.length);
            before[i] = shown[i];
            shown[i] += (now[i] - shown[i]) * 0.35;
        }
        MotorLoop.keep(this, WFSounds.SENSOR_WINCH.get(), 1, 2, 1.5F, this::speed);
    }

    private double speed() {
        double fastest = 0;
        for (int i = 0; i < shown.length; i++) fastest = Math.max(fastest, Math.abs(shown[i] - before[i]) / 0.1);
        return fastest < 0.05 ? 0 : Math.min(1, fastest);
    }

    public double bridge(float partialTick) {
        return Mth.lerp(partialTick, before[0], shown[0]);
    }

    public double trolley(float partialTick) {
        return Mth.lerp(partialTick, before[1], shown[1]);
    }

    public double drop(float partialTick) {
        return Mth.lerp(partialTick, before[2], shown[2]);
    }

    /** Rod in a store slot, {@link #HELD} = in the grab; air = none. */
    public Item rod(int slot) {
        return Item.byId(kinds[slot]);
    }

    public AABB craneBounds() {
        Gantry over = gantry();
        AABB own = structureBounds();
        return over == null ? own : own.minmax(over.bounds().expandTowards(0, 9, 0));
    }

    @Override
    protected boolean isReacting() {
        return moved;
    }

    @Override
    protected boolean inDanger() {
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {}

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {
        lines.add(WFMuiWidgets.formedLine(formed, () -> Component.translatable("wfcore.screen.rod_crane.state." + page.getString("state"))));
        lines.add(WFMuiWidgets.formedLine(formed, () -> Component.translatable("wfcore.reactor.rod_crane.store",
                standing(0), standing(SPENT), SIDE)));
        lines.add(WFMuiWidgets.formedLine(formed, () -> Component.translatable("wfcore.reactor.rod_crane.console")));
    }
}

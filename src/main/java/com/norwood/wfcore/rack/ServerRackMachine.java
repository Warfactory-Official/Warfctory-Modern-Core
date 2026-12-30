package com.norwood.wfcore.rack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalComputationHatchMachine;
import com.norwood.wfcore.client.render.gltf.IAnimatedMachine;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.common.machine.IWideRenderBoundsMachine;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.rack.client.RackHum;
import com.wf.wflib.explosion.api.ExplosionAEF;
import com.wf.wflib.explosion.api.ExplosionSmallCreator;
import com.wf.wflib.probe.api.ProbeInventory;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;

/**
 * Computation provider, 3 wide, 3 tall, 2 deep: four sliding shelves of three {@link RackCard}s. The cards of a
 * shelf that is out do nothing.
 */
public class ServerRackMachine extends MultiblockControllerMachine
                               implements IOpticalComputationProvider, IControllable, IMuiMachine, IAnimatedMachine, IWideRenderBoundsMachine {

    /** Along the front's clockwise, then up, then back to front. */
    public static final String[][] SLICES = { { "BF", "BF", "BF" }, { "BF", "BF", "BS" }, { "BF", "BF", "BF" } };

    public enum Status {
        OFF,
        NO_POWER,
        EMPTY,
        NO_MEMORY,
        OVERHEATED,
        CRITICAL,
        HOT,
        MEMORY_LIMIT,
        IDLE,
        RUNNING;

        /** Fans turn. */
        public boolean on() {
            return this != OFF && this != NO_POWER && this != EMPTY;
        }
    }

    /** What the cards of the closed shelves add up to; units as {@link RackCard}. */
    public record Totals(int compute, int memory, int cooling, int heat, int power) {

        public int output() {
            return Math.min(compute, memory);
        }

        /** Degrees above ambient a rack settles at. */
        public double rise(double load) {
            return RATED_RISE * heat * load / cooling;
        }

        public long draw(double load) {
            return Math.round(power * (0.1 + 0.9 * load));
        }
    }

    /** Degrees above ambient at which a fan card carries its {@link RackCard#cooling}. */
    public static final int RATED_RISE = 48;
    private static final int CASE_COOLING = 16;
    public static final double SLOW_FROM = 85;
    public static final double SHUT_DOWN = 100;
    public static final double RESTART = 60;
    /** With the safety off. */
    public static final double EXPLODES = 120;
    private static final float BLAST = 5;
    private static final int ALARM_TICKS = 40;
    private static final double SLOWEST = 0.5;
    /** Share of the way to its balance a rack warms in a tick, and the most degrees. */
    private static final double INERTIA = 0.003;
    private static final double FASTEST = 0.1;
    private static final int SYNC_TICKS = 10;
    private static final int WIDTH = 3;
    /** Between a rack's start and stop sounds: power at its limit comes and goes every tick. */
    private static final int SOUND_GAP = 60;
    /** Racks of a row that start or stop within this many ticks sound once. */
    private static final int TOGETHER = 20;

    @SaveField
    private final CustomItemStackHandler cards = new CustomItemStackHandler(RackAim.SHELVES * RackAim.SLOTS);
    @SaveField
    private double temperature = Double.NaN;
    @SaveField
    private boolean overheated;
    @SaveField
    private boolean workingEnabled = true;
    @SaveField
    private boolean heardOn;
    @SaveField
    @SyncToClient
    private boolean safety = true;

    /** {@link RackCard#code}, 4 bits a slot. */
    @SyncToClient
    private long shownCards;
    @SyncToClient
    private int openShelf = -1;
    @SyncToClient
    private int output;
    @SyncToClient
    private int capacity;
    @SyncToClient
    private int shownTemperature;
    @SyncToClient
    private int status;
    @SyncToClient
    private boolean linked;
    @SyncToClient
    private double ambient;

    private IEnergyContainer energy = new EnergyContainerList(List.of());
    private boolean cardsChanged = true;
    private Totals totals = new Totals(0, 0, CASE_COOLING, 0, 0);
    private int requested;
    private int limit;
    private List<ServerRackMachine> row = List.of();
    private long rowTick = Long.MIN_VALUE;
    private long heardAt = -SOUND_GAP;
    private long slideInAt = Long.MIN_VALUE;
    private long brokenAt = Long.MIN_VALUE;
    private long burstAt = Long.MIN_VALUE;
    @Nullable
    private TickableSubscription ticking;

    /** Client only. */
    public final RackMotion motion = new RackMotion();

    public ServerRackMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    //////////////////// structure ////////////////////

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> hatches = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.getHandlerIO().support(IO.IN)) {
                    handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                            .map(IEnergyContainer.class::cast).forEach(hatches::add);
                }
            }
        }
        energy = new EnergyContainerList(hatches);
        link(getParts().stream().anyMatch(OpticalComputationHatchMachine.class::isInstance));
        cardsChanged = true;
        if (!isRemote()) {
            ambient = Climate.ambient(getLevel(), getBlockPos());
            syncDataHolder.markClientSyncFieldDirty("ambient");
            ticking = subscribeServerTick(ticking, this::tick);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        brokenAt = getLevel().getGameTime();
        energy = new EnergyContainerList(List.of());
        limit = requested = 0;
        link(false);
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
        if (!isRemote()) {
            open(-1);
        }
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        cards.dropInventoryInWorld(getLevel(), getBlockPos());
    }

    private void link(boolean now) {
        if (now != linked) {
            linked = now;
            syncDataHolder.markClientSyncFieldDirty("linked");
        }
    }

    double ambient() {
        return ambient;
    }

    //////////////////// shelves ////////////////////

    /** Out, or back in if it is out. */
    public void slide(Player player, int shelf) {
        if (openShelf == shelf) {
            open(-1);
        } else if (blocked(shelf)) {
            player.displayClientMessage(Component.translatable("wfcore.rack.blocked"), true);
        } else {
            open(shelf);
        }
    }

    public boolean blocked(int shelf) {
        return getLevel().getBlockCollisions(null, RackAim.swept(getBlockPos(), getFrontFacing(), shelf)).iterator().hasNext();
    }

    boolean holds(BlockPos pos) {
        BlockPos from = getBlockPos().subtract(pos);
        Direction front = getFrontFacing();
        int depth = from.getX() * front.getStepX() + from.getZ() * front.getStepZ();
        int side = from.getX() * front.getStepZ() - from.getZ() * front.getStepX();
        return depth >= 0 && depth < 2 && Math.abs(side) <= 1 && from.getY() >= 0 && from.getY() < 3;
    }

    /** Throws every shelf out of the front, its cards with it. Once a blast, which may already have broken the structure. */
    public void burst() {
        long now = getLevel().getGameTime();
        if (burstAt == now || !isFormed() && brokenAt != now) {
            return;
        }
        burstAt = now;
        ServerLevel level = (ServerLevel) getLevel();
        Direction front = getFrontFacing();
        Vec3 ahead = Vec3.atLowerCornerOf(front.getNormal()), side = Vec3.atLowerCornerOf(RackAim.right(front).getNormal());
        for (int k = 0; k < RackAim.SHELVES; k++) {
            int load = 0;
            for (int i = 0; i < RackAim.SLOTS; i++) {
                load |= RackCard.code(cards.getStackInSlot(k * RackAim.SLOTS + i)) << 4 * i;
            }
            Vec3 at = RackAim.point(getBlockPos(), front, 24, RackAim.SHELF_TOP + RackAim.SHELF_PITCH * k + RackAim.SHELF_HEIGHT, 16);
            Vec3 velocity = ahead.scale(level.random.triangle(1.15, 0.45)).add(side.scale(level.random.triangle(0, 0.4)))
                    .add(0, level.random.triangle(0.35, 0.2), 0);
            RackShelfEntity shelf = RackShelfEntity.of(level, at, front, k, load, velocity);
            if (level.noBlockCollision(shelf, shelf.getBoundingBox())) {
                for (int i = 0; i < RackAim.SLOTS; i++) {
                    cards.setStackInSlot(k * RackAim.SLOTS + i, ItemStack.EMPTY);
                }
                level.addFreshEntity(shelf);
            }
        }
        cardsChanged = true;
        setChanged();
        Vec3 mouth = RackAim.point(getBlockPos(), front, 24, 28, 8);
        ExplosionSmallCreator.composeEffect(level, mouth.x, mouth.y, mouth.z, 14, 1.6F, 0.6F);
    }

    private void explode() {
        ServerLevel level = (ServerLevel) getLevel();
        BlockPos pos = getBlockPos();
        Vec3 middle = Vec3.atCenterOf(pos.below());
        burst();
        new ExplosionAEF(level, middle.x, middle.y, middle.z, BLAST).makeStandard().explode();
        // Spared where a claim shields its blocks.
        if (level.getBlockEntity(pos) == this) {
            level.destroyBlock(pos, true);
        }
    }

    private void open(int shelf) {
        if (openShelf == shelf) {
            return;
        }
        if (shelf >= 0) {
            play(WFSounds.RACK_SHELF_OUT, 0.7F);
        }
        if (openShelf >= 0) {
            slideInAt = getLevel().getGameTime() + (RackAim.tilts(openShelf) ? RackMotion.TIP_TICKS : 1);
        }
        openShelf = shelf;
        cardsChanged = true;
        syncDataHolder.markClientSyncFieldDirty("openShelf");
    }

    private void play(Holder<SoundEvent> sound, float volume) {
        getLevel().playSound(null, getBlockPos(), sound.value(), SoundSource.BLOCKS, volume, 1);
    }

    private void hearFans(long now) {
        boolean on = getStatus().on();
        if (on == heardOn || now - heardAt < SOUND_GAP) {
            return;
        }
        boolean heard = getRow().stream().anyMatch(rack -> rack != this && rack.heardOn == on && now - rack.heardAt < TOGETHER);
        heardOn = on;
        heardAt = now;
        setChanged();
        if (!heard) {
            play(on ? WFSounds.RACK_START : WFSounds.RACK_STOP, 0.8F);
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (isFormed() && !motion.humming) {
            RackHum.start(this);
        }
    }

    /** @param card taken from what the player carries, null = only take out */
    public boolean swap(Player player, int slot, @Nullable RackCard card) {
        ItemStack inside = cards.getStackInSlot(slot);
        ItemStack carried = card == null ? ItemStack.EMPTY : ProbeInventory.find(player, stack -> RackCard.of(stack) == card);
        if (slot / RackAim.SLOTS != openShelf || (card == null ? inside : carried).isEmpty()) {
            return false;
        }
        cards.setStackInSlot(slot, carried.copyWithCount(1));
        carried.consume(1, player);
        if (!inside.isEmpty()) {
            player.getInventory().placeItemBackInInventory(inside);
        }
        cardsChanged = true;
        setChanged();
        play(card != null ? WFSounds.RACK_CARD_IN : WFSounds.RACK_CARD_OUT, 0.8F);
        return true;
    }

    //////////////////// computation ////////////////////

    private void countCards() {
        cardsChanged = false;
        long shown = 0;
        for (int i = 0; i < cards.getSlots(); i++) {
            shown |= (long) RackCard.code(cards.getStackInSlot(i)) << 4 * i;
        }
        if (shown != shownCards) {
            shownCards = shown;
            syncDataHolder.markClientSyncFieldDirty("shownCards");
        }
        totals = getTotals();
    }

    private void tick() {
        if (cardsChanged) {
            countCards();
        }
        if (Double.isNaN(temperature)) {
            temperature = ambient;
        }
        int served = requested;
        requested = 0;
        double load = totals.compute == 0 ? 0 : Math.min(1, (double) served / totals.compute);

        double balance = ambient + totals.rise(load);
        temperature += Math.clamp((balance - temperature) * INERTIA, -FASTEST, FASTEST);
        if (!safety && temperature >= EXPLODES) {
            explode();
            return;
        }
        overheated = safety && (temperature >= SHUT_DOWN || overheated && temperature > RESTART);

        long draw = totals.draw(load);
        boolean powered = energy.getEnergyStored() >= draw;
        boolean on = workingEnabled && powered && !overheated;
        if (on) {
            energy.removeEnergy(draw);
        }
        double pace = !safety ? 1 : 1 - (1 - SLOWEST) * Math.clamp((temperature - SLOW_FROM) / (SHUT_DOWN - SLOW_FROM), 0, 1);
        int full = totals.output();
        limit = on ? (int) (full * pace) : 0;

        Status now = !workingEnabled ? Status.OFF : overheated ? Status.OVERHEATED : totals.compute == 0 ? Status.EMPTY :
                !powered ? Status.NO_POWER : totals.memory == 0 ? Status.NO_MEMORY : !safety && temperature > SHUT_DOWN ? Status.CRITICAL :
                        safety && temperature > SLOW_FROM ? Status.HOT :
                        totals.memory < totals.compute && served >= totals.memory ? Status.MEMORY_LIMIT : served == 0 ? Status.IDLE : Status.RUNNING;
        if (now.ordinal() != status) {
            if (now == Status.OVERHEATED) {
                play(WFSounds.RACK_OVERHEAT, 1);
            }
            status = now.ordinal();
            syncDataHolder.markClientSyncFieldDirty("status");
        }
        long time = getLevel().getGameTime();
        if (time == slideInAt) {
            play(WFSounds.RACK_SHELF_IN, 0.7F);
        }
        hearFans(time);
        if (now == Status.CRITICAL && time % ALARM_TICKS == 0) {
            play(WFSounds.RACK_OVERHEAT, 1);
        }
        if (time % SYNC_TICKS == 0) {
            show(on ? served : 0, full, (int) Math.round(temperature));
        }
    }

    private void show(int newOutput, int newCapacity, int newTemperature) {
        if (newOutput != output) {
            output = newOutput;
            syncDataHolder.markClientSyncFieldDirty("output");
        }
        if (newCapacity != capacity) {
            capacity = newCapacity;
            syncDataHolder.markClientSyncFieldDirty("capacity");
        }
        if (newTemperature != shownTemperature) {
            shownTemperature = newTemperature;
            syncDataHolder.markClientSyncFieldDirty("shownTemperature");
        }
    }

    /** This and the formed racks side by side with it, fronts in line; any member's hatch answers for all. */
    public List<ServerRackMachine> getRow() {
        long now = getLevel().getGameTime();
        if (rowTick != now) {
            ServerRackMachine first = this;
            for (ServerRackMachine next = this; next != null; next = next.beside(-WIDTH)) {
                first = next;
            }
            List<ServerRackMachine> found = new ArrayList<>();
            for (ServerRackMachine next = first; next != null; next = next.beside(WIDTH)) {
                found.add(next);
                next.row = found;
                next.rowTick = now;
            }
        }
        return row;
    }

    @Nullable
    private ServerRackMachine beside(int blocks) {
        BlockPos pos = getBlockPos().relative(getFrontFacing().getClockWise(), blocks);
        return getLevel().isLoaded(pos) && getLevel().getBlockEntity(pos) instanceof ServerRackMachine rack && rack.isFormed() &&
                rack.getFrontFacing() == getFrontFacing() ? rack : null;
    }

    private int free() {
        return Math.max(0, limit - requested);
    }

    @Override
    public int requestCWUt(int cwut, boolean simulate, @NotNull Collection<IOpticalComputationProvider> seen) {
        if (seen.contains(this)) {
            return 0;
        }
        List<ServerRackMachine> racks = getRow();
        seen.addAll(racks);
        int room = racks.stream().mapToInt(ServerRackMachine::free).sum();
        int granted = Math.clamp(cwut, 0, room);
        if (!simulate) {
            int left = granted;
            for (ServerRackMachine rack : racks) {
                int free = rack.free();
                if (free > 0) {
                    int share = (int) Math.ceilDiv((long) left * free, (long) room);
                    rack.requested += share;
                    left -= share;
                    room -= free;
                }
            }
        }
        return granted;
    }

    @Override
    public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (seen.contains(this)) {
            return 0;
        }
        List<ServerRackMachine> racks = getRow();
        seen.addAll(racks);
        return racks.stream().mapToInt(rack -> rack.limit).sum();
    }

    @Override
    public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
        return false;
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean enabled) {
        workingEnabled = enabled;
        setChanged();
    }

    //////////////////// shown ////////////////////

    /** Formed: {@link RackProbe} opens it. */
    @Override
    public boolean shouldOpenUI(Player player, InteractionHand hand, BlockHitResult hit) {
        return !isFormed();
    }

    @Override
    public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        return isFormed() ? ServerRackGui.build(this) : IMuiMachine.super.buildUI(data, sync, settings);
    }

    public Totals getTotals() {
        int compute = 0, memory = 0, cooling = CASE_COOLING, heat = 0, power = 0;
        for (int i = 0; i < cards.getSlots(); i++) {
            RackCard card = getCard(i);
            if (card != null && i / RackAim.SLOTS != openShelf) {
                compute += card.compute();
                memory += card.memory();
                cooling += card.cooling();
                heat += card.heat();
                power += card.power();
            }
        }
        return new Totals(compute, memory, cooling, heat, power);
    }

    /** Has a data hatch of its own. */
    public boolean isLinked() {
        return linked;
    }

    public boolean isSafe() {
        return safety;
    }

    /** Off: neither slows nor stops for heat, explodes at {@link #EXPLODES}. */
    public void setSafe(boolean on) {
        safety = on;
        setChanged();
        syncDataHolder.markClientSyncFieldDirty("safety");
    }

    public int getOutput() {
        return output;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getTemperature() {
        return shownTemperature;
    }

    public Status getStatus() {
        return Status.values()[status];
    }

    public int getOpenShelf() {
        return openShelf;
    }

    @Nullable
    public RackCard getCard(int slot) {
        int code = (int) (shownCards >>> 4 * slot) & 15;
        return code == 0 ? null : RackCard.ALL.get(code - 1);
    }

    @Override
    public boolean shouldRenderModel() {
        return isFormed();
    }

    /** Highest tier of {@code kind} (null = any) in the slots from {@code first} up to {@code end}; LV = none. */
    public int getTier(@Nullable RackCard.Kind kind, int first, int end) {
        int tier = GTValues.LV;
        for (int i = first; i < end; i++) {
            RackCard card = getCard(i);
            if (card != null && (kind == null || card.kind() == kind)) {
                tier = Math.max(tier, card.tier());
            }
        }
        return tier;
    }

    /** Share of the installed cards' output asked for. */
    public float getLoad() {
        return capacity == 0 ? 0 : Math.min(1, (float) output / capacity);
    }

    /** Model origin: foot of the controller, middle of the block. */
    @Override
    public Vec3 getModelTransform() {
        return new Vec3(0.5, 0, 0.5);
    }

    @Override
    public Collection<BlockPos> getHiddenBlocks() {
        Direction side = getFrontFacing().getClockWise();
        return Arrays.stream(new int[] { -1, 0, 1 }).boxed()
                .flatMap(i -> Arrays.stream(new int[] { 0, 1, 2 }).mapToObj(y -> getBlockPos().relative(side, i).below(y))).toList();
    }

    @Override
    public AABB getRenderBounds() {
        return new AABB(getBlockPos()).inflate(3);
    }
}

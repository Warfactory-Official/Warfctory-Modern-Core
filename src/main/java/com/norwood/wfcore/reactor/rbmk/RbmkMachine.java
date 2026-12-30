package com.norwood.wfcore.reactor.rbmk;

import net.minecraft.world.level.material.Fluids;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.api.machine.mui.MachineUIPanelBuilder;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.reactor.Meltdown;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.OpenCore;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.RodControls;
import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.reactor.ScramHost;
import com.norwood.wfcore.reactor.SteamGrade;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.sensor.client.MotorLoop;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** The RBMK: one controller over a core of any outline up to 15 by 15 columns, four blocks high. */
public class RbmkMachine extends ReactorMachine implements RodHost, ScramHost {

    public static final int HEIGHT = RbmkShape.HEIGHT;
    public static final int FLAG_STEAM = 2;

    private static final int LID_TICKS = 15;
    private static final int FUEL_PERIOD = 20, SYNC_PERIOD = 10, DESK_PERIOD = 5;

    private final RbmkPattern pattern = new RbmkPattern();
    private RbmkShape shape = RbmkShape.EXAMPLE;
    private final RbmkSim sim = new RbmkSim();
    private final RbmkSim.Params params = new RbmkSim.Params();
    private final Map<ReactorTuning.Fuel, RbmkSim.Fuel> specs = new HashMap<>();

    @SaveField
    private final NotifiableItemStackHandler rods;
    /** The rod each channel was last given; only that kind refills it. */
    @SaveField
    private final CustomItemStackHandler kinds = new CustomItemStackHandler(RbmkSim.SIZE);
    /** What the irradiation channels hold. */
    @SaveField
    private final CustomItemStackHandler targets = new CustomItemStackHandler(RbmkSim.SIZE);
    /** Flux each of them has taken, hundredths. */
    @SaveField
    private long[] savedDose = new long[RbmkSim.SIZE];
    @SaveField
    @SyncToClient
    private byte[] cells = RbmkShape.EXAMPLE.types.clone();
    /** {@link RbmkShape#side}, {@link RbmkShape#back}. */
    @SaveField
    @SyncToClient
    private int gridSide = RbmkShape.EXAMPLE.side, gridBack = RbmkShape.EXAMPLE.back;
    @SaveField
    @SyncToClient
    private byte[] groups = new byte[RbmkSim.SIZE];
    @SaveField
    private int[] savedHeat = new int[0];
    @SaveField
    private int[] savedLevel = new int[RbmkSim.SIZE];
    @SaveField
    private int[] savedTarget = new int[RbmkSim.GROUPS];
    @SaveField
    private int grade;
    @SyncToClient
    private byte[] shownHeat = new byte[RbmkSim.SIZE];
    @SyncToClient
    private byte[] shownLevel = new byte[RbmkSim.SIZE];
    @SyncToClient
    private byte[] shownFlux = new byte[RbmkSim.SIZE];
    @SyncToClient
    private byte[] shownFlags = new byte[RbmkSim.SIZE];
    /** Item ids. */
    @SyncToClient
    private int[] shownRods = new int[RbmkSim.SIZE];
    @SyncToClient
    private byte[] shownShares = new byte[RbmkSim.SIZE];
    @SyncToClient
    private int shownMax, shownPower;
    /** Lids a player left open. */
    @SaveField
    private byte[] lidsLeftOpen = new byte[RbmkSim.SIZE];
    /** Lids open or opening. */
    @SyncToClient
    private byte[] lidsOpening = new byte[RbmkSim.SIZE];
    /** Ticks each lid has swung, {@link #LID_TICKS} = open; ticks the crane keeps it open. */
    private final byte[] lidRun = new byte[RbmkSim.SIZE], lidRunBefore = new byte[RbmkSim.SIZE], lidHeld = new byte[RbmkSim.SIZE];

    private final GTRecipe[] irradiating = new GTRecipe[RbmkSim.SIZE];
    private boolean restored;
    private int age;
    private double boiledSinceSync, boiledShare;
    private boolean dry;

    @Nullable
    private RbmkForecast forecast, dryForecast;
    private int peak, dryPeak;
    private CompoundTag desk = new CompoundTag();
    private long deskAt = Long.MIN_VALUE / 2, aheadAt;
    private byte[] trend = new byte[0];
    private float button, buttonBefore;

    public RbmkMachine(BlockEntityCreationInfo info) {
        super(info, RbmkShape.EXAMPLE.slices(), RbmkShape.HIDDEN);
        rods = attachTrait(new NotifiableItemStackHandler(RbmkSim.SIZE, IO.NONE, IO.NONE));
    }

    NotifiableItemStackHandler getRods() {
        return rods;
    }

    /** World position of column {@code i} at {@code up}. */
    public BlockPos column(int i, int up) {
        return getBlockPos().relative(getFrontFacing().getClockWise(), gridSide + i % RbmkSim.WIDTH).above(up - 1)
                .relative(getFrontFacing().getOpposite(), gridBack + i / RbmkSim.WIDTH);
    }

    @Override
    public IBlockPattern getSubstructurePattern(String name) {
        return pattern;
    }

    @Override
    public void onLoad() {
        if (!isRemote() && cells.length != RbmkSim.SIZE) {
            regrid(9, -4, 1, -4, 1);
            if (new RbmkShape(cells, gridSide, gridBack).wide == 0) cells = RbmkShape.EXAMPLE.types.clone();
        }
        follow();
        super.onLoad();
    }

    private void follow() {
        if (cells.length != RbmkSim.SIZE || shape.is(cells, gridSide, gridBack)) return;
        shape = new RbmkShape(cells.clone(), gridSide, gridBack);
        reshape(shape.slices());
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        RbmkShape found = pattern.shape();
        if (isRemote() || !isFormed() || found == null) return;
        if (found.side != gridSide || found.back != gridBack) regrid(RbmkSim.WIDTH, gridSide, gridBack, found.side, found.back);
        shape = found;
        reshape(found.slices());
        cells = found.types.clone();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (cells[i] == RbmkSim.NONE && savedHeat.length > 0) savedHeat[i] = 0;
            if (cells[i] != RbmkSim.FUEL) {
                drop(rods.storage, i);
                lidsLeftOpen[i] = 0;
            }
            if (cells[i] != RbmkSim.IRRADIATION) dropTarget(i);
        }
        syncDataHolder.markClientSyncFieldDirty("cells");
        restored = false;
    }

    /** Moves everything kept per column from a grid {@code width} wide to the present size and a new first column. */
    private void regrid(int width, int side, int back, int newSide, int newBack) {
        int[] to = new int[width * width];
        for (int i = 0; i < to.length; i++) {
            int x = i % width + side - newSide, z = i / width + back - newBack;
            to[i] = x < 0 || z < 0 || x >= RbmkSim.WIDTH || z >= RbmkSim.WIDTH ? -1 : z * RbmkSim.WIDTH + x;
        }
        ItemStack[] seated = new ItemStack[to.length], burned = new ItemStack[to.length], held = new ItemStack[to.length];
        for (int i = 0; i < to.length; i++) {
            if (to[i] < 0) {
                drop(rods.storage, i);
                dropTarget(i);
            }
            seated[i] = rods.storage.getStackInSlot(i);
            burned[i] = kinds.getStackInSlot(i);
            rods.storage.setStackInSlot(i, ItemStack.EMPTY);
            kinds.setStackInSlot(i, ItemStack.EMPTY);
            held[i] = targets.getStackInSlot(i);
            targets.setStackInSlot(i, ItemStack.EMPTY);
        }
        long[] dose = new long[RbmkSim.SIZE];
        byte[] cells = new byte[RbmkSim.SIZE], groups = new byte[RbmkSim.SIZE], lids = new byte[RbmkSim.SIZE];
        int[] heat = new int[RbmkSim.SIZE], level = new int[RbmkSim.SIZE];
        for (int i = 0; i < to.length; i++) {
            if (to[i] < 0) continue;
            rods.storage.setStackInSlot(to[i], seated[i]);
            kinds.setStackInSlot(to[i], burned[i]);
            targets.setStackInSlot(to[i], held[i]);
            dose[to[i]] = savedDose[i];
            cells[to[i]] = this.cells[i];
            groups[to[i]] = this.groups[i];
            lids[to[i]] = lidsLeftOpen[i];
            level[to[i]] = savedLevel[i];
            if (savedHeat.length > 0) heat[to[i]] = savedHeat[i];
        }
        this.cells = cells;
        this.groups = groups;
        lidsLeftOpen = lids;
        savedLevel = level;
        savedDose = dose;
        if (savedHeat.length > 0) savedHeat = heat;
        gridSide = newSide;
        gridBack = newBack;
        for (String field : new String[] { "cells", "groups", "gridSide", "gridBack" }) syncDataHolder.markClientSyncFieldDirty(field);
        setChanged();
    }

    /** What sat in a channel that is gone falls out at the controller. */
    private void drop(CustomItemStackHandler from, int slot) {
        ItemStack left = from.getStackInSlot(slot);
        if (left.isEmpty()) return;
        from.setStackInSlot(slot, ItemStack.EMPTY);
        Block.popResource(getLevel(), getBlockPos().relative(getFrontFacing()), left);
    }

    private void dropTarget(int slot) {
        drop(targets, slot);
        savedDose[slot] = 0;
    }

    private void refreshTargets(ServerLevel level) {
        List<GTRecipe> recipes = null;
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            irradiating[i] = null;
            sim.irradiating[i] = false;
            if (cells[i] != RbmkSim.IRRADIATION) continue;
            if (recipes == null) recipes = Irradiation.all(level);
            ItemStack target = targets.getStackInSlot(i);
            if (target.isEmpty()) {
                for (GTRecipe recipe : recipes) {
                    target = Irradiation.take(recipe, hatches);
                    if (!target.isEmpty()) break;
                }
                targets.setStackInSlot(i, target);
                savedDose[i] = 0;
            }
            if (target.isEmpty()) continue;
            irradiating[i] = Irradiation.of(recipes, target);
            if (irradiating[i] == null) targets.setStackInSlot(i, hatches.give(target));
            else sim.irradiating[i] = dose(i) < 1;
        }
    }

    private void irradiate(ServerLevel level) {
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (irradiating[i] == null) continue;
            savedDose[i] += Math.round(sim.irradiated[i] * 100);
            if (dose(i) < 1) continue;
            sim.irradiating[i] = false;
            if (age % FUEL_PERIOD != 0 || !Irradiation.finish(irradiating[i], hatches, level.random)) continue;
            targets.setStackInSlot(i, ItemStack.EMPTY);
            irradiating[i] = null;
            savedDose[i] = 0;
        }
    }

    private double dose(int i) {
        return irradiating[i] == null ? 0 : Math.min(1, savedDose[i] / (100.0 * Math.max(1, Irradiation.flux(irradiating[i]))));
    }

    CustomItemStackHandler getTargets() {
        return targets;
    }

    private void restore() {
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            sim.type[i] = cells[i];
            sim.group[i] = groups[i];
            sim.level[i] = savedLevel[i] / 1000.0;
            sim.start[i] = sim.level[i];
            sim.heat[i] = savedHeat.length > 0 ? Math.max(RbmkSim.AMBIENT, savedHeat[i] / 100.0) : RbmkSim.AMBIENT;
            sim.unload(i);
        }
        if (savedHeat.length == 0) savedHeat = new int[RbmkSim.SIZE];
        restored = true;
        refreshFuel();
    }

    private void save() {
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            savedHeat[i] = (int) Math.round(sim.heat[i] * 100);
            savedLevel[i] = (int) Math.round(sim.level[i] * 1000);
        }
    }

    /** Writes wear back to the rods and burns out the spent ones. */
    private void refreshFuel() {
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            ItemStack stack = rods.storage.getStackInSlot(i);
            if (sim.fuel[i] != null && !stack.isEmpty()) {
                new ReactorFuelState(sim.burnup[i], sim.xenon[i], sim.core[i], sim.skin[i]).write(stack);
                rods.storage.setStackInSlot(i, stack);
            }
            if (!stack.isEmpty()) {
                ReactorFuelState state = ReactorFuelState.of(stack);
                ReactorTuning.Fuel row = RbmkContent.TUNING.fuel(stack);
                boolean spent = state.burnup() >= RbmkContent.SPENT_AT.get();
                if (spent && row != null && !row.spentStack().isEmpty()) {
                    stack = row.spentStack();
                    rods.storage.setStackInSlot(i, stack);
                    sim.unload(i);
                }
            }
            if (cells[i] != RbmkSim.FUEL) kinds.setStackInSlot(i, ItemStack.EMPTY);
            if (burns(stack) && cells[i] == RbmkSim.FUEL && !kinds.getStackInSlot(i).is(stack.getItem())) {
                kinds.setStackInSlot(i, stack.copy());
            }
            ReactorTuning.Fuel row = stack.isEmpty() ? null : RbmkContent.TUNING.fuel(stack);
            if (row == null || cells[i] != RbmkSim.FUEL) {
                sim.unload(i);
                continue;
            }
            RbmkSim.Fuel spec = specs.computeIfAbsent(row, key -> new RbmkSim.Fuel());
            RbmkContent.describe(row, spec);
            if (sim.fuel[i] == null) {
                ReactorFuelState state = ReactorFuelState.of(stack);
                sim.load(i, spec, state.burnup(), state.xenon(), state.coreHeat(), state.skinHeat());
            } else {
                sim.fuel[i] = spec;
            }
        }
    }

    @Override
    public List<Channel> rodChannels() {
        List<Channel> channels = new ArrayList<>();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (cells[i] == RbmkSim.FUEL) channels.add(new Channel(i, Vec3.atBottomCenterOf(column(i, HEIGHT))));
        }
        return channels;
    }

    @Override
    public int rodGrid() {
        return Math.max(shape.wide, shape.deep) | 1;
    }

    @Override
    public Vec3 rodCentre() {
        return Vec3.atBottomCenterOf(column(middle(), HEIGHT));
    }

    private int middle() {
        return shape.deep / 2 * RbmkSim.WIDTH + shape.wide / 2;
    }

    @Override
    public double rodPitch() {
        return 1;
    }

    @Override
    public ItemStack rodIn(int slot) {
        return rods.storage.getStackInSlot(slot);
    }

    @Override
    public byte rodShare(int slot) {
        ItemStack rod = rodIn(slot);
        double burnup = sim.fuel[slot] != null ? sim.burnup[slot] : ReactorFuelState.of(rod).burnup();
        return rod.isEmpty() ? NO_ROD : burns(rod) ? (byte) Math.round((1 - Math.clamp(burnup, 0, 1)) * FULL) : SPENT;
    }

    @Override
    public boolean burns(ItemStack rod) {
        return !rod.isEmpty() && RbmkContent.TUNING.fuel(rod) != null;
    }

    @Override
    public Item wanted(int slot) {
        return kinds.getStackInSlot(slot).getItem();
    }

    @Override
    public ItemStack pullRod(int slot) {
        ItemStack rod = rodIn(slot).copy();
        if (sim.fuel[slot] != null && !rod.isEmpty()) {
            new ReactorFuelState(sim.burnup[slot], sim.xenon[slot], sim.core[slot], sim.skin[slot]).write(rod);
        }
        rods.storage.setStackInSlot(slot, ItemStack.EMPTY);
        sim.unload(slot);
        if (burns(rod)) kinds.setStackInSlot(slot, ItemStack.EMPTY);
        return rod;
    }

    @Override
    public void seatRod(int slot, ItemStack rod) {
        rods.storage.setStackInSlot(slot, rod);
        sim.unload(slot);
    }

    @Override
    public boolean coversRods() {
        return true;
    }

    @Override
    public boolean uncoverRods(int slot) {
        if (slot < 0) return true;
        lidHeld[slot] = UNCOVERED;
        return rodsOpen(slot);
    }

    @Override
    public boolean rodsOpen(int slot) {
        return lidRun[slot] == LID_TICKS;
    }

    @Override
    public boolean hasLids() {
        return true;
    }

    @Override
    public boolean lidOpening(int slot) {
        return lidsOpening[slot] != 0;
    }

    @Override
    public void turnLid(int slot) {
        lidsLeftOpen[slot] = (byte) (lidOpening(slot) ? 0 : 1);
        lidHeld[slot] = 0;
        setChanged();
    }

    /** How far the lid of column {@code i} is open, 0 to 1. */
    public float getLid(int i, float partialTick) {
        return Mth.lerp(partialTick, lidRunBefore[i], lidRun[i]) / LID_TICKS;
    }

    private void runLids(ServerLevel level) {
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (cells[i] != RbmkSim.FUEL) {
                lidRun[i] = lidsOpening[i] = 0;
                continue;
            }
            boolean open = lidsLeftOpen[i] != 0 || lidHeld[i] > 0;
            if (lidHeld[i] > 0) lidHeld[i]--;
            if (open != lidOpening(i)) {
                lidsOpening[i] = (byte) (open ? 1 : 0);
                syncDataHolder.markClientSyncFieldDirty("lidsOpening");
                level.playSound(null, column(i, HEIGHT), open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.8F, 0.6F);
            }
            swing(i);
        }
    }

    private List<OpenCore.Opening> openings() {
        List<OpenCore.Opening> open = new ArrayList<>();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (lidRun[i] == 0 || sim.flux[i] <= 0) continue;
            open.add(new OpenCore.Opening(Vec3.atBottomCenterOf(column(i, HEIGHT)), sim.flux[i] * RbmkContent.OPEN_DOSE.get() * lidRun[i] / LID_TICKS));
        }
        return open;
    }

    private void swing(int i) {
        lidRun[i] = (byte) Math.clamp(lidRun[i] + (lidOpening(i) ? 1 : -1), 0, LID_TICKS);
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (!restored) restore();
        if (++age % FUEL_PERIOD == 0) {
            refreshFuel();
            refreshTargets(level);
        }
        runLids(level);
        RbmkContent.describe(params);
        params.cooling = coolingFactor();
        for (int g = 0; g < RbmkSim.GROUPS; g++) sim.groupTarget[g] = savedTarget[g] / 1000.0;
        sim.tick(params, !isWorkingEnabled());
        irradiate(level);
        if (level.getGameTime() % OpenCore.PERIOD == 0) OpenCore.radiate(level, openings());

        double point = RbmkContent.boilPoint(grade);
        double degrees = sim.boilable(point);
        boiledShare = 0;
        double missing = 0;
        if (degrees > 0) {
            double perDegree = RbmkContent.EU_PER_DEGREE.get() / RbmkContent.HEAT_PACE.get();
            double asked = degrees * perDegree * coolingFactor();
            double used = boil(SteamGrade.values()[grade], asked);
            if (starved()) missing = 1 - Math.min(1, used / asked);
            boiledShare = used / (degrees * perDegree);
            if (used > 0) sim.boiled(point, boiledShare);
            boiledSinceSync += used;
        }

        dry = missing > 0.5;
        double step = 1 / Math.max(1, RbmkContent.VOID_TICKS.get());
        sim.voids += Math.max(-step, Math.min(step, missing - sim.voids));

        double max = sim.hottest();
        if (max > RbmkContent.MAX_HEAT.get()) {
            lose(level);
            return;
        }
        save();
        boolean warn = max > RbmkContent.WARNING.get();
        if (warn && age % FUEL_PERIOD == 0) warn(level, max);
        if (age % SYNC_PERIOD == 0) sendReadout(max);
        markAsChanged();
    }

    private boolean starved() {
        return hatches.available(GTMaterials.DistilledWater.getFluid()) + hatches.available(Fluids.WATER) == 0 ||
                hatches.space(SteamGrade.values()[grade].fluid(), 1) == 0;
    }

    double voids() {
        return sim.voids;
    }

    private void warn(ServerLevel level, double max) {
        double from = RbmkContent.WARNING.get();
        float share = (float) Math.min(1, (max - from) / Math.max(1, RbmkContent.MAX_HEAT.get() - from));
        BlockPos top = column(middle(), HEIGHT);
        alarm(level, top);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, top.getX() + 0.5, top.getY() + 0.5, top.getZ() + 0.5,
                (int) (10 + 60 * share), 3, 0.2, 3, 0.02);
    }

    private void sendReadout(double max) {
        boolean heat = false, level = false, flux = false, flags = false;
        double point = RbmkContent.boilPoint(grade);
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            byte h = (byte) Math.min(255, sim.heat[i] / 10);
            heat |= h != shownHeat[i];
            shownHeat[i] = h;
            byte l = (byte) Math.round((cells[i] == RbmkSim.IRRADIATION ? dose(i) : sim.level[i]) * 100);
            level |= l != shownLevel[i];
            shownLevel[i] = l;
            byte f = (byte) Math.min(255, Math.ceil(sim.flux[i] + sim.irradiated[i]));
            flux |= f != shownFlux[i];
            shownFlux[i] = f;
            int bits = 0;
            if (cells[i] == RbmkSim.STEAM && sim.heat[i] > point) bits |= FLAG_STEAM;
            flags |= bits != shownFlags[i];
            shownFlags[i] = (byte) bits;
        }
        if (heat) syncDataHolder.markClientSyncFieldDirty("shownHeat");
        if (level) syncDataHolder.markClientSyncFieldDirty("shownLevel");
        if (flux) syncDataHolder.markClientSyncFieldDirty("shownFlux");
        if (flags) syncDataHolder.markClientSyncFieldDirty("shownFlags");
        showRods();
        int power = (int) (boiledSinceSync / SYNC_PERIOD);
        boiledSinceSync = 0;
        if (shownMax != (int) max) {
            shownMax = (int) max;
            syncDataHolder.markClientSyncFieldDirty("shownMax");
        }
        if (shownPower != power) {
            shownPower = power;
            syncDataHolder.markClientSyncFieldDirty("shownPower");
        }
    }

    @Override
    public void showRods() {
        boolean seated = false, worn = false;
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            int rod = rodKind(i);
            byte share = rodShare(i);
            seated |= rod != shownRods[i];
            worn |= share != shownShares[i];
            shownRods[i] = rod;
            shownShares[i] = share;
        }
        if (seated) syncDataHolder.markClientSyncFieldDirty("shownRods");
        if (worn) syncDataHolder.markClientSyncFieldDirty("shownShares");
    }

    @Override
    protected boolean scrams() {
        return true;
    }

    @Override
    protected boolean inDanger() {
        double limit = RbmkContent.WARNING.get() * 100;
        for (int column : savedHeat) {
            if (column > limit) return true;
        }
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {
        List<BlockPos> corium = new ArrayList<>();
        List<BlockPos> thrown = new ArrayList<>();
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (cells[i] == RbmkSim.NONE) continue;
            if (cells[i] == RbmkSim.FUEL) {
                corium.add(column(i, 0));
                corium.add(column(i, 1));
            }
            if (level.random.nextInt(3) == 0 && !level.getBlockState(column(i, HEIGHT - 1)).isAir()) {
                thrown.add(column(i, HEIGHT - 1));
            }
            rods.storage.setStackInSlot(i, ItemStack.EMPTY);
            targets.setStackInSlot(i, ItemStack.EMPTY);
        }
        List<Block> debris = new ArrayList<>();
        for (BlockPos pos : thrown) {
            debris.add(level.getBlockState(pos).getBlock());
        }
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if (cells[i] == RbmkSim.NONE) continue;
            for (int up = 2; up < HEIGHT; up++) {
                level.setBlockAndUpdate(column(i, up), Blocks.AIR.defaultBlockState());
            }
        }
        BlockPos center = column(middle(), 2);
        Meltdown.run(level, center, corium, (float) RbmkContent.BLAST_POWER.get(), RbmkContent.BLAST_RADIATION.get());
        for (int i = 0; i < thrown.size(); i++) {
            FallingBlockEntity flying = FallingBlockEntity.fall(level, thrown.get(i).above(3),
                    debris.get(i).defaultBlockState());
            flying.setDeltaMovement(level.random.nextGaussian() * 0.3, 0.8 + level.random.nextDouble(),
                    level.random.nextGaussian() * 0.3);
            flying.hurtMarked = true;
        }
    }

    @Override
    protected boolean isReacting() {
        return sim.totalFlux() > 0;
    }

    @Override
    public BlockPos scramBlock() {
        return getBlockPos().above();
    }

    @Override
    public Vec3 scramButton() {
        return Vec3.atCenterOf(scramBlock()).relative(getFrontFacing(), 0.62);
    }

    /** How far AZ-5 is in, 0 to 1. */
    public float getButton(float partialTick) {
        return Mth.lerp(partialTick, buttonBefore, button);
    }

    @Override
    public void hitScram() {
        setWorkingEnabled(!isWorkingEnabled());
        getLevel().playSound(null, scramBlock(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, isWorkingEnabled() ? 1.2F : 0.6F);
    }

    public void cycleGrade() {
        grade = (grade + 1) % SteamGrade.values().length;
    }

    /** Moves the withdrawal target of rod group {@code g} by {@code delta}. */
    public void moveGroup(int g, double delta) {
        savedTarget[g] = Math.clamp(savedTarget[g] + Math.round(delta * 1000), 0, 1000);
    }

    /** Puts the control rod of column {@code i} into the next colour group. */
    public void cycleGroup(int i) {
        if (cells[i] != RbmkSim.CONTROL) return;
        groups[i] = (byte) ((groups[i] + 1) % RbmkSim.GROUPS);
        sim.group[i] = groups[i];
        syncDataHolder.markClientSyncFieldDirty("groups");
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        follow();
        super.clientTick();
        if (isFormed()) {
            RodControls.keep(this);
            ScramControls.keep(this);
        }
        System.arraycopy(lidRun, 0, lidRunBefore, 0, RbmkSim.SIZE);
        for (int i = 0; i < RbmkSim.SIZE; i++) swing(i);
        buttonBefore = button;
        button = Mth.approach(button, isWorkingEnabled() ? 0 : 1, 0.34F);
        if (getLevel().getGameTime() % 20 == 0) {
            trend = trend.length < ScreenPages.TREND ? Arrays.copyOf(trend, trend.length + 1) : Arrays.copyOfRange(trend, 1, ScreenPages.TREND + 1);
            trend[trend.length - 1] = (byte) Math.round(Mth.clamp(shownMax / RbmkContent.MAX_HEAT.get(), 0, 1) * Byte.MAX_VALUE);
        }
        MotorLoop.keep(this, WFSounds.RBMK_RUN.get(), column(middle(), 2), 2,
                () -> shownPower <= 0 ? 0 : 0.5 + 0.5 * Math.min(1, shownMax / RbmkContent.WARNING.get()));
        if (!isFormed() || getOffsetTimer() % 4 != 0) return;
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            if ((shownFlags[i] & FLAG_STEAM) == 0 || getLevel().random.nextInt(6) != 0) continue;
            BlockPos top = column(i, HEIGHT);
            getLevel().addParticle(ParticleTypes.CLOUD, top.getX() + 0.5, top.getY() + 0.2, top.getZ() + 0.5, 0,
                    0.12, 0);
        }
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public MachineUIPanelBuilder getPanelBuilder(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        return MachineUIPanelBuilder.panelBuilder(this).attachInventory(false);
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(RbmkDesk.WIDTH, RbmkDesk.HEIGHT).margin(4, 2)
                .child(RbmkDesk.build(this, syncManager).setEnabledIf(desk -> isFormed()))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).setEnabledIf(box -> !isFormed())));
    }

    /** Data of the desk, renewed on the server while somebody has it open or on a screen. */
    public CompoundTag desk() {
        if (isRemote() || !restored) return desk;
        long now = getLevel().getGameTime();
        if (now != aheadAt) {
            if (forecast == null || now - aheadAt > SYNC_PERIOD) {
                forecast = new RbmkForecast(false);
                dryForecast = new RbmkForecast(true);
            }
            aheadAt = now;
            double voidStep = 1 / Math.max(1, RbmkContent.VOID_TICKS.get());
            peak = forecast.step(sim, params, RbmkContent.boilPoint(grade), boiledShare, voidStep);
            dryPeak = dryForecast.step(sim, params, 0, 0, voidStep);
        }
        if (now - deskAt >= DESK_PERIOD) {
            deskAt = now;
            desk = readings();
        }
        return desk;
    }

    private CompoundTag readings() {
        CompoundTag data = new CompoundTag();
        byte[] poison = new byte[RbmkSim.SIZE], targets = new byte[RbmkSim.GROUPS];
        int loaded = 0;
        double xenon = 0;
        boolean spent = false;
        for (int i = 0; i < RbmkSim.SIZE; i++) {
            spent |= rodShare(i) == SPENT;
            if (sim.fuel[i] == null) continue;
            loaded++;
            xenon += sim.xenon[i];
            poison[i] = (byte) Math.round(sim.xenon[i] * 100);
        }
        for (int g = 0; g < RbmkSim.GROUPS; g++) targets[g] = (byte) (savedTarget[g] / 10);
        double max = sim.hottest(), flux = sim.totalFlux();
        data.putBoolean("on", isWorkingEnabled());
        data.putInt("heat", (int) max);
        data.putInt("flux", (int) flux);
        data.putInt("power", shownPower);
        data.putInt("xenon", loaded == 0 ? 0 : (int) Math.round(100 * xenon / loaded));
        data.putInt("peak", peak);
        boolean loose = isWorkingEnabled() && dryPeak > RbmkContent.MAX_HEAT.get();
        data.putBoolean("loose", loose);
        data.putInt("warn", RbmkContent.WARNING.asInt());
        data.putInt("limit", RbmkContent.MAX_HEAT.asInt());
        data.putInt("grade", grade);
        data.putBoolean("spent", spent);
        data.putBoolean("dry", dry);
        data.putByteArray("poison", poison);
        data.putByteArray("targets", targets);
        data.putString("state", max > RbmkContent.WARNING.get() ? "danger" : !isWorkingEnabled() ? "scrammed" : dry ? "dry" :
                loaded == 0 ? "unfuelled" : flux < 1 ? "idle" : loose ? "loose" : "running");
        return data;
    }

    /** Heat of the last minute as this client saw it. */
    public byte[] trend() {
        return trend;
    }

    public int columnType(int i) {
        return cells[i];
    }

    public int group(int i) {
        return groups[i];
    }

    /** °C, in steps of 10. */
    public int heat(int i) {
        return (shownHeat[i] & 255) * 10;
    }

    /** Rod withdrawal, or how far an irradiation channel is, 0 to 1. */
    public float level(int i) {
        return shownLevel[i] / 100F;
    }

    public int flux(int i) {
        return shownFlux[i] & 255;
    }

    public int flags(int i) {
        return shownFlags[i];
    }

    @Override
    public Item shownRod(int i) {
        return Item.byId(shownRods[i]);
    }

    @Override
    public byte shownShare(int i) {
        return shownShares[i];
    }

    public RbmkShape shape() {
        return shape;
    }
}

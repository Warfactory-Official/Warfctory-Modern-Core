package com.norwood.wfcore.reactor.pwr;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.reactor.Meltdown;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.reactor.ScramHost;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Pressurised water reactor: a box of any size within limits around a core the player lays out. */
public class PwrMachine extends ReactorMachine implements ScramHost {

    private static final int FUEL_SLOTS = PwrShape.MOST_INSIDE * PwrShape.MOST_INSIDE * PwrShape.MOST_INSIDE;
    private static final int PERIOD = 10;
    /** Mouth of the relief valve above the roof's upper side. */
    private static final int VALVE = 3;

    /**
     * Indices of {@link #readout}. CORE, HULL, WARN, LEFT in thousandths of the limit, ROD, TARGET and COVERAGE in percent,
     * STEAM and HEAT in EU/t, {@code MELTS_IN} seconds at the present rise, -1 = not rising. {@code BURNING}: item id, 0 = none.
     */
    public static final int STATUS = 0, CORE = 1, HULL = 2, WARN = 3, FLUX = 4, HEAT = 5, STEAM = 6, ROD = 7, TARGET = 8, LOADED = 9,
            RODS = 10, COVERAGE = 11, STARVED = 12, BURNING = 13, LEFT = 14, MELTS_IN = 15, OPEN = 16, CONTROLLED = 17, EXCHANGERS = 18,
            CHANNELS = 19, SINKS = 20, VENTING = 21, COOLANT = 22, FILL = 23, LOOP = 24;
    private static final int READOUTS = 25;
    /** {@code readout(LOOP)}. {@code COOLANT}: fluid id, 0 = none. {@code FILL} in thousandths. */
    public static final int LOOP_WATER = 0, LOOP_CLOSED = 1, LOOP_DRAINING = 2;
    /** Below this share of its charge a closed loop warns. */
    public static final int LOW_FILL = 900;
    private static final double VENT_SHOWS = 0.05;

    public enum Status {
        NO_FUEL_CHANNEL,
        NO_SOURCE,
        NO_CONTROL,
        NO_FUEL,
        IDLE,
        RUNNING,
        SCRAMMED
    }

    @SaveField
    private final NotifiableItemStackHandler fuel;
    @SaveField
    private double coreHeat;
    @SaveField
    private double hullHeat;
    @SaveField
    private double flux;
    @SaveField
    private double rodLevel = 100;
    @SaveField
    private int rodTarget = 100;
    @SaveField
    private double burnupPending;
    /** Cold fluid of the closed loop, empty = water. */
    @SaveField
    private String coolant = "";
    // TODO lost when the controller is broken: drain to the output hatches first
    /** mB of {@link #coolant} in the vessel. */
    @SaveField
    private int charge;
    @SaveField
    private boolean draining;
    @SaveField
    private double coolantCarry;
    @SyncToClient
    private int[] readout = new int[READOUTS];
    @SyncToClient
    private byte[] controlColumns = new byte[0];
    /** Wide, tall, deep, side of {@link PwrShape}. */
    @SaveField
    @SyncToClient
    private int[] size = { PwrShape.EXAMPLE.wide(), PwrShape.EXAMPLE.tall(), PwrShape.EXAMPLE.deep(), PwrShape.EXAMPLE.side() };

    private final PwrPattern pattern = new PwrPattern();
    private PwrShape shape = PwrShape.EXAMPLE;

    private final int[] next = new int[READOUTS];
    private double heatPerTick;
    private double steamEuPerTick;
    private boolean starved;
    private int loaded;
    /** Share of the charge held before this tick's cooling, 0 to 1. */
    private double coolantFill;
    private double coreCapacity = 1, hullCapacity = 1, coolingScale = 1;
    /** Slot of the rod in use, -1 = none. */
    private int burning = -1;
    private boolean spentInside;
    private double lastDanger;
    private float button, buttonBefore;
    private PwrSim.Layout layout = PwrSim.Layout.NONE;
    private double coverage = 1;
    private int age;

    public PwrMachine(BlockEntityCreationInfo info) {
        super(info, PwrShape.EXAMPLE.slices(), PwrShape.HIDDEN);
        fuel = attachTrait(new NotifiableItemStackHandler(FUEL_SLOTS, IO.NONE, IO.NONE));
    }

    @Override
    public IBlockPattern getSubstructurePattern(String name) {
        return pattern;
    }

    @Override
    public void onLoad() {
        follow();
        super.onLoad();
    }

    void follow() {
        PwrShape now = new PwrShape(size[0], size[1], size[2], size[3]);
        if (now.equals(shape)) return;
        shape = now;
        reshape(now.slices());
    }

    public PwrShape shape() {
        return shape;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        PwrShape found = pattern.shape();
        if (isRemote() || found == null) return;
        size = new int[] { found.wide(), found.tall(), found.deep(), found.side() };
        syncDataHolder.markClientSyncFieldDirty("size");
        follow();
        PwrSim.Cell[][][] grid = new PwrSim.Cell[found.insideWide()][found.insideTall()][found.insideDeep()];
        for (int x = 0; x < found.insideWide(); x++) {
            for (int y = 0; y < found.insideTall(); y++) {
                for (int z = 0; z < found.insideDeep(); z++) {
                    grid[x][y][z] = kind(getLevel().getBlockState(cell(x + 1, y + 1, z + 1)));
                }
            }
        }
        layout = PwrSim.analyse(grid, PwrContent.MAX_SINKS.asInt());
        controlColumns = layout.controlColumns();
        coverage = PwrSim.coverage(layout, PwrContent.FUEL_PER_CONTROL.get());
        measure();
        syncDataHolder.markClientSyncFieldDirty("controlColumns");
        countFuel();
    }

    private static PwrSim.Cell kind(BlockState state) {
        if (state.is(PwrContent.FUEL_CHANNEL.get())) return PwrSim.Cell.FUEL;
        if (state.is(PwrContent.CONTROL_CHANNEL.get())) return PwrSim.Cell.CONTROL;
        if (state.is(PwrContent.COOLANT_CHANNEL.get())) return PwrSim.Cell.CHANNEL;
        if (state.is(PwrContent.HEAT_EXCHANGER.get())) return PwrSim.Cell.HEATEX;
        if (state.is(PwrContent.HEAT_SINK.get())) return PwrSim.Cell.HEATSINK;
        if (state.is(PwrContent.NEUTRON_SOURCE.get())) return PwrSim.Cell.SOURCE;
        if (state.is(PwrContent.REFLECTOR.get())) return PwrSim.Cell.REFLECTOR;
        return PwrSim.Cell.EMPTY;
    }

    private void measure() {
        double scale = PwrSim.scale(layout, PwrContent.CAPACITY_EXPONENT.get());
        coreCapacity = PwrSim.coreCapacity(layout, PwrContent.CORE_CAPACITY.get(), PwrContent.SINK_CAPACITY.get(), scale);
        hullCapacity = PwrContent.HULL_CAPACITY.get() * scale;
        coolingScale = PwrSim.scale(layout, PwrContent.COOLING_EXPONENT.get());
    }

    double coreCapacity() {
        return coreCapacity;
    }

    double hullCapacity() {
        return hullCapacity;
    }

    PwrSim.Layout layout() {
        return layout;
    }

    private Fluid coolantFluid() {
        return BuiltInRegistries.FLUID.get(ResourceLocation.parse(coolant));
    }

    /** Takes what the input hatches hold once the vessel is empty, and tops the charge up. */
    private void pumpCoolant() {
        if (charge <= 0 && !draining) {
            coolant = "";
            if (hatches.available(Fluids.WATER) == 0 && hatches.available(GTMaterials.DistilledWater.getFluid()) == 0) {
                for (ReactorTuning.FluidFuel found : PwrCoolant.TUNING.fluidFuels()) {
                    if (hatches.available(found.fluid()) == 0) continue;
                    coolant = BuiltInRegistries.FLUID.getKey(found.fluid()).toString();
                    break;
                }
            }
        }
        if (coolant.isEmpty()) return;
        if (draining) {
            charge -= hatches.fill(coolantFluid(), charge);
            return;
        }
        ReactorTuning.Fuel row = PwrCoolant.of(coolantFluid());
        if (row != null) charge += hatches.drain(coolantFluid(), capacity(row) - charge);
    }

    private int capacity(ReactorTuning.Fuel row) {
        return (int) (row.get(PwrCoolant.FILL) * layout.volume());
    }

    /** Sends hot coolant out with {@code heat}; returns the heat it took. */
    private double carry(ReactorTuning.Fuel row, double heat) {
        double each = row.get(PwrCoolant.HEAT_PER_MB), want = heat / each + coolantCarry, before = coolantCarry;
        Fluid hot = PwrCoolant.hot(row);
        int moved = hatches.fill(hot, (int) Math.min(want, charge));
        charge -= moved;
        coolantCarry = Math.min(want - moved, 1);
        return Math.max(0, Math.min(heat, (moved + coolantCarry - before) * each));
    }

    /** Whether the drain is open. It closes when the reactor starts. */
    public boolean draining() {
        return draining;
    }

    /** Only while scrammed: the charge goes to the output hatches, cold. */
    public void toggleDrain() {
        if (isWorkingEnabled()) return;
        draining = !draining;
        if (isFormed()) sendReadout();
    }

    @Override
    public void setWorkingEnabled(boolean enabled) {
        if (enabled) draining = false;
        super.setWorkingEnabled(enabled);
    }

    /** mB of closed loop coolant in the vessel. */
    public int charge() {
        return charge;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        age++;
        if (age % PERIOD == 0 && layout.runnable() && isWorkingEnabled()) refuel();

        int target = isWorkingEnabled() ? rodTarget : 100;
        rodLevel = Mth.approach((float) rodLevel, target, (float) PwrContent.ROD_SPEED.get());

        pumpCoolant();
        boolean closed = !coolant.isEmpty();
        ReactorTuning.Fuel cold = closed ? PwrCoolant.of(coolantFluid()) : null;
        double fill = cold == null ? 0 : Math.min(1, (double) charge / capacity(cold));
        coolantFill = fill;
        double moderation = cold == null ? 1 : 1 + (cold.get(PwrCoolant.MODERATION) - 1) * fill;
        double coolantCooling = !closed ? 1 : cold == null ? 0 : cold.get(PwrCoolant.COOLING) * fill;

        double nextFlux = 0, heat = 0;
        if (layout.runnable()) {
            nextFlux = layout.sources() * PwrContent.SOURCE_FLUX.get();
            int slot = burning;
            if (slot >= 0) {
                ItemStack rod = fuel.storage.getStackInSlot(slot);
                ReactorTuning.Fuel row = PwrContent.TUNING.fuel(rod);
                double output = PwrSim.fuelCurve(row.get(PwrContent.FUNCTION) < 0.5 ? 0 : 1,
                        row.get(PwrContent.REACTIVITY), row.get(PwrContent.FLUX_DIVISOR), flux / layout.rods()) *
                        Math.min(loaded, layout.rods()) * PwrSim.reactivity(layout, rodLevel / 100, coverage) * moderation;
                heat = output * row.get(PwrContent.HEAT) * PwrContent.EU_PER_HEAT.get();
                coreHeat += heat;
                nextFlux += output;
                burnupPending += output / row.get(PwrContent.YIELD);
                if (age % (PERIOD * 2) == 0 || ReactorFuelState.of(rod).burnup() + burnupPending >= 1) burn(slot, row);
            }
        }
        flux = nextFlux;
        heatPerTick = heat;

        double average = (coreHeat + hullHeat) / 2;
        double approach = PwrSim.exchange(layout) * PwrContent.EXCHANGE_SPEED.get();
        coreHeat -= (coreHeat - average) * approach;
        hullHeat -= (hullHeat - average) * approach;

        double cooling = hullHeat *
                PwrSim.coolingShare(layout, PwrContent.CHANNEL_COOLING.get(), coolingFactor() * coolantCooling, coolingScale);
        if (cold != null) cooling = Math.min(cooling, cold.get(PwrCoolant.MOST_HEAT));
        double boiled = cooling <= 0 ? 0 : cold == null ? boil(SteamGrade.SUPERHEATED, cooling) : carry(cold, cooling);
        hullHeat -= boiled;
        steamEuPerTick = boiled;
        double least = cold == null ? SteamGrade.SUPERHEATED.euPerMb : cold.get(PwrCoolant.HEAT_PER_MB);
        starved = cooling >= least && boiled < cooling * 0.9 || closed && heat > 0 && fill < 0.5;
        if (!isWorkingEnabled()) hullHeat *= 1 - PwrContent.SCRAM_VENT.get();

        double keep = 1 - PwrContent.HEAT_LOSS.get();
        coreHeat *= keep;
        hullHeat *= keep;

        measure();
        double danger = dangerFraction();
        if (danger > 1) {
            lose(level);
            return;
        }
        if (danger > PwrContent.WARNING_AT.get() && age % PERIOD == 0) alarm(level, danger);
        if (age % PERIOD == 0) sendReadout();
        if (readout[VENTING] > 0) voices.play(level, BlockPos.containing(valve()), WFSounds.STEAM_RELEASE.get(), 100, 2);
    }

    private void refuel() {
        if (spentInside) giveSpent();
        int wanted = layout.rods() - loaded;
        for (int slot = 0; slot < FUEL_SLOTS && wanted > 0; slot++) {
            if (!fuel.storage.getStackInSlot(slot).isEmpty()) continue;
            ItemStack type = burning < 0 ? ItemStack.EMPTY : fuel.storage.getStackInSlot(burning);
            ItemStack taken = hatches.take(stack -> PwrContent.TUNING.fuel(stack) != null &&
                    (type.isEmpty() || stack.is(type.getItem())));
            if (taken.isEmpty()) return;
            fuel.storage.setStackInSlot(slot, taken);
            loaded++;
            wanted--;
            burning = Math.max(burning, slot);
        }
    }

    private void giveSpent() {
        spentInside = false;
        for (int slot = 0; slot < FUEL_SLOTS; slot++) {
            ItemStack stack = fuel.storage.getStackInSlot(slot);
            if (!stack.isEmpty() && PwrContent.TUNING.fuel(stack) == null) {
                ItemStack left = hatches.give(stack);
                fuel.storage.setStackInSlot(slot, left);
                spentInside |= !left.isEmpty();
            }
        }
    }

    private void countFuel() {
        loaded = 0;
        burning = -1;
        for (int slot = 0; slot < FUEL_SLOTS; slot++) {
            ItemStack stack = fuel.storage.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (PwrContent.TUNING.fuel(stack) == null) {
                spentInside = true;
                continue;
            }
            loaded++;
            burning = slot;
        }
    }

    private void burn(int slot, ReactorTuning.Fuel row) {
        ItemStack rod = fuel.storage.getStackInSlot(slot).copy();
        ReactorFuelState state = ReactorFuelState.of(rod);
        double burnup = state.burnup() + burnupPending;
        burnupPending = 0;
        if (burnup >= 1) {
            fuel.storage.setStackInSlot(slot, hatches.give(row.spentStack()));
            countFuel();
        } else {
            new ReactorFuelState(burnup, state.xenon(), state.coreHeat(), state.skinHeat()).write(rod);
            fuel.storage.setStackInSlot(slot, rod);
        }
    }

    /** Sends every loaded rod to the output buses; those that do not fit stay. */
    public void eject() {
        for (int slot = 0; slot < FUEL_SLOTS; slot++) {
            ItemStack stack = fuel.storage.getStackInSlot(slot);
            if (!stack.isEmpty()) fuel.storage.setStackInSlot(slot, hatches.give(stack));
        }
        burnupPending = 0;
        countFuel();
    }

    private void alarm(ServerLevel level, double danger) {
        BlockPos at = middle(shape.tall() - 1);
        alarm(level, at);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5,
                (int) (20 * danger), shape.wide() / 3.0, 0.2, shape.deep() / 3.5, 0.02);
    }

    @Override
    protected boolean scrams() {
        return true;
    }

    @Override
    protected boolean inDanger() {
        return dangerFraction() > PwrContent.WARNING_AT.get();
    }

    @Override
    protected void melt(ServerLevel level) {
        List<BlockPos> core = cells("I");
        core.removeIf(pos -> !level.getBlockState(pos).is(PwrContent.FUEL_CHANNEL.get()));
        BlockPos center = middle(shape.tall() / 2);
        for (int slot = 0; slot < FUEL_SLOTS; slot++) {
            fuel.storage.setStackInSlot(slot, ItemStack.EMPTY);
        }
        float blast = (float) PwrContent.BLAST.get();
        double release = PwrContent.RELEASE.get();
        ReactorTuning.Fuel row = charge > 0 ? PwrCoolant.of(coolantFluid()) : null;
        int reach = 0;
        if (row != null) {
            blast *= (float) row.get(PwrCoolant.BLAST);
            if (wet(level)) blast *= (float) row.get(PwrCoolant.WET_BLAST);
            reach = (int) row.get(PwrCoolant.FIRE);
        }
        charge = 0;
        Meltdown.run(level, center, core, blast, release);
        if (reach > 0) burnAround(level, center, reach + Math.max(shape.wide(), shape.deep()) / 2);
    }

    /** Water against the vessel, or two blocks off it. */
    private boolean wet(ServerLevel level) {
        AABB near = structureBounds().inflate(2);
        return BlockPos.betweenClosedStream(near.contract(1, 1, 1)).anyMatch(pos -> level.getFluidState(pos).is(FluidTags.WATER));
    }

    private static void burnAround(ServerLevel level, BlockPos center, int reach) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -reach, -reach), center.offset(reach, reach, reach))) {
            if (level.random.nextBoolean() && BaseFireBlock.canBePlacedAt(level, pos, Direction.NORTH)) {
                level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
            }
        }
    }

    private BlockPos middle(int up) {
        return cell((shape.wide() - 1) / 2, up, (shape.deep() - 1) / 2);
    }

    private Vec3 valve() {
        int back = shape.deep() - 1, up = shape.tall() + VALVE;
        return cell((shape.wide() - 1) / 2, up, back).getBottomCenter().add(cell(shape.wide() / 2, up, back).getBottomCenter()).scale(0.5);
    }

    private void sendReadout() {
        Status now = !isWorkingEnabled() ? Status.SCRAMMED :
                layout.rods() == 0 ? Status.NO_FUEL_CHANNEL :
                        layout.sources() == 0 ? Status.NO_SOURCE :
                                layout.controls() == 0 ? Status.NO_CONTROL :
                                        loaded == 0 ? Status.NO_FUEL :
                                                heatPerTick > 0 ? Status.RUNNING : Status.IDLE;
        ItemStack rod = burning < 0 ? ItemStack.EMPTY : fuel.storage.getStackInSlot(burning);
        double danger = dangerFraction(), rise = (danger - lastDanger) / PERIOD;
        lastDanger = danger;
        next[STATUS] = now.ordinal();
        next[CORE] = (int) (1000 * coreHeat / coreCapacity);
        next[HULL] = (int) (1000 * hullHeat / hullCapacity);
        next[WARN] = (int) Math.round(1000 * PwrContent.WARNING_AT.get());
        next[FLUX] = (int) Math.round(flux);
        next[HEAT] = (int) Math.round(heatPerTick);
        next[STEAM] = (int) Math.round(steamEuPerTick);
        next[ROD] = (int) Math.round(rodLevel);
        next[TARGET] = rodTarget;
        next[LOADED] = loaded;
        next[RODS] = layout.rods();
        next[COVERAGE] = (int) (100 * coverage);
        next[STARVED] = starved ? 1 : 0;
        next[BURNING] = BuiltInRegistries.ITEM.getId(rod.getItem());
        next[LEFT] = rod.isEmpty() ? 0 : (int) (1000 * (1 - ReactorFuelState.of(rod).burnup()));
        next[MELTS_IN] = rise < 1e-6 ? -1 : (int) Math.min(999, (1 - danger) / rise / 20);
        next[OPEN] = layout.connections();
        next[CONTROLLED] = layout.controlled();
        next[EXCHANGERS] = layout.heatex();
        next[CHANNELS] = layout.channels();
        next[SINKS] = layout.sinks();
        next[VENTING] = !isWorkingEnabled() && hullHeat > VENT_SHOWS * hullCapacity ? 1 : 0;
        readCoolant();
        if (Arrays.equals(next, readout)) return;
        readout = next.clone();
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    private void readCoolant() {
        ReactorTuning.Fuel row = coolant.isEmpty() ? null : PwrCoolant.of(coolantFluid());
        if (!coolant.isEmpty()) {
            next[COOLANT] = BuiltInRegistries.FLUID.getId(coolantFluid());
            next[FILL] = row == null ? 0 : (int) (1000 * coolantFill);
            next[LOOP] = draining ? LOOP_DRAINING : LOOP_CLOSED;
            return;
        }
        Fluid distilled = GTMaterials.DistilledWater.getFluid();
        Fluid water = hatches.available(distilled) > 0 ? distilled : hatches.available(Fluids.WATER) > 0 ? Fluids.WATER : null;
        next[COOLANT] = water == null ? 0 : BuiltInRegistries.FLUID.getId(water);
        next[FILL] = (int) (1000 * hatches.filled(Fluids.WATER, distilled));
        next[LOOP] = LOOP_WATER;
    }

    public int readout(int index) {
        return readout[index];
    }

    @Override
    protected boolean isReacting() {
        return heatPerTick > 0;
    }

    public Status status() {
        return Status.values()[readout[STATUS]];
    }

    public double coreHeat() {
        return coreHeat;
    }

    public double hullHeat() {
        return hullHeat;
    }

    public double heatPerTick() {
        return heatPerTick;
    }

    public double steamEuPerTick() {
        return steamEuPerTick;
    }

    /** Percent inserted. */
    public double rodLevel() {
        return rodLevel;
    }

    /** Whether column {@code x}, {@code z} of the core has a control rod. */
    public boolean controls(int x, int z) {
        int at = x + shape.insideWide() * z;
        return at < controlColumns.length && controlColumns[at] != 0;
    }

    public int loadedRods() {
        return loaded;
    }

    public double dangerFraction() {
        return Math.max(coreHeat / coreCapacity, hullHeat / hullCapacity);
    }

    public void setRodTarget(int percent) {
        rodTarget = Mth.clamp(percent, 0, 100);
        if (isFormed()) sendReadout();
    }

    int rodTarget() {
        return rodTarget;
    }

    void moveRods(int percent) {
        setRodTarget(rodTarget + percent);
    }

    /** What stands in the core, counted from the front's clockwise side, the floor and the front. */
    public PwrSim.Cell core(int x, int y, int z) {
        return kind(getLevel().getBlockState(cell(x + 1, y + 1, z + 1)));
    }

    @Override
    public BlockPos scramBlock() {
        return getBlockPos().above();
    }

    @Override
    public Vec3 scramButton() {
        return Vec3.atCenterOf(scramBlock()).relative(getFrontFacing(), 0.65);
    }

    @Override
    public void hitScram() {
        setWorkingEnabled(!isWorkingEnabled());
        getLevel().playSound(null, scramBlock(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, isWorkingEnabled() ? 1.2F : 0.6F);
    }

    /** How far the SCRAM button is in, 0 to 1. */
    public float getButton(float partialTick) {
        return Mth.lerp(partialTick, buttonBefore, button);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        follow();
        super.clientTick();
        buttonBefore = button;
        button = Mth.approach(button, isWorkingEnabled() ? 0 : 1, 0.34F);
        if (!isFormed()) return;
        ScramControls.keep(this);
        if (readout[VENTING] == 0) return;
        Vec3 valve = valve();
        for (int i = 0; i < 3; i++) {
            getLevel().addParticle(ParticleTypes.CLOUD, valve.x, valve.y + 0.2, valve.z,
                    getLevel().random.nextGaussian() * 0.03, 0.35, getLevel().random.nextGaussian() * 0.03);
        }
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(PwrDesk.WIDTH, PwrDesk.HEIGHT).margin(4, 2)
                .child(PwrDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(2, 4).setEnabledIf(box -> !isFormed())));
    }
}

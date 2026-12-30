package com.norwood.wfcore.reactor.zirnox;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.machine.mui.MachineUIPanelBuilder;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.norwood.wfcore.common.sound.WFSounds;

import net.minecraft.core.registries.BuiltInRegistries;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.screen.UISettings;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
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
import com.norwood.wfcore.screen.ScreenLog;
import com.norwood.wfcore.screen.ScreenPages;
import com.norwood.wfcore.screen.ScreenSource;
import com.norwood.wfcore.sensor.client.MotorLoop;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static com.norwood.wfcore.reactor.zirnox.ZirnoxContent.*;

public class ZirnoxMachine extends ReactorMachine implements ScreenSource, RodHost, ScramHost {

    private static final int SYNC_TICKS = 10;
    private static final int SIZE = 13, HEIGHT = 15, MID = SIZE / 2, ROOF = HEIGHT - 1;
    private static final String BODY = "XBGPWH";
    private static final int CORE = 7;
    private static final int COVER_TICKS = 30;
    private static final double PITCH = 0.32;
    /** Blocks each half of the cover runs. */
    public static final double COVER_WAY = 2.2;

    public static final String[][] SLICES = slices();

    private static String[][] slices() {
        String[][] slices = new String[SIZE][HEIGHT];
        for (int back = 0; back < SIZE; back++) {
            for (int up = 0; up < HEIGHT; up++) {
                StringBuilder row = new StringBuilder();
                for (int side = 0; side < SIZE; side++) row.append(part(side - MID, back - MID, up));
                slices[back][up] = row.toString();
            }
        }
        return slices;
    }

    private static char part(int side, int back, int up) {
        int x = Math.abs(side), z = Math.abs(back);
        if (up == 0) return 'F';
        if (x == MID || z == MID) return up > 1 ? ' ' : side == 0 && back < 0 ? 'S' : 'C';
        boolean steam = side == -4 && z == 0, gas = side == 4 && z == 1;
        if (up < 10 && (steam || gas)) return 'P';
        if (x == 0 && z >= 4 && up == 12 || x == 1 && z == 4 && up == 5) return 'P';
        if (z == 5 && x <= 1 && up <= 11) return up < 4 || up == 7 || up == 11 ? 'X' : 'G';
        if (x == 5 && z == 5 && up < ROOF) return up < 4 ? 'X' : 'B';
        if (up == 3 && (x == 5 || z == 5)) return 'X';
        if (up == ROOF) return x > 1 || z > 1 ? 'X' : ' ';
        int radius = x * x + z * z;
        if (up < 4 || up > 12 || radius > 10) return ' ';
        return up > 4 && radius <= 5 ? 'H' : 'W';
    }

    @SaveField
    private final NotifiableItemStackHandler rods;
    private final boolean[] burners = new boolean[ZirnoxSim.SLOTS];

    @SaveField
    @SyncToClient
    private double heat;
    @SaveField
    @SyncToClient
    private int co2;
    @SaveField
    @SyncToClient
    private int co2Target;
    @SaveField
    private String refill = "";
    @SyncToClient
    private int output;
    @SyncToClient
    private int rodCount;
    /** Item ids and {@link #rodShare}s. */
    @SyncToClient
    private int[] shownRods = new int[ZirnoxSim.SLOTS];
    @SyncToClient
    private byte[] shownShares = new byte[ZirnoxSim.SLOTS];
    @SyncToClient
    private boolean dry;
    @SaveField
    private int strain;
    @SyncToClient
    private int burstIn;
    @SyncToClient
    private int valveTurns;
    /** Whether a player left the cover open. */
    @SaveField
    private boolean leftOpen;
    @SaveField
    @SyncToClient
    private boolean opening;
    /** Ticks the cover has run, {@link #COVER_TICKS} = open. */
    @SaveField
    private int coverRun;
    private int reactionsNow;
    private int craneOpens;
    @Nullable
    private BlockPos lid;
    private float cover = Float.NaN, coverBefore;
    private float wheel = Float.NaN, wheelBefore;
    private float button, buttonBefore;
    private CompoundTag desk = new CompoundTag();
    private long deskAt = Long.MIN_VALUE / 2;
    private byte[] trend = new byte[0];
    private final ScreenLog log = new ScreenLog();

    private boolean reacting;
    private double sentHeat;
    private int sentCo2, sentTarget, sentOutput, sentRods;
    private int sentBurstIn;
    private boolean sentDry;

    public ZirnoxMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, BODY);
        rods = attachTrait(new NotifiableItemStackHandler(ZirnoxSim.SLOTS, IO.NONE, IO.NONE));
        co2Target = CO2_DEFAULT.asInt();
    }

    public NotifiableItemStackHandler getRods() {
        return rods;
    }

    public double getHeat() {
        return heat;
    }

    public int getCo2() {
        return co2;
    }

    public int getCo2Target() {
        return co2Target;
    }

    public double getPressure() {
        return ZirnoxSim.pressure(heat, co2 / CO2_CAPACITY.get(), COLD_PRESSURE.get());
    }

    /** How close to bursting, 1 = burst. */
    public double getStress() {
        return Math.max(heat / MAX_HEAT.get(), getPressure() / MAX_PRESSURE.get());
    }

    /** How audibly the vessel strains, 0 in normal running, 1 at bursting. */
    private double getStrain() {
        return Math.clamp((getStress() - 0.7) / 0.3, 0, 1);
    }

    /** Seconds the vessel still holds, 0 = within its limits. */
    public int getBurstIn() {
        return burstIn;
    }

    /** EU boiled last tick. */
    public int getOutput() {
        return output;
    }

    BlockPos valveBlock() {
        return cell(MID - 4, 5, MID);
    }

    Vec3 valveWheel() {
        return Vec3.atBottomCenterOf(cell(MID, 5, MID)).relative(getFrontFacing().getCounterClockWise(), 4.9);
    }

    /** Wheel angle, radians. */
    public float getWheel(float partialTick) {
        return Float.isNaN(wheel) ? 0 : Mth.lerp(partialTick, wheelBefore, wheel);
    }

    @Override
    public BlockPos scramBlock() {
        return cell(MID, 2, 1);
    }

    @Override
    public Vec3 scramButton() {
        return Vec3.atCenterOf(scramBlock()).relative(getFrontFacing(), 0.65);
    }

    /** How far the SCRAM button is in, 0 to 1. */
    public float getButton(float partialTick) {
        return Mth.lerp(partialTick, buttonBefore, button);
    }

    @Override
    public void hitScram() {
        setRunning(!isWorkingEnabled());
    }

    private void setRunning(boolean on) {
        if (on == isWorkingEnabled()) return;
        setWorkingEnabled(on);
        getLevel().playSound(null, scramBlock(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, isWorkingEnabled() ? 1.2F : 0.6F);
    }

    /** Key of what the reactor is up to. */
    private String state() {
        if (burstIn > 0) return "bursting";
        if (getStress() >= WARN.get()) return "danger";
        if (!isWorkingEnabled()) return "scrammed";
        if (dry) return "dry";
        return rodCount == 0 ? "unfuelled" : "running";
    }

    private int degrees() {
        return (int) Math.round(20 + 780 * heat / MAX_HEAT.get());
    }

    @Override
    public String screenPage() {
        return ZirnoxPage.ID;
    }

    @Override
    public double screenTrend() {
        return getPressureShare();
    }

    @Override
    public void writeScreen(CompoundTag out) {
        out.putString("state", state());
        out.putBoolean("on", isWorkingEnabled());
        out.putFloat("heat", (float) (heat / MAX_HEAT.get()));
        out.putInt("degrees", degrees());
        out.putFloat("pressure", (float) getPressureShare());
        out.putFloat("bar", (float) (30 * getPressureShare()));
        out.putFloat("warn", (float) WARN.get());
        out.putInt("co2", co2);
        out.putInt("target", co2Target);
        out.putInt("capacity", CO2_CAPACITY.asInt());
        out.putInt("output", output);
        out.putInt("burst", burstIn);
        byte[] left = new byte[ZirnoxSim.SLOTS];
        int[] kinds = new int[left.length];
        for (int slot = 0; slot < left.length; slot++) {
            left[slot] = rodShare(slot);
            kinds[slot] = rodKind(slot);
        }
        out.putByteArray("rods", left);
        out.putIntArray("kinds", kinds);
        log.write(out);
    }

    /** The hole in the roof is narrower than the core: the rods hang closer together there. */
    @Override
    public List<Channel> rodChannels() {
        List<Channel> channels = new ArrayList<>();
        Vec3 centre = rodCentre(), right = Vec3.atLowerCornerOf(getFrontFacing().getClockWise().getNormal()),
                back = Vec3.atLowerCornerOf(getFrontFacing().getOpposite().getNormal());
        for (int row = 0; row < CORE; row++) {
            for (int column = 1 - row % 2; column < CORE; column += 2) {
                channels.add(new Channel(channels.size(), centre.add(right.scale((column - CORE / 2) * PITCH))
                        .add(back.scale((row - CORE / 2) * PITCH))));
            }
        }
        return channels;
    }

    @Override
    public int rodGrid() {
        return CORE;
    }

    @Override
    public Vec3 rodCentre() {
        return Vec3.atBottomCenterOf(cell(MID, ROOF - 1, MID));
    }

    @Override
    public double rodPitch() {
        return PITCH;
    }

    @Override
    public ItemStack rodIn(int slot) {
        return rods.getStackInSlot(slot);
    }

    @Override
    public byte rodShare(int slot) {
        ItemStack rod = rods.getStackInSlot(slot);
        ReactorTuning.Fuel fuel = TUNING.fuel(rod);
        return rod.isEmpty() ? NO_ROD : fuel == null ? SPENT :
                (byte) (Math.round((1 - ReactorFuelState.of(rod).burnup()) * FULL) + (fuel.get(ZirnoxContent.BREEDER) != 0 ? RodHost.BREEDER : 0));
    }

    @Override
    public boolean burns(ItemStack rod) {
        return TUNING.fuel(rod) != null;
    }

    @Override
    public Item wanted(int slot) {
        String id = wanted()[slot];
        return id.isEmpty() ? Items.AIR : BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    @Override
    public ItemStack pullRod(int slot) {
        ItemStack rod = rods.getStackInSlot(slot).copy();
        rods.setStackInSlot(slot, ItemStack.EMPTY);
        if (burns(rod)) forget(slot);
        return rod;
    }

    @Override
    public void seatRod(int slot, ItemStack rod) {
        rods.setStackInSlot(slot, rod);
        forget(slot);
    }

    @Override
    public boolean coversRods() {
        return true;
    }

    @Override
    public boolean uncoverRods(int slot) {
        craneOpens = UNCOVERED;
        return coverRun == COVER_TICKS;
    }

    /** Under the handle of one half of the closed cover. */
    BlockPos coverBlock(int half) {
        return cell(MID + 2 * half, ROOF, MID);
    }

    Vec3 coverHandle(int half) {
        return Vec3.atBottomCenterOf(cell(MID, ROOF, MID)).relative(getFrontFacing().getClockWise(), half * (1.56 + COVER_WAY * getCover(1))).add(0, 1.75, 0);
    }

    /** Starts the cover the other way. */
    boolean turnCover() {
        leftOpen = !opening;
        craneOpens = 0;
        setChanged();
        return true;
    }

    boolean isOpening() {
        return opening;
    }

    /** How far the cover is open, 0 to 1. */
    public float getCover(float partialTick) {
        return Float.isNaN(cover) ? opening ? 1 : 0 : Mth.lerp(partialTick, coverBefore, cover) / COVER_TICKS;
    }

    private void runCover(ServerLevel level) {
        boolean open = leftOpen || craneOpens > 0;
        if (craneOpens > 0) craneOpens--;
        if (!open && coverRun > 0) {
            open = !level.getEntitiesOfClass(LivingEntity.class, AABB.encapsulatingFullBlocks(cell(MID - 1, ROOF - 1, MID - 1), cell(MID + 1, ROOF, MID + 1))).isEmpty();
        }
        if (open != opening) {
            opening = open;
            syncDataHolder.markClientSyncFieldDirty("opening");
            level.playSound(null, cell(MID, ROOF, MID), WFSounds.COVER_SLIDE.get(), SoundSource.BLOCKS, 1.5F, 1);
            setChanged();
        }
        int before = coverRun;
        coverRun = Math.clamp(coverRun + (open ? 1 : -1), 0, COVER_TICKS);
        if (coverRun != before || lid == null) closeHole(level, coverRun == 0);
    }

    List<OpenCore.Opening> openings() {
        if (!reacting || coverRun == 0) return List.of();
        return List.of(new OpenCore.Opening(rodCentre(), reactionsNow * ZirnoxContent.OPEN_DOSE.get() * coverRun / COVER_TICKS));
    }

    /** Whether the hole carries whoever walks over it. */
    private void closeHole(Level level, boolean closed) {
        BlockPos middle = closed || lid == null ? cell(MID, ROOF, MID) : lid;
        lid = middle;
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1))) {
            BlockState there = level.getBlockState(at);
            if (closed && there.isAir()) level.setBlockAndUpdate(at, Blocks.BARRIER.defaultBlockState());
            else if (!closed && there.is(Blocks.BARRIER)) level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        if (getLevel() instanceof ServerLevel level && lid != null) {
            closeHole(level, false);
            lid = null;
        }
    }

    @Override
    public void onMachineDestroyed() {
        if (getLevel() instanceof ServerLevel level) closeHole(level, false);
        super.onMachineDestroyed();
    }

    @Override
    public boolean rodsOpen(int slot) {
        return getLevel().isClientSide ? getCover(1) == 1 : coverRun == COVER_TICKS;
    }

    @Override
    public Item shownRod(int slot) {
        return Item.byId(shownRods[slot]);
    }

    @Override
    public byte shownShare(int slot) {
        return shownShares[slot];
    }

    @Override
    public void showRods() {
        boolean changed = false;
        for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
            int kind = rodKind(slot);
            byte share = rodShare(slot);
            changed |= kind != shownRods[slot] || share != shownShares[slot];
            shownRods[slot] = kind;
            shownShares[slot] = share;
        }
        if (!changed) return;
        syncDataHolder.markClientSyncFieldDirty("shownRods");
        syncDataHolder.markClientSyncFieldDirty("shownShares");
    }

    @Override
    public void pressScreen(int button) {
        switch (button) {
            case ZirnoxPage.START -> setRunning(true);
            case ZirnoxPage.STOP -> setRunning(false);
            case ZirnoxPage.LESS -> adjustTarget(-1);
            case ZirnoxPage.MORE -> adjustTarget(1);
            default -> {}
        }
    }

    double getPressureShare() {
        return getPressure() / MAX_PRESSURE.get();
    }

    Component pressureText() {
        return text("pressure", percent(getPressureShare()), "%.1f".formatted(30 * getPressureShare()));
    }

    /** False with no gas left to release. */
    boolean turnValve() {
        if (co2 <= 0) return false;
        valveTurns++;
        syncDataHolder.markClientSyncFieldDirty("valveTurns");
        syncDataHolder.markClientSyncFieldDirty("co2");
        getLevel().playSound(null, valveBlock(), WFSounds.ZIRNOX_VALVE.get(), SoundSource.BLOCKS, 1.5F, 1);
        vent();
        return true;
    }

    public void vent() {
        co2 = Math.max(0, co2 - VENT.asInt());
        co2Target = Math.min(co2Target, co2);
        if (getLevel() instanceof ServerLevel level) {
            BlockPos top = cell(MID, ROOF, MID);
            voices.play(level, top, WFSounds.STEAM_RELEASE.get(), 60, 2);
            level.sendParticles(ParticleTypes.CLOUD, top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5, 30,
                    0.5, 0.5, 0.5, 0.15);
        }
        setChanged();
    }

    public void adjustTarget(int steps) {
        co2Target = (int) Math.max(0, Math.min(CO2_CAPACITY.get(), co2Target + steps * CO2_STEP.get()));
        setChanged();
    }

    /** The player changed {@code slot}: its refill memory is void. */
    void forget(int slot) {
        String[] wanted = wanted();
        wanted[slot] = "";
        refill = String.join(",", wanted);
        setChanged();
    }

    private void remember(int slot, ItemStack burnedOut) {
        String[] wanted = wanted();
        if (!wanted[slot].isEmpty()) return;
        wanted[slot] = BuiltInRegistries.ITEM.getKey(burnedOut.getItem()).toString();
        refill = String.join(",", wanted);
    }

    private String[] wanted() {
        if (!refill.isEmpty()) return refill.split(",", -1);
        String[] empty = new String[ZirnoxSim.SLOTS];
        Arrays.fill(empty, "");
        return empty;
    }

    @Override
    protected boolean isReacting() {
        return reacting;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        runCover(level);
        boolean running = isWorkingEnabled();
        int wanted = (int) Math.min(Math.min(co2Target, CO2_CAPACITY.get()) - co2, CO2_INTAKE.get());
        if (wanted > 0) co2 += hatches.drain(GTMaterials.CarbonDioxide.getFluid(), wanted);

        reacting = false;
        reactionsNow = 0;
        if (running) burn();
        if (level.getGameTime() % OpenCore.PERIOD == 0) OpenCore.radiate(level, openings());
        cool();

        boolean over = getStress() >= 1;
        heat = Math.min(heat, MAX_HEAT.get());
        strain = ZirnoxSim.strain(strain, over);
        if (strain > HOLD.get()) {
            lose(level);
            return;
        }
        burstIn = over ? (int) Math.ceil((HOLD.get() - strain) / 20) + 1 : 0;
        if (getOffsetTimer() % SYNC_TICKS == 0) {
            warn(level);
            sendReadout();
            String state = state();
            log.state(level, state, switch (state) {
                case "running" -> ScreenLog.CALM;
                case "scrammed", "unfuelled" -> ScreenLog.WARNING;
                default -> ScreenLog.ALARM;
            });
        }
    }

    private void burn() {
        for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
            ReactorTuning.Fuel fuel = TUNING.fuel(rods.getStackInSlot(slot));
            burners[slot] = fuel != null && fuel.get(ZirnoxContent.BREEDER) == 0;
        }
        double rate = THERMAL_RATE.get();
        for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
            ItemStack stack = rods.getStackInSlot(slot);
            ReactorTuning.Fuel fuel = TUNING.fuel(stack);
            if (fuel == null) continue;
            int reactions = ZirnoxSim.reactions(slot, burners, fuel.get(ZirnoxContent.BREEDER) != 0);
            if (reactions == 0) continue;
            reacting = true;
            reactionsNow += reactions;
            heat += reactions * fuel.get(HEAT) * rate;
            ReactorFuelState state = ReactorFuelState.of(stack);
            double burnup = state.burnup() + reactions / fuel.get(LIFE);
            if (burnup < 1) {
                new ReactorFuelState(burnup, state.xenon(), state.coreHeat(), state.skinHeat()).write(stack);
                continue;
            }
            remember(slot, stack);
            log.add(getLevel(), "spent", slot + 1, ScreenLog.WARNING);
            ItemStack spent = fuel.spentStack();
            rods.setStackInSlot(slot, spent);
        }
    }

    private void cool() {
        double rate = THERMAL_RATE.get();
        double moved = ZirnoxSim.transfer(heat, getPressure(), TRANSFER_DIVISOR.get(), coolingFactor());
        double boiled = 0;
        dry = false;
        if (moved > 0 && heat > STEAM_HEAT.get()) {
            boiled = boil(SteamGrade.SUPERHEATED, moved * EU_PER_HEAT.get());
            moved = boiled / EU_PER_HEAT.get();
            dry = boiled <= 0;
        }
        output = (int) Math.round(boiled);
        if (moved <= 0) moved = IDLE_LOSS.get();
        heat = Math.max(0, heat - moved * rate);
    }

    private void warn(ServerLevel level) {
        if (burstIn > 0 && getOffsetTimer() % 20 == 0) {
            level.playSound(null, getBlockPos(), WFSounds.ZIRNOX_KLAXON.get(), SoundSource.BLOCKS, 4, 1);
        }
    }

    private void sendReadout() {
        showRods();
        rodCount = 0;
        for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
            if (TUNING.fuel(rods.getStackInSlot(slot)) != null) rodCount++;
        }
        boolean changed = false;
        if (Math.abs(heat - sentHeat) >= 1) {
            sentHeat = heat;
            syncDataHolder.markClientSyncFieldDirty("heat");
            changed = true;
        }
        if (co2 != sentCo2) {
            sentCo2 = co2;
            syncDataHolder.markClientSyncFieldDirty("co2");
            changed = true;
        }
        if (co2Target != sentTarget) {
            sentTarget = co2Target;
            syncDataHolder.markClientSyncFieldDirty("co2Target");
        }
        if (output != sentOutput) {
            sentOutput = output;
            syncDataHolder.markClientSyncFieldDirty("output");
        }
        if (rodCount != sentRods) {
            sentRods = rodCount;
            syncDataHolder.markClientSyncFieldDirty("rodCount");
        }
        if (burstIn != sentBurstIn) {
            sentBurstIn = burstIn;
            syncDataHolder.markClientSyncFieldDirty("burstIn");
        }
        if (dry != sentDry) {
            sentDry = dry;
            syncDataHolder.markClientSyncFieldDirty("dry");
        }
        if (changed || reacting) setChanged();
    }

    @Override
    protected boolean scrams() {
        return true;
    }

    @Override
    protected boolean inDanger() {
        return getStress() >= WARN.get();
    }

    @Override
    protected void melt(ServerLevel level) {
        closeHole(level, false);
        BlockPos top = cell(MID, ROOF, MID).above();
        BlockState casing = CASING.getDefaultState();
        BlockState graphite = GRAPHITE.getDefaultState();
        for (int slot = 0; slot < ZirnoxSim.SLOTS; slot++) {
            rods.setStackInSlot(slot, ItemStack.EMPTY);
        }
        BlockPos middle = cell(MID, 1, MID);
        for (BlockPos pos : cells(BODY)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        List<BlockPos> pool = new ArrayList<>();
        BlockPos.betweenClosed(cell(MID - 1, 1, MID - 1), cell(MID + 1, 2, MID + 1)).forEach(pos -> pool.add(pos.immutable()));
        BlockState wreck = WRECK.getDefaultState().setValue(ZirnoxWreckBlock.FACING, getFrontFacing());
        Meltdown.run(level, middle.above(2), pool, (float) BURST_POWER.get(), BURST_RAD.get());
        level.setBlockAndUpdate(middle, wreck);
        RandomSource random = level.random;
        for (int i = 0; i < DEBRIS.asInt(); i++) {
            BlockPos from = top.offset(random.nextInt(9) - 4, random.nextInt(3), random.nextInt(9) - 4);
            if (!level.getBlockState(from).isAir()) continue;
            FallingBlockEntity debris = FallingBlockEntity.fall(level, from, i % 2 == 0 ? casing : graphite);
            debris.setDeltaMovement(random.nextGaussian() * 0.6, 0.4 + random.nextDouble(), random.nextGaussian() * 0.6);
            debris.hurtMarked = true;
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (!isFormed()) return;
        ZirnoxControls.keep(this);
        ScramControls.keep(this);
        RodControls.keep(this);
        if (getLevel().getGameTime() % 20 == 0) {
            trend = trend.length < ScreenPages.TREND ? Arrays.copyOf(trend, trend.length + 1) : Arrays.copyOfRange(trend, 1, ScreenPages.TREND + 1);
            trend[trend.length - 1] = (byte) Math.round(Mth.clamp(getPressureShare(), 0, 1) * Byte.MAX_VALUE);
        }
        int way = opening ? COVER_TICKS : 0;
        coverBefore = Float.isNaN(cover) ? way : cover;
        cover = Mth.approach(coverBefore, way, 1);
        buttonBefore = button;
        button = Mth.approach(button, isWorkingEnabled() ? 0 : 1, 0.34F);
        float turned = valveTurns * Mth.PI;
        wheelBefore = Float.isNaN(wheel) ? turned : wheel;
        wheel = Mth.approach(wheelBefore, turned, 0.2F);
        Level level = getLevel();
        RandomSource random = level.random;
        MotorLoop.keep(this, WFSounds.ZIRNOX_RUN.get(), 5, MID, 1.5F,
                () -> isWorkingEnabled() && rodCount > 0 ? 0.4 + 0.4 * Math.min(1, getStress()) : 0);
        MotorLoop.keep(this, WFSounds.ZIRNOX_HISS.get(), 8, MID, 2.5F, this::getStrain);
        double strained = getStrain();
        if (strained > 0 && random.nextDouble() < 0.004 + 0.03 * strained * strained) {
            BlockPos vessel = cell(MID, 7, MID);
            level.playLocalSound(vessel, WFSounds.ZIRNOX_GROAN.get(), SoundSource.BLOCKS, (float) (1 + 2 * strained),
                    0.8F + 0.3F * random.nextFloat(), false);
        }
        BlockPos top = cell(MID, ROOF, MID);
        double x = top.getX() + 0.5, y = top.getY() + 1.1, z = top.getZ() + 0.5;
        if (cover == COVER_TICKS && output > 0 && random.nextDouble() < Math.min(1, output / 2_000.0)) {
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x + random.nextGaussian() * 0.6, y,
                    z + random.nextGaussian() * 0.6, 0, 0.07, 0);
        }
        if (cover == COVER_TICKS && heat > STEAM_HEAT.get() && random.nextDouble() < heat / MAX_HEAT.get() * 0.3) {
            level.addParticle(ParticleTypes.SMALL_FLAME, x + random.nextGaussian() * 0.5, y - 2,
                    z + random.nextGaussian() * 0.5, 0, 0.01, 0);
        }
        if (getStress() >= WARN.get()) {
            for (int i = 0; i < 4; i++) {
                double dx = i < 2 ? (i * 2 - 1) : 0, dz = i < 2 ? 0 : (i * 2 - 5);
                level.addParticle(ParticleTypes.CLOUD, x + dx * 3.3, y - 5, z + dz * 3.3, dx * 0.25, 0.05, dz * 0.25);
            }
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
        mainWidget.child(new ParentWidget<>().size(ZirnoxDesk.WIDTH, ZirnoxDesk.HEIGHT).margin(4, 2)
                .child(ZirnoxDesk.build(this, syncManager).setEnabledIf(desk -> isFormed()))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).setEnabledIf(box -> !isFormed())));
    }

    /** Data of the desk, renewed on the server while somebody has it open. */
    CompoundTag desk() {
        if (!isRemote() && getOffsetTimer() - deskAt >= 5) {
            deskAt = getOffsetTimer();
            desk = new CompoundTag();
            writeScreen(desk);
        }
        return desk;
    }

    /** Pressure of the last minute as this client saw it. */
    byte[] trend() {
        return trend;
    }

    private static int percent(double fraction) {
        return (int) Math.round(fraction * 100);
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("wfcore.reactor.zirnox." + key, args);
    }
}

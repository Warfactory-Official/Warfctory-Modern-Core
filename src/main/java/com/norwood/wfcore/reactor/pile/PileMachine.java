package com.norwood.wfcore.reactor.pile;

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
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.reactor.Meltdown;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ResizableStorage;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.reactor.ScramHost;
import com.wf.wflib.radiation.api.RadiationField;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Chicago Pile: breeds plutonium in the channels laid through it; makes no power. */
public class PileMachine extends ReactorMachine implements ScramHost {

    private static final int MOST_CORIUM = 27;
    private static final int FLUSH_TICKS = 10;
    private static final int SYNC_TICKS = 10;

    public enum Status {
        IDLE, RUNNING, SCRAMMED, HOT, FIRE
    }

    /** Indices of {@link #readout}. HEAT in °C, AIR in percent of the vents' buffer, SAVE and COLLAPSE in seconds of fire left. */
    public static final int STATUS = 0, HEAT = 1, FLUX = 2, AIR = 3, TARGET = 4, SAVE = 5, COLLAPSE = 6, READOUTS = 7;

    /** Client animation state, owned by the renderer. */
    public static final class Animation {

        public float rods = Float.NaN;
        public float fan;
        public double time;
        public int[] seenPush = {};
        public double[] pushedAt = {};
    }

    public final Animation animation = new Animation();

    /** Rod {@code c * depth + i} is place {@code i} of channel {@code c}, front first. */
    @SaveField
    private final NotifiableItemStackHandler rods;

    private final PilePattern pattern = new PilePattern();
    private PileShape shape = PileShape.STANDARD;
    /** {@link PileShape#pack}. */
    @SaveField
    @SyncToClient
    private int[] layout = PileShape.STANDARD.pack();
    @SaveField
    @SyncToClient
    private int[] channelHeat = new int[PileShape.STANDARD.channels()];
    /** Neutrons per tick, tenths. */
    @SaveField
    @SyncToClient
    private int[] channelFlux = new int[PileShape.STANDARD.channels()];
    @SaveField
    @SyncToClient
    private int[] pushes = new int[PileShape.STANDARD.channels()];
    @SaveField
    @SyncToClient
    private int rodPermille = 1000;
    @SaveField
    private int rodTarget = 100;
    @SaveField
    private int[] ventAir = new int[PileShape.STANDARD.vents()];
    @SaveField
    private boolean burning;
    @SaveField
    private int fireDamage;
    @SyncToClient
    private boolean venting;

    @SyncToClient
    private int[] readout = new int[READOUTS];
    /** Item id and percent worn of every slot. */
    @SyncToClient
    private int[] slotItems = new int[PileShape.STANDARD.slots()];
    @SyncToClient
    private int[] slotWear = new int[PileShape.STANDARD.slots()];
    private float button, buttonBefore;

    private PileSim sim = new PileSim(shape);
    private double[] wear = new double[shape.slots()];
    private int[] sentHeat = {}, sentFlux = {};
    private boolean rodsRead;
    private int sentRods = -1;
    private boolean sentVenting;
    private boolean restored;
    private int age;

    public PileMachine(BlockEntityCreationInfo info) {
        super(info, PileShape.STANDARD.slices(), "LWR");
        rods = attachTrait(new NotifiableItemStackHandler(PileShape.STANDARD.slots(), IO.NONE, IO.NONE, ResizableStorage::new));
    }

    public PileShape shape() {
        return shape;
    }

    /** World position by the coordinates of {@link PileShape}. */
    public BlockPos at(int x, int y, int z) {
        return cell(x + 1, y, z + 1);
    }

    public BlockPos loaderCell(int channel) {
        return at(shape.channelX(channel), shape.channelY(channel), -1);
    }

    /** Fuel channel behind a loader, -1 = none. */
    public int channelOf(BlockPos loader) {
        for (int c = 0; c < shape.channels(); c++) if (loaderCell(c).equals(loader)) return c;
        return -1;
    }

    public BlockPos ventCell(int vent) {
        return at(-1, shape.ventY(vent), shape.ventZ(vent));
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

    /** Takes over a saved or synced layout. Either side. */
    private void follow() {
        if (Arrays.equals(layout, shape.pack())) return;
        shape = PileShape.unpack(layout);
        reshape(shape.slices());
        sim = new PileSim(shape);
        wear = new double[shape.slots()];
        restored = false;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        PileShape found = pattern.shape();
        if (!isRemote() && isFormed() && found != null && !found.equals(shape)) rebuilt(found);
    }

    /** Rods, heat and air stay with the channels that are still there; other rods fall out in front. */
    private void rebuilt(PileShape found) {
        flushWear();
        PileShape was = shape;
        List<ItemStack> rodsKept = new ArrayList<>(Collections.nCopies(found.slots(), ItemStack.EMPTY));
        int[] heat = new int[found.channels()], air = new int[found.vents()];
        Arrays.fill(heat, (int) PileSim.AMBIENT);
        int shift = found.controller - was.controller;
        for (int c = 0; c < was.channels(); c++) {
            int to = found.channelAt(was.channelX(c) + shift, was.channelY(c));
            if (to >= 0 && c < channelHeat.length) heat[to] = channelHeat[c];
            for (int i = 0; i < was.deep; i++) {
                ItemStack rod = rods.storage.getStackInSlot(c * was.deep + i);
                if (rod.isEmpty()) continue;
                if (to >= 0 && i < found.deep) rodsKept.set(to * found.deep + i, rod);
                else Block.popResource(getLevel(), loaderCell(c), rod);
            }
        }
        for (int v = 0; v < Math.min(was.vents(), ventAir.length); v++) {
            int to = found.ventAt(was.ventY(v), was.ventZ(v));
            if (to >= 0) air[to] = ventAir[v];
        }
        rods.storage.setSize(found.slots());
        for (int slot = 0; slot < rodsKept.size(); slot++) rods.storage.setStackInSlot(slot, rodsKept.get(slot));
        layout = found.pack();
        channelHeat = heat;
        channelFlux = new int[found.channels()];
        pushes = new int[found.channels()];
        ventAir = air;
        slotItems = new int[found.slots()];
        slotWear = new int[found.slots()];
        for (String field : new String[] { "layout", "channelHeat", "channelFlux", "pushes", "slotItems", "slotWear" }) syncDataHolder.markClientSyncFieldDirty(field);
        follow();
        setChanged();
    }

    public NotifiableItemStackHandler getRods() {
        return rods;
    }

    public int getChannelHeat(int channel) {
        return channel < channelHeat.length ? channelHeat[channel] : 0;
    }

    public int getChannelFlux(int channel) {
        return channel < channelFlux.length ? channelFlux[channel] : 0;
    }

    public int getPushes(int channel) {
        return channel < pushes.length ? pushes[channel] : 0;
    }

    public int getRodPermille() {
        return rodPermille;
    }

    public int getRodTarget() {
        return rodTarget;
    }

    public boolean isVenting() {
        return venting;
    }

    public int getFireDamage() {
        return fireDamage;
    }

    public boolean isBurning() {
        return burning;
    }

    /** Percent of control rod travel pulled out. */
    public void setRodTarget(int percent) {
        rodTarget = Math.max(0, Math.min(100, percent));
    }

    /** Percent of travel the control rods go further in. */
    public void moveRods(int percent) {
        setRodTarget(rodTarget - percent);
    }

    public int readout(int index) {
        return readout[index];
    }

    public Status shownStatus() {
        return Status.values()[readout[STATUS]];
    }

    public int slotItem(int slot) {
        return slot < slotItems.length ? slotItems[slot] : 0;
    }

    public int slotWear(int slot) {
        return slot < slotWear.length ? slotWear[slot] : 0;
    }

    public double maxHeat() {
        int highest = (int) PileSim.AMBIENT;
        for (int heat : channelHeat) highest = Math.max(highest, heat);
        return highest;
    }

    public Status status() {
        if (burning) return Status.FIRE;
        if (maxHeat() > PileContent.WARNING.get()) return Status.HOT;
        if (!isWorkingEnabled()) return Status.SCRAMMED;
        return isReacting() ? Status.RUNNING : Status.IDLE;
    }

    @Override
    protected boolean isReacting() {
        for (int flux : channelFlux) {
            if (flux > 10) return true;
        }
        return false;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (!restored) restore();
        age++;
        boolean working = isWorkingEnabled();

        int target = working ? rodTarget * 10 : 0;
        int step = (int) Math.ceil(1000 / Math.max(1, PileContent.CONTROL_TICKS.get()));
        rodPermille += Math.max(-step, Math.min(step, target - rodPermille));

        if (!rodsRead || age % FLUSH_TICKS == 0) loadRods();
        sim.react(PileContent.CONTROL_TRANSMISSION.get() * rodPermille / 1000,
                working ? 1 : PileContent.SCRAM_DAMPING.get(), PileContent.SPREAD.get());
        for (int slot = 0; slot < wear.length; slot++) {
            wear[slot] += sim.slotFlux[slot] * PileContent.DEPLETION_RATE.get();
        }
        if (age % FLUSH_TICKS == 0) flushWear();

        double capacity = PileContent.VENT_CAPACITY.get();
        int wanted = sim.airWanted(capacity);
        if (wanted > 0) sim.supplyAir(hatches.drain(GTMaterials.Air.getFluid(), wanted), capacity);
        boolean feeding = sim.burning() && sim.damage() > PileContent.FEED_AFTER.get();
        venting = sim.cool(capacity, PileContent.VENT_USE.get(), PileContent.VENT_COOLING.get() * coolingFactor(),
                PileContent.PASSIVE_COOLING.get(), PileContent.AIR_FEED.get(), feeding);
        sim.burn(PileContent.IGNITION.get(), PileContent.EXTINGUISH.get(), PileContent.BURN_HEAT.get());
        store();

        effects(level);
        if (fireDamage >= PileContent.BURN_TICKS.get()) {
            lose(level);
            return;
        }
        if (age % SYNC_TICKS == 0) {
            sendReadout();
            sendDesk();
        }
    }

    private void restore() {
        restored = true;
        rodsRead = false;
        for (int c = 0; c < shape.channels(); c++) sim.heat[c] = Math.max(PileSim.AMBIENT, getChannelHeat(c));
        for (int v = 0; v < Math.min(shape.vents(), ventAir.length); v++) sim.air[v] = ventAir[v];
        sim.restoreFire(burning, fireDamage);
    }

    private void store() {
        for (int c = 0; c < shape.channels(); c++) {
            channelHeat[c] = (int) Math.round(sim.heat[c]);
            channelFlux[c] = (int) Math.round(sim.flux[c] * 10);
        }
        for (int v = 0; v < shape.vents(); v++) ventAir[v] = (int) sim.air[v];
        burning = sim.burning();
        fireDamage = sim.damage();
    }

    private void loadRods() {
        rodsRead = true;
        double heatFactor = PileContent.HEAT_RATE.get();
        for (int slot = 0; slot < shape.slots(); slot++) {
            ItemStack stack = rods.storage.getStackInSlot(slot);
            ReactorTuning.Fuel fuel = stack.isEmpty() ? null : PileContent.TUNING.fuel(stack);
            if (fuel == null) {
                sim.source[slot] = sim.reactivity[slot] = sim.heatPerNeutron[slot] = 0;
            } else {
                sim.source[slot] = fuel.get(PileContent.SOURCE);
                sim.reactivity[slot] = fuel.get(PileContent.REACTIVITY);
                sim.heatPerNeutron[slot] = fuel.get(PileContent.ROD_HEAT) * heatFactor;
            }
        }
    }

    /** Writes pending wear to the items; a used-up rod becomes the next one of its chain. */
    private void flushWear() {
        for (int slot = 0; slot < wear.length; slot++) {
            double pending = wear[slot];
            wear[slot] = 0;
            if (pending <= 0) continue;
            ItemStack stack = rods.storage.getStackInSlot(slot);
            ReactorTuning.Fuel fuel = PileContent.TUNING.fuel(stack);
            double life = fuel == null ? 0 : fuel.get(PileContent.LIFE);
            if (life <= 0) continue;
            ReactorFuelState state = ReactorFuelState.of(stack);
            double burnup = state.burnup() + pending / life;
            ItemStack next = burnup >= 1 ? fuel.spentStack() : ItemStack.EMPTY;
            if (next.isEmpty()) {
                ItemStack worn = stack.copy();
                new ReactorFuelState(Math.min(1, burnup), state.xenon(), state.coreHeat(), state.skinHeat()).write(worn);
                rods.storage.setStackInSlot(slot, worn);
            } else {
                rods.storage.setStackInSlot(slot, next);
                rodsRead = false;
            }
        }
    }

    /**
     * Advances a channel by one position: the last rod goes to the output bus and the next rod of the input bus, if
     * any, goes in front.
     *
     * @return false when the output bus has no room for the last rod.
     */
    public boolean push(int channel) {
        if (!isFormed() || channel < 0 || channel >= shape.channels()) return false;
        flushWear();
        int first = channel * shape.deep, last = first + shape.deep - 1;
        ItemStack out = rods.storage.getStackInSlot(last);
        if (!out.isEmpty() && !hatches.give(out.copy()).isEmpty()) return false;
        for (int slot = last; slot > first; slot--) {
            rods.storage.setStackInSlot(slot, rods.storage.getStackInSlot(slot - 1));
        }
        rods.storage.setStackInSlot(first, hatches.take(stack -> PileContent.TUNING.fuel(stack) != null));
        rodsRead = false;
        sendDesk();
        pushes[channel]++;
        syncDataHolder.markClientSyncFieldDirty("pushes");
        if (getLevel() != null) {
            getLevel().playSound(null, loaderCell(channel), WFSounds.ROD_INSERT.get(), SoundSource.BLOCKS, 1, 1);
        }
        return true;
    }

    /**
     * Pushes until the channel is empty or the output bus full, taking no new rods.
     *
     * @return false when not one rod came out
     */
    public boolean empty(int channel) {
        if (!isFormed() || channel < 0 || channel >= shape.channels()) return false;
        flushWear();
        int out = 0;
        for (int slot = (channel + 1) * shape.deep - 1; slot >= channel * shape.deep; slot--) {
            ItemStack rod = rods.storage.getStackInSlot(slot);
            if (rod.isEmpty()) continue;
            if (!hatches.give(rod.copy()).isEmpty()) break;
            rods.storage.setStackInSlot(slot, ItemStack.EMPTY);
            out++;
        }
        if (out == 0) return false;
        rodsRead = false;
        sendDesk();
        pushes[channel]++;
        syncDataHolder.markClientSyncFieldDirty("pushes");
        getLevel().playSound(null, loaderCell(channel), WFSounds.ROD_REMOVE.get(), SoundSource.BLOCKS, 1, 1);
        return true;
    }

    private void sendReadout() {
        if (!Arrays.equals(channelHeat, sentHeat)) {
            sentHeat = channelHeat.clone();
            syncDataHolder.markClientSyncFieldDirty("channelHeat");
        }
        if (!Arrays.equals(channelFlux, sentFlux)) {
            sentFlux = channelFlux.clone();
            syncDataHolder.markClientSyncFieldDirty("channelFlux");
        }
        if (rodPermille != sentRods) {
            sentRods = rodPermille;
            syncDataHolder.markClientSyncFieldDirty("rodPermille");
        }
        if (venting != sentVenting) {
            sentVenting = venting;
            syncDataHolder.markClientSyncFieldDirty("venting");
        }
    }

    private void sendDesk() {
        int[] next = new int[READOUTS], items = new int[shape.slots()], worn = new int[shape.slots()];
        double buffered = 0;
        for (double air : sim.air) buffered += air;
        next[STATUS] = status().ordinal();
        next[HEAT] = (int) maxHeat();
        next[FLUX] = (int) Math.round(sim.totalFlux());
        next[AIR] = (int) Math.min(100, 100 * buffered / Math.max(1, shape.vents() * PileContent.VENT_CAPACITY.get()));
        next[TARGET] = rodTarget;
        next[SAVE] = (int) Math.max(0, (PileContent.FEED_AFTER.get() - fireDamage) / 20);
        next[COLLAPSE] = (int) Math.max(0, (PileContent.BURN_TICKS.get() - fireDamage) / 20);
        for (int slot = 0; slot < items.length; slot++) {
            ItemStack stack = rods.storage.getStackInSlot(slot);
            items[slot] = BuiltInRegistries.ITEM.getId(stack.getItem());
            worn[slot] = (int) (100 * ReactorFuelState.of(stack).burnup());
        }
        if (!Arrays.equals(next, readout)) {
            readout = next;
            syncDataHolder.markClientSyncFieldDirty("readout");
        }
        if (!Arrays.equals(items, slotItems)) {
            slotItems = items;
            syncDataHolder.markClientSyncFieldDirty("slotItems");
        }
        if (!Arrays.equals(worn, slotWear)) {
            slotWear = worn;
            syncDataHolder.markClientSyncFieldDirty("slotWear");
        }
    }

    private void effects(ServerLevel level) {
        if (age % 5 != 0) return;
        if (venting) {
            var right = getFrontFacing().getClockWise();
            for (int v = 0; v < shape.vents(); v++) {
                BlockPos out = at(shape.wide - 1, shape.ventY(v), shape.ventZ(v));
                level.sendParticles(ParticleTypes.CLOUD, out.getX() + 0.5 + right.getStepX() * 0.6,
                        out.getY() + 0.5, out.getZ() + 0.5 + right.getStepZ() * 0.6, 0, right.getStepX(), 0.1,
                        right.getStepZ(), 0.08);
            }
        }
        boolean hot = burning || maxHeat() > PileContent.WARNING.get();
        if (!hot) return;
        BlockPos top = at(shape.wide / 2, shape.high, shape.deep / 2);
        double across = shape.wide / 4.0, along = shape.deep / 4.0;
        boolean turned = getFrontFacing().getAxis() == Direction.Axis.X;
        double dx = turned ? along : across, dz = turned ? across : along;
        level.sendParticles(burning ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, top.getX() + 0.5, top.getY(),
                top.getZ() + 0.5, burning ? 20 : 4, dx, 0.2, dz, 0.02);
        if (burning) {
            level.sendParticles(ParticleTypes.FLAME, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 12, dx, 0.1, dz, 0.01);
        }
        if (age % 20 != 0) return;
        alarm(level, getBlockPos());
        if (burning) {
            level.playSound(null, top, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 3, 0.8F);
            double rad = PileContent.FIRE_RADIATION.get();
            RadiationField.source(level, top, rad, rad * 20);
        }
    }

    @Override
    protected boolean scrams() {
        return true;
    }

    @Override
    protected boolean inDanger() {
        return burning;
    }

    @Override
    protected void melt(ServerLevel level) {
        List<BlockPos> core = new ArrayList<>();
        int every = (shape.channels() + MOST_CORIUM - 1) / MOST_CORIUM;
        for (int c = 0; c < shape.channels(); c += every) core.add(at(shape.channelX(c), shape.channelY(c), shape.deep / 2));
        List<BlockPos> structure = cells("BXGFVCLWR");
        structure.removeAll(core);
        BlockPos center = at(shape.wide / 2, shape.high / 2, shape.deep / 2);
        for (int slot = 0; slot < shape.slots(); slot++) rods.storage.setStackInSlot(slot, ItemStack.EMPTY);
        double loss = PileContent.COLLAPSE_LOSS.get();
        for (BlockPos pos : structure) {
            if (level.random.nextDouble() < loss) {
                level.setBlockAndUpdate(pos, level.random.nextBoolean() ? Blocks.FIRE.defaultBlockState() :
                        Blocks.AIR.defaultBlockState());
            }
        }
        Meltdown.run(level, center, core, (float) PileContent.BLAST_POWER.get(), PileContent.BLAST_RADIATION.get());
    }

    @Override
    public BlockPos scramBlock() {
        return at(shape.scramX(), shape.scramY(), 0);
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

    /** 0 = out, 1 = pressed. */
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
        PileControls.keep(this);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(PileDesk.WIDTH, PileDesk.HEIGHT).margin(4, 2)
                .child(PileDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(2, 4).setEnabledIf(box -> !isFormed())));
    }
}

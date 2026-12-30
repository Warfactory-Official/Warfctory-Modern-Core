package com.norwood.wfcore.reactor.watz;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.reactor.Meltdown;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.reactor.ScramHost;
import com.norwood.wfcore.reactor.SteamGrade;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * One segment of a pellet stack. Segments standing on each other run as one reactor: the top one ticks them all, on the
 * hatches of all.
 */
public class WatzMachine extends ReactorMachine implements ScramHost {

    public static final String[][] SLICES = {
            { "  NNN  ", "  NSN  ", "  NBN  " },
            column(" CKEKC "), column("NKEEEKN"), column("NEEKEEN"), column("NKEEEKN"), column(" CKEKC "),
            column("  NNN  ") };
    public static final int HEIGHT = 3, MID = 3;
    public static final int PUMP_STEPS = 4;

    /**
     * Indices of {@link #readout}. HEAT, MUD, WARN, DANGER and MUD_LIMIT in thousandths, {@code PLACE} 1 at the bottom,
     * {@code SETTING} of the pump, -1 without one, {@code ROWS} the most segments that run.
     */
    public static final int FLUX = 0, HEAT = 1, COUNT = 2, PUMP = 3, MUD = 4, STEAM = 5, ALERT = 6, PLACE = 7, TOTAL = 8,
            SETTING = 9, STARVED = 10, WARN = 11, DANGER = 12, MUD_LIMIT = 13, ROWS = 14;
    private static final int READOUTS = 15;
    public static final int FINE = 0, NO_PUMP = 1, TOO_TALL = 2, PUMP_STOPPED = 3, NOT_COOLED = 4, MUD_HIGH = 5, HOT = 6, ALARM = 7;

    @SaveField
    final NotifiableItemStackHandler pellets;
    /** TU. */
    @SaveField
    double heat;
    @SaveField
    private double flux;
    @SaveField
    double mud;
    @SaveField
    int overheated;
    @SyncToClient
    private int[] readout = new int[READOUTS];
    @SyncToClient
    private int[] heats = new int[0];

    private final WatzSim sim = new WatzSim();
    private final double[] pending = new double[WatzSim.SLOTS];
    private final ItemStack[] measured = new ItemStack[WatzSim.SLOTS];
    private final int[] next = new int[READOUTS];
    private final Predicate<ItemStack> isPellet = stack -> WatzContent.TUNING.fuel(stack) != null;
    /** The running stack this segment was last part of, top first. */
    private List<WatzMachine> stack = List.of(this);
    /** {@link #structure} of every segment whose hatches are in use here; null = only this one's. */
    @Nullable
    private List<Object> shared;
    /** New object each time the structure forms. */
    private Object structure = new Object();
    private int alert;
    private double steamed;
    private boolean starved;
    private boolean relayed;
    private float button, buttonBefore;

    public WatzMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "CEK");
        pellets = attachTrait(new NotifiableItemStackHandler(WatzSim.SLOTS, IO.NONE, IO.NONE).setFilter(isPellet));
    }

    private static String[] column(String row) {
        return new String[] { row, row, row };
    }

    public int readout(int index) {
        return readout[index];
    }

    /** Heat of every segment of the stack in thousandths of the limit, bottom first. */
    public int[] heats() {
        return heats;
    }

    /** Middle of the lowest layer. */
    public BlockPos centre() {
        return cell(MID, 0, MID);
    }

    /** Formed segment with this {@link #centre}, whichever way it faces. */
    @Nullable
    static WatzMachine at(Level level, BlockPos centre) {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            BlockPos pos = centre.above().relative(front, MID);
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof WatzMachine segment &&
                    segment.getFrontFacing() == front && segment.isFormed()) return segment;
        }
        return null;
    }

    @Nullable
    private WatzMachine neighbour(int up) {
        return at(getLevel(), centre().above(up * HEIGHT));
    }

    /** Every segment standing on, under or being this one, top first. */
    public List<WatzMachine> wholeStack() {
        WatzMachine top = this;
        for (WatzMachine above = neighbour(1); above != null; above = above.neighbour(1)) top = above;
        return top.downwards();
    }

    private List<WatzMachine> downwards() {
        List<WatzMachine> found = new ArrayList<>();
        for (WatzMachine segment = this; segment != null; segment = segment.neighbour(-1)) found.add(segment);
        return found;
    }

    /** The pump on this segment. */
    @Nullable
    private WatzPumpMachine pumpAbove() {
        BlockPos pos = centre().above(HEIGHT);
        return getLevel().isLoaded(pos) && getLevel().getBlockEntity(pos) instanceof WatzPumpMachine pump &&
                pump.isFormed() ? pump : null;
    }

    /** Of the stack, by steps of {@link #PUMP_STEPS}. */
    public void turnPump(int by) {
        WatzPumpMachine pump = wholeStack().getFirst().pumpAbove();
        if (pump != null) pump.setSetting(pump.getSetting() + by);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        structure = new Object();
        shared = null;
        hatches.reserve(WatzContent.MUD_MATERIAL.get().getFluid());
    }

    @Override
    protected boolean isReacting() {
        return flux > 0;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (neighbour(1) == null) {
            lead(level, downwards());
        } else if (shared != null) {
            shared = null;
            share(List.of(this));
        }
    }

    private void lead(ServerLevel level, List<WatzMachine> segments) {
        if (shared == null ? segments.size() > 1 : !sharesWith(segments)) {
            shared = segments.stream().map(segment -> segment.structure).toList();
            share(segments);
        }
        for (WatzMachine segment : segments) segment.stack = segments;
        WatzPumpMachine pump = pumpAbove();
        boolean tall = segments.size() > WatzContent.MAX_SEGMENTS.asInt();
        int speed = pump == null || tall || segments.stream().anyMatch(s -> !s.isWorkingEnabled()) ? 0 : pump.speed();

        long time = getOffsetTimer();
        if (time % Math.max(1, WatzContent.FALL_TICKS.asInt()) == 0) drop(segments);
        cool(segments, speed);
        double sump = 0;
        double passed = WatzContent.NEIGHBOUR_FLUX.get(), above = 0;
        for (int i = 0; i < segments.size(); i++) {
            WatzMachine segment = segments.get(i);
            double here = segment.flux, below = i + 1 < segments.size() ? segments.get(i + 1).flux : 0;
            segment.react(speed > 0, (above + below) * passed);
            above = here;
            sump += segment.mud + segment.sim.mud;
        }
        int drain = (int) Math.min(sump, Integer.MAX_VALUE);
        if (drain > 0) sump -= hatches.fill(WatzContent.MUD_MATERIAL.get().getFluid(), drain);

        double limit = WatzContent.MAX_HEAT.get(), kept = 1 - WatzContent.HEAT_LOSS.get(), hottest = 0;
        boolean gone = sump > segments.size() * WatzContent.MUD_CAPACITY.get();
        for (WatzMachine segment : segments) {
            segment.mud = sump / segments.size();
            segment.overheated = segment.heat > limit ? segment.overheated + 1 : 0;
            gone |= segment.overheated >= WatzContent.GRACE.asInt();
            hottest = Math.max(hottest, segment.heat / limit);
        }
        double full = mud / WatzContent.MUD_CAPACITY.get();
        int now = hottest >= WatzContent.HEAT_ALARM.get() ? ALARM : hottest >= WatzContent.HEAT_WARNING.get() ? HOT :
                full >= WatzContent.MUD_WARNING.get() ? MUD_HIGH : tall ? TOO_TALL : pump == null ? NO_PUMP :
                starved ? NOT_COOLED : speed == 0 && hottest * limit >= 1 ? PUMP_STOPPED : FINE;
        for (WatzMachine segment : segments) segment.alert = now;
        if (gone) {
            lose(level);
            return;
        }
        if (time % 10 == 0) {
            if (pump != null) pump.show(speed > 0, steamed, segments.size(), now, hottest, starved, segments.stream().allMatch(WatzMachine::isWorkingEnabled));
            for (int i = 0; i < segments.size(); i++) {
                segments.get(i).sendHeats(segments);
                segments.get(i).sendReadout(pump, speed, starved, full, steamed, segments.size() - i, segments.size());
            }
            effects(level, time, segments.getLast(), full);
        }
        for (WatzMachine segment : segments) {
            segment.heat *= kept;
            if (time % 20 == 0) {
                segment.flushWear();
                segment.setChanged();
            }
        }
    }

    private boolean sharesWith(List<WatzMachine> segments) {
        if (shared.size() != segments.size()) return false;
        for (int i = 0; i < shared.size(); i++) {
            if (shared.get(i) != segments.get(i).structure) return false;
        }
        return true;
    }

    /** Coolant takes its share of every segment's heat, bottom segment first; a stopped pump does not hold it back. */
    private void cool(List<WatzMachine> segments, int speed) {
        double flow = speed > 0 ? (double) speed / PUMP_STEPS : 1;
        double share = Math.min(1, WatzContent.COOLANT_DRAW.get() * flow * coolingFactor());
        double perTu = WatzContent.EU_PER_TU.get();
        double wanted = 0;
        for (WatzMachine segment : segments) wanted += segment.heat * share * perTu;
        steamed = boil(SteamGrade.SUPERCRITICAL, wanted);
        starved = wanted > SteamGrade.SUPERCRITICAL.euPerMb && steamed < wanted / 2;
        double left = steamed / perTu;
        for (int i = segments.size() - 1; i >= 0 && left > 0; i--) {
            WatzMachine segment = segments.get(i);
            double taken = Math.min(left, segment.heat * share);
            segment.heat -= taken;
            left -= taken;
        }
    }

    private void react(boolean running, double neighbours) {
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            ItemStack stack = pellets.getStackInSlot(i);
            if (stack != measured[i]) {
                measured[i] = stack;
                pending[i] = 0;
            }
            WatzSim.Pellet pellet = sim.pellets[i];
            ReactorTuning.Fuel fuel = stack.isEmpty() ? null : WatzContent.TUNING.fuel(stack);
            pellet.active = fuel != null && ReactorFuelState.of(stack).burnup() + pending[i] < 1;
            if (!pellet.active) continue;
            WatzContent.describe(fuel, pellet);
        }
        sim.heat = heat;
        sim.flux = flux;
        sim.step(running, neighbours, WatzContent.FLUX_RATE.get());
        heat = sim.heat;
        flux = sim.flux;
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            pending[i] += sim.pellets[i].wear;
        }
        deplete();
    }

    /** Writes accumulated wear onto the pellet items. */
    void flushWear() {
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            ItemStack stack = pellets.getStackInSlot(i);
            if (pending[i] > 0 && stack == measured[i] && !stack.isEmpty()) {
                new ReactorFuelState(Math.min(1, ReactorFuelState.of(stack).burnup() + pending[i]), 0, 20, 20)
                        .write(stack);
            }
            pending[i] = 0;
        }
    }

    /** A used-up pellet turns into its spent item where it sits. */
    private void deplete() {
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            if (pending[i] <= 0) continue;
            ItemStack stack = pellets.getStackInSlot(i);
            if (stack != measured[i] || ReactorFuelState.of(stack).burnup() + pending[i] < 1) continue;
            ReactorTuning.Fuel fuel = WatzContent.TUNING.fuel(stack);
            if (fuel == null) continue;
            ItemStack out = fuel.spentStack();
            if (out.isEmpty()) {
                new ReactorFuelState(1, 0, 20, 20).write(stack);
            } else {
                pellets.setStackInSlot(i, out);
            }
            pending[i] = 0;
        }
    }

    private static boolean spent(ItemStack stack) {
        return !stack.isEmpty() &&
                (WatzContent.TUNING.fuel(stack) == null || ReactorFuelState.of(stack).burnup() >= 1);
    }

    /** Spent pellets sink and leave at the bottom, the rest fall into gaps, the top takes new ones. */
    private void drop(List<WatzMachine> segments) {
        NotifiableItemStackHandler bottom = segments.getLast().pellets;
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            ItemStack stack = bottom.getStackInSlot(i);
            if (spent(stack) && hatches.give(stack.copy()).isEmpty()) bottom.setStackInSlot(i, ItemStack.EMPTY);
        }
        for (int s = 1; s < segments.size(); s++) {
            WatzMachine high = segments.get(s - 1), low = segments.get(s);
            for (int i = 0; i < WatzSim.SLOTS; i++) {
                ItemStack above = high.pellets.getStackInSlot(i), below = low.pellets.getStackInSlot(i);
                if (above.isEmpty() || !below.isEmpty() && (!spent(above) || spent(below))) continue;
                double wear = low.pending[i];
                low.pellets.setStackInSlot(i, above);
                high.pellets.setStackInSlot(i, below);
                low.measured[i] = above;
                high.measured[i] = below;
                low.pending[i] = high.pending[i];
                high.pending[i] = wear;
            }
        }
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            if (!pellets.getStackInSlot(i).isEmpty()) continue;
            ItemStack fresh = hatches.take(isPellet);
            if (fresh.isEmpty()) return;
            pellets.setStackInSlot(i, fresh);
        }
    }

    /** Stops or starts the whole stack. */
    @Override
    public void setWorkingEnabled(boolean enabled) {
        super.setWorkingEnabled(enabled);
        if (relayed || isRemote() || !isFormed()) return;
        for (WatzMachine segment : wholeStack()) {
            segment.relayed = true;
            segment.setWorkingEnabled(enabled);
            segment.relayed = false;
        }
    }

    @Override
    protected boolean scrams() {
        return !relayed;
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
        super.clientTick();
        if (isFormed()) ScramControls.keep(this);
        buttonBefore = button;
        button = Mth.approach(button, isWorkingEnabled() ? 0 : 1, 0.34F);
    }

    @Override
    protected boolean inDanger() {
        return alert >= MUD_HIGH;
    }

    private int thousandths() {
        return (int) (1000 * heat / WatzContent.MAX_HEAT.get());
    }

    /** @param segments top first */
    private void sendHeats(List<WatzMachine> segments) {
        int size = segments.size();
        boolean same = heats.length == size;
        for (int i = 0; same && i < size; i++) same = heats[i] == segments.get(size - 1 - i).thousandths();
        if (same) return;
        int[] now = new int[size];
        for (int i = 0; i < size; i++) now[i] = segments.get(size - 1 - i).thousandths();
        heats = now;
        syncDataHolder.markClientSyncFieldDirty("heats");
    }

    private void sendReadout(@Nullable WatzPumpMachine pump, int speed, boolean starved, double full, double steamed, int place, int total) {
        int count = 0;
        for (int i = 0; i < WatzSim.SLOTS; i++) {
            if (!pellets.getStackInSlot(i).isEmpty()) count++;
        }
        next[FLUX] = (int) Math.round(flux);
        next[HEAT] = thousandths();
        next[COUNT] = count;
        next[PUMP] = speed;
        next[MUD] = (int) (1000 * full);
        next[STEAM] = (int) Math.round(steamed / SteamGrade.SUPERCRITICAL.euPerMb);
        next[ALERT] = alert;
        next[PLACE] = place;
        next[TOTAL] = total;
        next[SETTING] = pump == null ? -1 : pump.getSetting();
        next[STARVED] = starved ? 1 : 0;
        next[WARN] = (int) Math.round(1000 * WatzContent.HEAT_WARNING.get());
        next[DANGER] = (int) Math.round(1000 * WatzContent.HEAT_ALARM.get());
        next[MUD_LIMIT] = (int) Math.round(1000 * WatzContent.MUD_WARNING.get());
        next[ROWS] = WatzContent.MAX_SEGMENTS.asInt();
        if (Arrays.equals(next, readout)) return;
        System.arraycopy(next, 0, readout, 0, next.length);
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    private void effects(ServerLevel level, long time, WatzMachine bottom, double full) {
        Vec3 top = Vec3.atBottomCenterOf(centre()), foot = Vec3.atBottomCenterOf(bottom.centre());
        if (steamed > 0) {
            level.sendParticles(ParticleTypes.CLOUD, top.x, top.y + HEIGHT + 2.2, top.z, 6, 0.5, 0.2, 0.5, 0.02);
        }
        if (full >= WatzContent.MUD_WARNING.get()) {
            level.sendParticles(ParticleTypes.ITEM_SLIME, foot.x, foot.y + 0.5, foot.z, 30, 2.6, 0.4, 2.6, 0);
        }
        if (inDanger() && time % (alert == ALARM ? 10 : 40) == 0) {
            alarm(level, bottom.centre().above());
            if (alert == ALARM) level.sendParticles(ParticleTypes.LARGE_SMOKE, top.x, top.y + HEIGHT, top.z, 30, 2, 0.5, 2, 0.05);
        }
    }

    /** Takes the whole stack along. */
    @Override
    protected void melt(ServerLevel level) {
        List<WatzMachine> all = stack.contains(this) ? stack : List.of(this);
        WatzMachine bottom = all.getLast();
        for (WatzMachine segment : all) {
            segment.giveUp();
            for (int i = 0; i < WatzSim.SLOTS; i++) segment.pellets.setStackInSlot(i, ItemStack.EMPTY);
        }
        double growth = Math.cbrt(all.size());
        for (WatzMachine segment : all) {
            if (segment != this) level.removeBlock(segment.getBlockPos(), false);
            if (segment == bottom) continue;
            for (BlockPos pos : segment.cells("EK")) level.removeBlock(pos, false);
            Vec3 middle = Vec3.atCenterOf(segment.centre().above());
            level.explode(null, middle.x, middle.y, middle.z, (float) WatzContent.BLAST_POWER.get() / 2, true, Level.ExplosionInteraction.BLOCK);
        }
        Meltdown.run(level, bottom.centre().above(), bottom.cells("E"), (float) (WatzContent.BLAST_POWER.get() * growth),
                WatzContent.BLAST_RADIATION.get() * all.size());
        var sludge = WatzContent.MUD_MATERIAL.get().getFluid().defaultFluidState().createLegacyBlock();
        int spill = WatzContent.MUD_SPILL.asInt() * all.size();
        for (BlockPos at : BlockPos.withinManhattan(bottom.centre(), 6, 0, 6)) {
            if (spill <= 0) break;
            if (!level.getBlockState(at).isAir()) continue;
            level.setBlockAndUpdate(at, sludge);
            spill--;
        }
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(WatzDesk.WIDTH, WatzDesk.HEIGHT).margin(4, 2)
                .child(WatzDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(2, 4).setEnabledIf(box -> !isFormed())));
    }
}

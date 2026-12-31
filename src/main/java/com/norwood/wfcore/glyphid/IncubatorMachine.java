package com.norwood.wfcore.glyphid;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.heat.DeskControl;
import com.norwood.wfcore.power.heat.DeskOwner;
import com.norwood.wfcore.power.heat.Needles;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.wf.wflib.colony.api.ColonyContent;
import com.wf.wflib.colony.api.GlyphidEggs;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** A row of pods, one egg each. Hatches fastest half full; an egg that comes due without power hatches for real. */
public class IncubatorMachine extends ReactorMachine implements DeskOwner {

    /** Indices of {@link #readout}. Percents but STATE and BUSY. */
    public static final int STATE = 0, PACE = 1, BUSY = 2, NEXT = 3;
    /** Values of STATE. */
    public static final int HATCHING = 0, OFF = 1, NO_EGGS = 2, NO_POWER = 3, FULL = 4, WEAK = 5;
    /** Indices of {@link #needles}. */
    public static final int PACE_DIAL = 0, FILL_DIAL = 1, NEXT_GLASS = 2, SWITCH = 3, GLOW = 4;
    private static final int PERIOD = 20, WHOLE = 1_000_000, VOICE_TICKS = 40;
    private static final double REACH = 24;

    /** Caste in each pod, empty = none. */
    @SaveField
    @SyncToClient
    private String castes = ",".repeat(IncubatorShape.MOST - 1);
    /** Millionths. */
    @SaveField
    @SyncToClient
    private int[] done = new int[IncubatorShape.MOST];
    @SaveField
    @SyncToClient
    private int pods = IncubatorShape.LEAST;
    /** Pods to keep full; 0 = half of them. */
    @SaveField
    @SyncToClient
    private int wanted;
    @SyncToClient
    private int[] readout = { NO_EGGS, 0, 0, 0 };
    private String parsed = "";
    private final ResourceLocation[] eggs = new ResourceLocation[IncubatorShape.MOST];
    private int shaped = IncubatorShape.LEAST;
    private boolean unpaid;
    /** EU/t until the next step. */
    private long draw;

    /** Client side. */
    public final Needles needles = new Needles();
    private int before, busiest;
    private float arm, armBefore;

    public IncubatorMachine(BlockEntityCreationInfo info) {
        super(info, IncubatorShape.slices(IncubatorShape.LEAST), "");
    }

    public int readout(int index) {
        return readout[index];
    }

    public int pods() {
        return pods;
    }

    public int wanted() {
        return wanted == 0 ? pods / 2 : Math.min(wanted, pods);
    }

    void setWanted(int next) {
        wanted = Mth.clamp(next, 1, pods);
        syncDataHolder.markClientSyncFieldDirty("wanted");
        setChanged();
    }

    /** Caste of the egg in a pod, null = empty. */
    @Nullable
    public ResourceLocation egg(int pod) {
        if (!parsed.equals(castes)) {
            parsed = castes;
            String[] names = castes.split(",", -1);
            for (int i = 0; i < eggs.length; i++) eggs[i] = names[i].isEmpty() ? null : ResourceLocation.parse(names[i]);
        }
        return eggs[pod];
    }

    private void put(int pod, @Nullable ResourceLocation caste) {
        String[] names = castes.split(",", -1);
        names[pod] = caste == null ? "" : caste.toString();
        castes = String.join(",", names);
        syncDataHolder.markClientSyncFieldDirty("castes");
        done = done.clone();
        done[pod] = 0;
        syncDataHolder.markClientSyncFieldDirty("done");
        setChanged();
    }

    /** 0 to 1. */
    public float done(int pod) {
        return done[pod] / (float) WHOLE;
    }

    /** For tests. */
    void ripen(int pod) {
        done[pod] = WHOLE;
    }

    /** Client side: pod the arm stands over, with fractions. */
    public float arm(float partialTick) {
        return Mth.lerp(partialTick, armBefore, arm);
    }

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
    }

    private void follow() {
        if (shaped == pods) return;
        shaped = pods;
        reshape(IncubatorShape.slices(pods));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        follow();
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote()) return;
        int bays = 0;
        while (getLevel().getBlockState(cell(bays + 1, 2, 1)).isAir()) bays++;
        int next = bays / 2;
        if (next == pods) return;
        for (int pod = next; pod < pods; pod++) if (egg(pod) != null) drop(pod);
        pods = next;
        follow();
        syncDataHolder.markClientSyncFieldDirty("pods");
    }

    private void drop(int pod) {
        Block.popResource(getLevel(), getBlockPos().relative(getFrontFacing()), GlyphidEggs.warm(egg(pod), false, getLevel().getGameTime()));
        put(pod, null);
    }

    /** Ground cell under the left half of a pod. */
    public BlockPos under(int pod) {
        return cell(1 + 2 * pod, 0, 1);
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (!hatches.consume(draw)) unpaid = true;
        if (getOffsetTimer() % PERIOD != 0) return;
        boolean weak = isWorkingEnabled() && !unpaid && load();
        int busy = 0;
        draw = 0;
        for (int pod = 0; pod < pods; pod++) {
            Broods.Brood brood = egg(pod) == null ? null : Broods.brood(egg(pod));
            if (brood == null) continue;
            busy++;
            if (isWorkingEnabled()) draw += brood.euPerTick();
        }
        double pace = HiveSim.hatching(busy, pods, GlyphidContent.ALONE.get(), GlyphidContent.PACKED.get()) * coolingFactor();
        boolean powered = isWorkingEnabled() && !unpaid;
        boolean full = busy > 0 && warm(level, powered ? pace : GlyphidContent.UNPOWERED_PACE.get(), powered);
        int[] next = { !isWorkingEnabled() ? OFF : busy == 0 ? weak ? WEAK : NO_EGGS : unpaid ? NO_POWER : full ? FULL : weak ? WEAK : HATCHING, busy == 0 ? 0 : (int) Math.round(100 * (powered ? pace : GlyphidContent.UNPOWERED_PACE.get())), busy, 0 };
        for (int pod = 0; pod < pods; pod++) next[NEXT] = Math.max(next[NEXT], Math.round(100 * done(pod)));
        unpaid = false;
        if (Arrays.equals(next, readout)) return;
        readout = next;
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    /** True if an egg waits that the energy hatches cannot carry. */
    private boolean load() {
        int busy = 0;
        long[] spare = { hatches.inputLimit() };
        for (int pod = 0; pod < pods; pod++) {
            Broods.Brood brood = egg(pod) == null ? null : Broods.brood(egg(pod));
            if (egg(pod) != null) busy++;
            if (brood != null) spare[0] -= brood.euPerTick();
        }
        for (int pod = 0; pod < pods && busy < wanted(); pod++) {
            if (egg(pod) != null) continue;
            ItemStack egg = hatches.take(stack -> Broods.brood(stack) != null && Broods.brood(stack).euPerTick() <= spare[0]);
            if (egg.isEmpty()) return hatches.filled(stack -> Broods.brood(stack) != null) > 0;
            spare[0] -= Broods.brood(egg).euPerTick();
            put(pod, GlyphidEggs.caste(egg));
            busy++;
        }
        return false;
    }

    /** True if a pod waits for room in the outputs. */
    private boolean warm(ServerLevel level, double pace, boolean powered) {
        boolean full = false;
        int[] after = done.clone();
        for (int pod = 0; pod < pods; pod++) {
            ResourceLocation caste = egg(pod);
            Broods.Brood brood = caste == null ? null : Broods.brood(caste);
            if (brood == null) continue;
            after[pod] = (int) Math.min(WHOLE, after[pod] + WHOLE * pace * PERIOD / 20 / brood.seconds());
            if (after[pod] < WHOLE) continue;
            if (powered && !deliver(brood)) {
                full = true;
                continue;
            }
            BlockPos front = under(pod).above().relative(getFrontFacing(), 2);
            if (!powered) GlyphidEggs.hatch(level, front, caste, level.getNearestPlayer(front.getX(), front.getY(), front.getZ(), REACH, true));
            voices.play(level, front, ColonyContent.GLYPHID_SPLAT.get(), VOICE_TICKS, 1);
            put(pod, null);
            after[pod] = 0;
        }
        if (!Arrays.equals(after, done)) {
            done = after;
            syncDataHolder.markClientSyncFieldDirty("done");
            setChanged();
        }
        return full;
    }

    private boolean deliver(Broods.Brood brood) {
        ItemStack made = brood.stack();
        if (!made.isEmpty() && !hatches.fits(made)) return false;
        if (brood.millibuckets() > 0 && hatches.space(brood.liquid(), brood.millibuckets()) < brood.millibuckets()) return false;
        if (!made.isEmpty()) hatches.give(made);
        if (brood.millibuckets() > 0) hatches.fill(brood.liquid(), brood.millibuckets());
        return true;
    }

    @Override
    protected boolean isReacting() {
        return readout[STATE] == HATCHING || readout[STATE] == WEAK && readout[BUSY] > 0;
    }

    @Override
    protected boolean inDanger() {
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {}

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        for (int pod = 0; pod < pods; pod++) if (egg(pod) != null) drop(pod);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        follow();
        int filled = 0;
        for (int pod = 0; pod < pods; pod++) if (egg(pod) != null) filled |= 1 << pod;
        if (filled != before) {
            busiest = 31 - Integer.numberOfLeadingZeros(filled ^ before);
            before = filled;
        }
        armBefore = arm;
        arm += Mth.clamp(Math.min(busiest, pods - 1) - arm, -0.06F, 0.06F);
        needles.move(readout[PACE] / 100F, readout[BUSY] / (float) pods, readout[NEXT] / 100F, isWorkingEnabled() ? 1 : 0, isReacting() ? 1 : 0);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(IncubatorDesk.build(this, syncManager)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}

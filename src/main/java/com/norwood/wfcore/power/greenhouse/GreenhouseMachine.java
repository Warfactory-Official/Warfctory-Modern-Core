package com.norwood.wfcore.power.greenhouse;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.climate.Site;
import com.norwood.wfcore.power.heat.DeskControl;
import com.norwood.wfcore.power.heat.DeskOwner;
import com.norwood.wfcore.power.heat.HeaterMachine;
import com.norwood.wfcore.power.heat.Needles;
import com.norwood.wfcore.power.solaris.Sun;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.SteamGrade;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Trays ride round past lamps and water. Every tray has its own crop and its own soil, which wears when the same kind follows itself. */
public class GreenhouseMachine extends ReactorMachine implements DeskOwner {

    public static final int TRAYS = 8;
    /** Indices of {@link #readout}. Percents but STATE, CELSIUS and AIR (0 plain, 1 exhaust gas, 2 carbon dioxide). */
    public static final int STATE = 0, PACE = 1, WARMTH = 2, AIR = 3, WATER = 4, CELSIUS = 5, LAMPS = 6, PLANTED = 7;
    /** Values of STATE. */
    public static final int GROWING = 0, OFF = 1, NOTHING_PLANTED = 2, DRY = 3, COLD = 4, NO_POWER = 5, FULL = 6, HOT = 7;
    /** Indices of {@link #needles}. */
    public static final int PACE_DIAL = 0, WATER_GLASS = 1, SWITCH = 2, WARM_DIAL = 3, SHINE = 4;
    private static final int PERIOD = 20, EXHAUST_PERIOD = 100, WHOLE = 1_000_000, UNPLANTED = -1;

    @SaveField
    final NotifiableItemStackHandler seeds;
    /** Item id of what grows, and how far, in millionths. */
    @SaveField
    @SyncToClient
    private int[] crops = new int[TRAYS];
    @SaveField
    @SyncToClient
    private int[] grown = new int[TRAYS];
    /** Fertility in millionths. */
    @SaveField
    @SyncToClient
    private int[] soil = filled(WHOLE);
    /** Kind of the last harvest. */
    @SaveField
    private int[] kinds = filled(UNPLANTED);
    @SyncToClient
    private int[] readout = { NOTHING_PLANTED, 0, 0, 0, 0, 0, 0, 0 };
    private boolean growing, exhaust, unpaid;
    /** EU/t until the next step; a whole step at once overruns LV hatches. */
    private long draw;

    /** Client side. */
    public final Needles needles = new Needles();
    private double ride, rideBefore;
    private float pace;

    public GreenhouseMachine(BlockEntityCreationInfo info) {
        super(info, GreenhouseShape.SLICES, GreenhouseShape.HIDDEN);
        seeds = attachTrait(new NotifiableItemStackHandler(TRAYS, IO.NONE, IO.NONE));
    }

    private static int[] filled(int value) {
        int[] all = new int[TRAYS];
        Arrays.fill(all, value);
        return all;
    }

    public int readout(int index) {
        return readout[index];
    }

    public Item crop(int tray) {
        return BuiltInRegistries.ITEM.byId(crops[tray]);
    }

    public boolean planted(int tray) {
        return crops[tray] != 0;
    }

    /** 0 to 1. */
    public float grown(int tray) {
        return grown[tray] / (float) WHOLE;
    }

    void ripen(int tray) {
        grown[tray] = WHOLE;
    }

    public float soil(int tray) {
        return soil[tray] / (float) WHOLE;
    }

    /** Way the trays went, in rounds. */
    public double ride(float partialTick) {
        return rideBefore + (ride - rideBefore) * partialTick;
    }

    /** Ground cell in the middle. */
    public BlockPos foot() {
        return cell(GreenhouseShape.MIDDLE, 0, GreenhouseShape.MIDDLE);
    }

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (!hatches.consume(draw)) unpaid = true;
        if (getOffsetTimer() % PERIOD != 0) return;
        int planted = 0;
        for (int tray = 0; tray < TRAYS; tray++) if (plant(tray)) planted++;
        int[] next = new int[readout.length];
        if (getOffsetTimer() % EXHAUST_PERIOD == 0) exhaust = Exhaust.near(level, foot(), GreenhouseContent.SMOKE_REACH.asInt());
        BlockPos sky = cell(GreenhouseShape.MIDDLE, GreenhouseShape.HIGH, GreenhouseShape.MIDDLE);
        double light = level.canSeeSky(sky) ? Sun.strength(level, sky) : 0;
        Site site = Site.at(level, getBlockPos());
        next[CELSIUS] = (int) Math.round(site.celsius());
        next[PLANTED] = planted;
        growing = false;
        draw = 0;
        next[STATE] = !isWorkingEnabled() ? OFF : planted == 0 ? NOTHING_PLANTED : grow(level, planted, light, site, next);
        next[WATER] = (int) Math.round(100 * hatches.filled(Fluids.WATER));
        unpaid = false;
        if (Arrays.equals(next, readout)) return;
        readout = next;
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    private int grow(ServerLevel level, int planted, double light, Site site, int[] next) {
        double lamps = GreenhouseContent.LAMPS.get() * (1 - light);
        draw = Math.round(GreenhouseContent.DRIVE.get() + lamps);
        if (unpaid) return NO_POWER;
        next[LAMPS] = (int) Math.round(100 * (1 - light));
        int water = (int) Math.round(PERIOD * planted * GreenhouseContent.WATER.get());
        if (hatches.available(Fluids.WATER) < water) return DRY;
        HeaterMachine bed = HeaterMachine.under(level, foot());
        double warmth = warmth(site, bed);
        next[WARMTH] = (int) Math.round(100 * warmth);
        if (warmth <= 0) return site.celsius() > GreenhouseContent.HOTTEST.get() ? HOT : COLD;
        hatches.drain(Fluids.WATER, water);
        int gas = (int) Math.round(PERIOD * GreenhouseContent.GAS.get());
        var dioxide = GTMaterials.CarbonDioxide.getFluid();
        next[AIR] = hatches.available(dioxide) >= gas ? 2 : exhaust ? 1 : 0;
        if (next[AIR] == 2) hatches.drain(dioxide, gas);
        double pace = warmth * coolingFactor() * (next[AIR] == 2 ? GreenhouseContent.GAS_GAIN.get() : next[AIR] == 1 ? GreenhouseContent.SMOKE_GAIN.get() : 1);
        next[PACE] = (int) Math.round(100 * pace);
        growing = true;
        boolean full = false;
        int[] after = grown.clone();
        for (int tray = 0; tray < TRAYS; tray++) {
            ReactorTuning.Fuel row = GreenhouseContent.TUNING.fuel(seeds.storage.getStackInSlot(tray));
            if (row == null) continue;
            after[tray] = (int) Math.min(WHOLE, after[tray] + WHOLE * pace * GrowthSim.soil(soil(tray)) * PERIOD / 20 / row.get(GreenhouseContent.SECONDS));
            if (after[tray] < WHOLE) continue;
            if (harvest(tray, row)) after[tray] = 0;
            else full = true;
        }
        if (!Arrays.equals(after, grown)) {
            grown = after;
            syncDataHolder.markClientSyncFieldDirty("grown");
        }
        return full ? FULL : GROWING;
    }

    /** What the air does not give comes from the bed below, then from steam. */
    private double warmth(Site site, @Nullable HeaterMachine bed) {
        double least = GreenhouseContent.COLDEST.get(), own = GrowthSim.warmth(site.celsius(), least, GreenhouseContent.HOTTEST.get());
        double need = PERIOD * GrowthSim.heating(site.celsius(), least, GreenhouseContent.HEATING.get());
        if (need <= 0) return own;
        double got = bed == null ? 0 : bed.drawHeat(need);
        if (got < need) got += hatches.drain(SteamGrade.LOW.fluid(), (int) Math.ceil((need - got) / SteamGrade.LOW.euPerMb)) * SteamGrade.LOW.euPerMb;
        return own + (1 - own) * Math.min(1, got / need);
    }

    /** False while the output buses have no room. */
    private boolean harvest(int tray, ReactorTuning.Fuel row) {
        ItemStack made = row.spentStack().copyWithCount((int) row.get(GreenhouseContent.YIELD));
        if (!hatches.fits(made)) return false;
        hatches.give(made);
        int kind = (int) row.get(GreenhouseContent.KIND);
        double fertility = GrowthSim.after(soil(tray), kinds[tray] == kind, GreenhouseContent.WORN.get(), GreenhouseContent.RESTED.get());
        kinds[tray] = kind;
        if (fertility < GreenhouseContent.FERTILISE_BELOW.get()) {
            ItemStack food = hatches.take(stack -> GreenhouseContent.FERTILISER.fuel(stack) != null);
            if (!food.isEmpty()) fertility = Math.min(1, fertility + GreenhouseContent.FERTILISER.fuel(food).get(GreenhouseContent.SOIL));
        }
        soil = soil.clone();
        soil[tray] = (int) Math.round(fertility * WHOLE);
        syncDataHolder.markClientSyncFieldDirty("soil");
        rotate(tray, kind);
        setChanged();
        return true;
    }

    /** Sows another kind if the input buses hold one; the old seed goes to the output. */
    private void rotate(int tray, int kind) {
        ItemStack old = seeds.storage.getStackInSlot(tray);
        if (!hatches.fits(old)) return;
        ItemStack other = hatches.take(stack -> {
            ReactorTuning.Fuel row = GreenhouseContent.TUNING.fuel(stack);
            return row != null && row.get(GreenhouseContent.KIND) != kind;
        });
        if (other.isEmpty()) return;
        hatches.give(old);
        seeds.storage.setStackInSlot(tray, other);
        plant(tray);
    }

    /** Whether something grows here; an empty tray takes a seed from the input buses. */
    private boolean plant(int tray) {
        ItemStack seed = seeds.storage.getStackInSlot(tray);
        if (seed.isEmpty() && isWorkingEnabled()) {
            seed = hatches.take(stack -> GreenhouseContent.TUNING.fuel(stack) != null);
            if (!seed.isEmpty()) seeds.storage.setStackInSlot(tray, seed);
        }
        int id = BuiltInRegistries.ITEM.getId(seed.getItem());
        if (id != crops[tray]) {
            crops = crops.clone();
            grown = grown.clone();
            crops[tray] = id;
            grown[tray] = 0;
            syncDataHolder.markClientSyncFieldDirty("crops");
            syncDataHolder.markClientSyncFieldDirty("grown");
        }
        return !seed.isEmpty();
    }

    @Override
    protected boolean isReacting() {
        return growing;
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
        for (int tray = 0; tray < TRAYS; tray++) Block.popResource(getLevel(), getBlockPos(), seeds.storage.getStackInSlot(tray));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        boolean turns = isFormed() && isWorkingEnabled() && readout[STATE] != NO_POWER && readout[STATE] != NOTHING_PLANTED;
        pace += ((turns ? 1 : 0) - pace) * 0.05F;
        rideBefore = ride;
        ride += pace / 1_200;
        needles.move(readout[PACE] / 150F, readout[WATER] / 100F, isWorkingEnabled() ? 1 : 0, readout[WARMTH] / 100F, readout[LAMPS] / 100F);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(GreenhouseDesk.build(this, syncManager)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}

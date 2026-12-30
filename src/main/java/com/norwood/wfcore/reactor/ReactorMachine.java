package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.BooleanSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.fluids.FluidType;

import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.norwood.wfcore.common.sound.Voices;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.screen.MachineScreens;
import com.norwood.wfcore.screen.ScreenFeed;
import com.norwood.wfcore.screen.ScreenSource;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Controller of a reactor multiblock. Heat is in EU: a reactor that holds {@code x} heat can boil {@code x} EU of steam. */
public abstract class ReactorMachine extends MultiblockControllerMachine implements IControllable, IMuiMachine {

    private static final int FRONT_PERIOD = 10;

    protected final ReactorHatches hatches = new ReactorHatches();

    @SaveField
    @SyncToClient
    private boolean workingEnabled = true;
    @Nullable
    private TickableSubscription tick;
    @Nullable
    private TickableSubscription breach;
    /** Server side. */
    @Nullable
    private ScreenSource screen;
    private boolean lost;
    private double steamCarry;
    private double waterCarry;

    private String[][] slices;
    private final String hidden;
    private int sideOrigin, upOrigin, backOrigin;
    private boolean masked;
    protected final Voices voices = new Voices();

    /**
     * @param slices {@code slices[back][up].charAt(side)}, side counted clockwise seen from the front; 'S' is the
     *               controller. The pattern must use {@code start(BACK, UP, RIGHT)}.
     * @param hidden characters whose blocks the model replaces: solid, not drawn while formed
     */
    protected ReactorMachine(BlockEntityCreationInfo info, String[][] slices, String hidden) {
        super(info);
        this.hidden = hidden;
        reshape(slices);
    }

    /** New {@code slices}, for structures of variable shape. Either side. */
    protected final void reshape(String[][] slices) {
        this.slices = slices;
        for (int back = 0; back < slices.length; back++) {
            for (int up = 0; up < slices[back].length; up++) {
                int side = slices[back][up].indexOf('S');
                if (side >= 0) {
                    sideOrigin = side;
                    upOrigin = up;
                    backOrigin = back;
                }
            }
        }
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    /** World position of a cell, in the indices of {@code slices}. */
    public final BlockPos cell(int side, int up, int back) {
        return getBlockPos().relative(getFrontFacing().getClockWise(), side - sideOrigin).above(up - upOrigin)
                .relative(getFrontFacing().getOpposite(), back - backOrigin);
    }

    /** World positions of every cell marked with one of {@code chars}. */
    public final List<BlockPos> cells(String chars) {
        List<BlockPos> found = new ArrayList<>();
        for (int back = 0; back < slices.length; back++) {
            for (int up = 0; up < slices[back].length; up++) {
                String row = slices[back][up];
                for (int side = 0; side < row.length(); side++) {
                    if (chars.indexOf(row.charAt(side)) >= 0) found.add(cell(side, up, back));
                }
            }
        }
        return found;
    }

    /** Test for the cells the structure fills; holds no reference to the machine, so any thread may keep it. */
    public final Predicate<BlockPos> footprint() {
        BlockPos origin = cell(0, 0, 0);
        Direction right = getFrontFacing().getClockWise(), behind = getFrontFacing().getOpposite();
        String[][] cells = slices;
        return pos -> {
            int x = pos.getX() - origin.getX(), up = pos.getY() - origin.getY(), z = pos.getZ() - origin.getZ();
            int side = x * right.getStepX() + z * right.getStepZ(), back = x * behind.getStepX() + z * behind.getStepZ();
            return back >= 0 && back < cells.length && up >= 0 && up < cells[back].length && side >= 0 &&
                    side < cells[back][up].length() && cells[back][up].charAt(side) != ' ';
        };
    }

    /** Bounds of the whole structure, for the renderer. */
    public final AABB structureBounds() {
        return AABB.encapsulatingFullBlocks(cell(0, 0, 0),
                cell(slices[0][0].length() - 1, slices[0].length - 1, slices.length - 1));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (masked != isFormed()) {
            masked = isFormed();
            if (masked) {
                RenderMaskManager.requestMask(getBlockPos(), () -> cells(hidden));
            } else {
                RenderMaskManager.requestUnmask(getBlockPos());
            }
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    /** One server tick of a formed reactor. Runs while switched off too: decay heat does not stop. */
    protected abstract void tickReactor(ServerLevel level);

    /** True while the core reacts; only then does maintenance wear. */
    protected abstract boolean isReacting();

    /** Whether the controller's front shows it running. */
    protected boolean showsRunning() {
        return isReacting();
    }

    /** Reactor lines of the display panel. */
    protected abstract void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed);

    /** True past the warning: taking the structure apart now loses the reactor instead of saving it. */
    protected abstract boolean inDanger();

    /** Switching off drops the control rods. */
    protected boolean scrams() {
        return false;
    }

    protected final void alarm(ServerLevel level, BlockPos at) {
        voices.play(level, at, WFSounds.PLANT_ALARM.get(), 80, 4);
    }

    /** Destroys the reactor. Called by {@link #lose} only. */
    protected abstract void melt(ServerLevel level);

    /** Ends the reactor: controller gone, then {@link #melt}. Nothing of this machine may run afterwards. */
    protected final void lose(ServerLevel level) {
        if (lost) return;
        lost = true;
        melt(level);
        level.removeBlock(getBlockPos(), false);
    }

    /** Makes {@link #lose} do nothing: another machine already destroys this one. */
    protected final void giveUp() {
        lost = true;
    }

    /** Puts the hatches of {@code machines} at this one's service in place of its own. */
    protected final void share(List<? extends ReactorMachine> machines) {
        hatches.collect(machines.stream().flatMap(machine -> machine.getParts().stream()).toList());
    }

    private void breached() {
        breach.unsubscribe();
        breach = null;
        if (isFormed()) return;
        if (inDanger() && getLevel() instanceof ServerLevel level) lose(level);
        else show(RecipeLogic.Status.IDLE);
    }

    @Override
    public void onMachineDestroyed() {
        if (inDanger() && getLevel() instanceof ServerLevel level) lose(level);
        super.onMachineDestroyed();
    }

    /** 1 with a sound plant, down a step per open maintenance problem. */
    protected final double coolingFactor() {
        return Math.max(0, 1 - ReactorContent.PROBLEM_COOLING_LOSS.get() * hatches.problems());
    }

    /**
     * Boils water from the input hatches into {@code grade}.
     *
     * @return heat removed, EU; below {@code heat} when water or steam room runs out.
     */
    protected final double boil(SteamGrade grade, double heat) {
        double wantSteam = heat / grade.euPerMb + steamCarry;
        int steam = hatches.space(grade.fluid(), (int) Math.min(wantSteam, Integer.MAX_VALUE));
        double waterPerSteam = grade.euPerMb / SteamGrade.EU_PER_WATER_MB;
        int needed = (int) Math.ceil(steam * waterPerSteam - waterCarry);
        if (needed > 0) {
            Fluid water = hatches.available(GTMaterials.DistilledWater.getFluid()) > 0 ?
                    GTMaterials.DistilledWater.getFluid() : Fluids.WATER;
            waterCarry += hatches.drain(water, needed);
            steam = Math.min(steam, (int) (waterCarry / waterPerSteam + 1e-9));
        }
        if (steam <= 0) {
            steamCarry = Math.min(wantSteam, 1);
            return 0;
        }
        hatches.fill(grade.fluid(), steam);
        waterCarry = Math.max(0, waterCarry - steam * waterPerSteam);
        double before = steamCarry;
        steamCarry = Math.min(wantSteam - steam, 1);
        return Math.max(0, Math.min(heat, (steam + steamCarry - before) * grade.euPerMb));
    }

    protected static int buckets(int count) {
        return count * FluidType.BUCKET_VOLUME;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        hatches.collect(getParts());
        if (!isRemote()) {
            if (screen == null) screen = MachineScreens.of(this);
            tick = subscribeServerTick(tick, this::runReactor);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        hatches.clear();
        if (tick != null) {
            tick.unsubscribe();
            tick = null;
            breach = subscribeServerTick(breach, this::breached);
        }
    }

    private void show(RecipeLogic.Status status) {
        if (getRenderState().getValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS) != status) {
            setRenderState(getRenderState().setValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS, status));
        }
    }

    private void runReactor() {
        if (!isFormed() || !(getLevel() instanceof ServerLevel level)) return;
        if (isReacting() && level.random.nextInt(ReactorContent.FAULT_INTERVAL.asInt()) == 0) {
            hatches.breakSomething();
        }
        if (getOffsetTimer() % FRONT_PERIOD == 0) {
            show(showsRunning() ? RecipeLogic.Status.WORKING : workingEnabled ? RecipeLogic.Status.IDLE : RecipeLogic.Status.SUSPEND);
        }
        if (screen != null) ScreenFeed.serve(level, getBlockPos(), screen);
        tickReactor(level);
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean enabled) {
        if (workingEnabled != enabled) {
            workingEnabled = enabled;
            if (!enabled && scrams() && isFormed() && getLevel() instanceof ServerLevel level) {
                voices.play(level, getBlockPos(), WFSounds.SCRAM.get(), 14, 2);
            }
            syncDataHolder.markClientSyncFieldDirty("workingEnabled");
        }
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        mainWidget.child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).margin(4, 2));
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = super.getWidgetsForDisplay(syncManager);
        BooleanSyncValue formed = syncManager.getOrCreateSyncHandler("isFormed", BooleanSyncValue.class,
                () -> new BooleanSyncValue(this::isFormed));
        widgets.add(WFMuiWidgets.unformedWarning(this, syncManager));
        addLines(widgets, syncManager, formed::getBoolValue);
        return widgets;
    }
}

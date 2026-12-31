package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.utils.GTUtil;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.screen.UISettings;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.BooleanSyncValue;
import com.norwood.wfcore.common.machine.ControllerFront;
import com.norwood.wfcore.common.machine.IWideRenderBoundsMachine;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.wf.combinedassault.rail.station.Loading;
import com.wf.combinedassault.rail.station.StationMachine;

/** Multiblock over the track with a model standing in for its machinery. */
public abstract class RailStationMachine extends MultiblockControllerMachine
                               implements IMuiMachine, IWideRenderBoundsMachine, StationMachine {

    private static final int FRONT = 20;

    /** Set by the client. */
    static Consumer<RailStationMachine> clientTick = machine -> {};
    static Consumer<RailStationMachine> clientGone = machine -> {};

    /** Along the track, then up from the track bed, then across it to the controller's side. */
    private final String[][] slices;
    private final String machinery;
    private final BlockPos controller;
    private final IO io;
    @SyncToClient
    CompoundTag shown = new CompoundTag();
    private CompoundTag seen = shown;
    @SyncToClient
    protected boolean powered = true;
    @SyncToClient
    protected int moved;
    @Nullable
    protected EnergyContainerList energy;
    @Nullable
    protected CombinedInvWrapper items;
    @Nullable
    private TickableSubscription ticking;

    /** {@code machinery}: letters the model stands in for; {@code io}: of the item buses. */
    protected RailStationMachine(BlockEntityCreationInfo info, String[][] slices, String machinery, IO io) {
        super(info);
        this.slices = slices;
        this.machinery = machinery;
        this.io = io;
        controller = find(slices);
    }

    static BlockPos find(String[][] slices) {
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                if (slices[z][y].indexOf('C') >= 0) {
                    return new BlockPos(slices[z][y].indexOf('C'), y, z);
                }
            }
        }
        throw new IllegalArgumentException("no controller");
    }

    protected abstract void work(int tier);

    protected boolean carHere() {
        return Loading.car(getLevel(), middle()) != null;
    }

    /** Lost its structure. */
    protected abstract void stop();

    protected abstract boolean takeChanged();

    protected abstract CompoundTag show();

    protected abstract void show(CompoundTag tag);

    protected abstract void tickModel();

    @Override
    public Direction lift() {
        return getFrontFacing();
    }

    @Override
    public boolean assembled() {
        return isFormed();
    }

    protected final BlockPos cell(int x, int y, int z) {
        return cell(getBlockPos(), getFrontFacing(), controller, x, y, z);
    }

    /** {@code controller}: its cell; {@code at}: where it stands. */
    static BlockPos cell(BlockPos at, Direction front, BlockPos controller, int x, int y, int z) {
        return at.relative(front, x - controller.getX()).above(y - controller.getY()).relative(front.getClockWise(), z - controller.getZ());
    }

    /** Column of the slices over the track. */
    protected int track() {
        return 3;
    }

    @Override
    public Vec3 middle() {
        return Vec3.atBottomCenterOf(cell(track(), 0, slices.length / 2));
    }

    public List<BlockPos> machinery() {
        return machinery(slices, machinery, getBlockPos(), getFrontFacing(), controller);
    }

    static List<BlockPos> machinery(String[][] slices, String machinery, BlockPos at, Direction front, BlockPos controller) {
        List<BlockPos> cells = new ArrayList<>();
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                for (int x = 0; x < slices[z][y].length(); x++) {
                    if (machinery.indexOf(slices[z][y].charAt(x)) >= 0) {
                        cells.add(cell(at, front, controller, x, y, z));
                    }
                }
            }
        }
        return cells;
    }

    @Override
    public AABB getRenderBounds() {
        return AABB.ofSize(middle().add(0, 5.5, 0), 14, 12, 14);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> hatches = new ArrayList<>();
        List<NotifiableItemStackHandler> buses = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.isValid(IO.IN)) {
                    handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                            .map(IEnergyContainer.class::cast).forEach(hatches::add);
                }
                if (handlers.isValid(io)) {
                    handlers.getCapability(ItemRecipeCapability.CAP).stream().filter(NotifiableItemStackHandler.class::isInstance)
                            .map(NotifiableItemStackHandler.class::cast).forEach(buses::add);
                }
            }
        }
        energy = new EnergyContainerList(hatches);
        items = new CombinedInvWrapper(buses.stream().map(bus -> bus.storage).toArray(IItemHandlerModifiable[]::new));
        if (!isRemote()) {
            // forms again without invalidating, e.g. on a swapped hatch
            ticking = subscribeServerTick(ticking, this::tickStation);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        energy = null;
        items = null;
        stop();
        send();
        ControllerFront.show(this, false, false);
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
    }

    private void tickStation() {
        int before = moved;
        boolean was = powered;
        work(Math.max(GTValues.LV, GTUtil.getTierByVoltage(energy.getInputVoltage())));
        if (powered != was) {
            syncDataHolder.markClientSyncFieldDirty("powered");
        }
        if (moved != before) {
            syncDataHolder.markClientSyncFieldDirty("moved");
        }
        if (getOffsetTimer() % FRONT == 0) {
            ControllerFront.show(this, carHere(), !powered);
        }
        send();
    }

    protected boolean stored(int tier, int ticks) {
        return energy.getEnergyStored() >= (long) GTValues.VA[tier] * ticks;
    }

    protected void spend(int tier, int ticks) {
        energy.removeEnergy((long) GTValues.VA[tier] * ticks);
    }

    private void send() {
        if (getLevel() != null && !isRemote() && takeChanged()) {
            shown = show();
            syncDataHolder.markClientSyncFieldDirty("shown");
        }
    }

    @Override
    public void clientTick() {
        super.clientTick();
        if (seen != shown) {
            seen = shown;
            show(shown);
        }
        tickModel();
        clientTick.accept(this);
    }

    /** Chunk packet may precede the first tick. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        shown = show();
        return super.getUpdateTag(lookup);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (isRemote()) {
            clientGone.accept(this);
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
        String key = "wfcore.gui." + getDefinition().getName() + ".";
        lines(widgets, key, formed::getBoolValue, syncManager);
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && !powered,
                () -> Component.translatable("wfcore.gui.rail_station.no_power")));
        return widgets;
    }

    protected void lines(List<IWidget> widgets, String key, BooleanSupplier formed, PanelSyncManager syncManager) {
        BooleanSyncValue wagon = syncManager.getOrCreateSyncHandler("wagon", BooleanSyncValue.class,
                () -> new BooleanSyncValue(this::carHere));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getAsBoolean() && !wagon.getBoolValue(),
                () -> Component.translatable(key + "no_wagon")));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getAsBoolean() && wagon.getBoolValue() && moved == 0 && powered,
                () -> Component.translatable(key + "idle")));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getAsBoolean() && moved > 0,
                () -> Component.translatable(key + "moving", moved)));
    }
}

package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import com.norwood.wfcore.common.machine.IWideRenderBoundsMachine;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.wf.combinedassault.rail.station.Loading;

/** Items from the input buses into the wagon standing under the chute; the pour itself is {@link Loading}. */
public class RailLoaderMachine extends MultiblockControllerMachine
                               implements IMuiMachine, IWideRenderBoundsMachine, Loading.Machine {

    /** Along the track, then up from the track bed, then across it to the controller's side. */
    static final String[][] SLICES = {
            {"S     S", "F     F", "F     F", "F     F", "F     F", "F     F", "F     F", "SSSSSSS", "       ", "BBBBBB ", "BBBBBB "},
            {"S     S", "      G", "       ", "F     F", "       ", "       ", "F     F", "SSGGGSS", "  BBB  ", "B    B ", "B    B "},
            {"S     S", "      G", "      P", "F     P", "      P", "      P", "F     P", "SSGPGSP", "  B B P", "B    BP", "B    BP"},
            {"S     S", "      S", "      C", "F     F", "       ", "       ", "F     F", "SSGGGSS", "  BBB  ", "B    B ", "B    B "},
            {"S     S", "F     F", "F     F", "F     F", "F     F", "F     F", "F     F", "SSSSSSS", "       ", "BBBBBB ", "BBBBBB "}
    };
    /** Blocks the model stands in for. */
    private static final String MACHINERY = "GPB";
    private static final int CONTROLLER_X = 6, CONTROLLER_Y = 2, CONTROLLER_Z = 3;
    /** Items per {@link Loading#INTERVAL} at LV, doubled per tier. */
    static final int LV_BATCH = 64;

    /** Set by the client. */
    static Consumer<RailLoaderMachine> clientTick = machine -> {};
    static Consumer<RailLoaderMachine> clientGone = machine -> {};

    private final Loading loading = new Loading();
    @SyncToClient
    private CompoundTag chute = new CompoundTag();
    private CompoundTag seen = chute;
    @SyncToClient
    private boolean powered = true;
    @SyncToClient
    private int moved;
    @Nullable
    private EnergyContainerList energy;
    @Nullable
    private CombinedInvWrapper items;
    @Nullable
    private TickableSubscription ticking;

    public RailLoaderMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public Loading loading() {
        return loading;
    }

    @Override
    public Direction lift() {
        return getFrontFacing();
    }

    @Override
    public boolean assembled() {
        return isFormed();
    }

    private BlockPos cell(int x, int y, int z) {
        return getBlockPos().relative(lift(), x - CONTROLLER_X).above(y - CONTROLLER_Y).relative(lift().getClockWise(), z - CONTROLLER_Z);
    }

    @Override
    public Vec3 middle() {
        return Vec3.atBottomCenterOf(cell(3, 0, 2));
    }

    public List<BlockPos> machinery() {
        List<BlockPos> cells = new ArrayList<>();
        for (int z = 0; z < SLICES.length; z++) {
            for (int y = 0; y < SLICES[z].length; y++) {
                for (int x = 0; x < SLICES[z][y].length(); x++) {
                    if (MACHINERY.indexOf(SLICES[z][y].charAt(x)) >= 0) {
                        cells.add(cell(x, y, z));
                    }
                }
            }
        }
        return cells;
    }

    @Override
    public AABB getRenderBounds() {
        return AABB.ofSize(middle().add(0, 5.5, 0), 9, 12, 9);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> hatches = new ArrayList<>();
        List<NotifiableItemStackHandler> buses = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (!handlers.isValid(IO.IN)) {
                    continue;
                }
                handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                        .map(IEnergyContainer.class::cast).forEach(hatches::add);
                handlers.getCapability(ItemRecipeCapability.CAP).stream().filter(NotifiableItemStackHandler.class::isInstance)
                        .map(NotifiableItemStackHandler.class::cast).forEach(buses::add);
            }
        }
        energy = new EnergyContainerList(hatches);
        items = new CombinedInvWrapper(buses.stream().map(bus -> bus.storage).toArray(IItemHandlerModifiable[]::new));
        if (!isRemote()) {
            ticking = subscribeServerTick(this::tickLoader);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        energy = null;
        items = null;
        loading.shut();
        send();
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
    }

    private void tickLoader() {
        loading.tick(getLevel(), middle());
        if (getOffsetTimer() % Loading.INTERVAL != 0) {
            return;
        }
        int tier = Math.max(GTValues.LV, GTUtil.getTierByVoltage(energy.getInputVoltage()));
        long cost = (long) GTValues.VA[tier] * Loading.INTERVAL;
        boolean enough = energy.getEnergyStored() >= cost;
        int before = moved;
        if (enough) {
            moved = loading.work(getLevel(), middle(), items, LV_BATCH << (tier - GTValues.LV));
            if (moved > 0) {
                energy.removeEnergy(cost);
            }
        } else {
            moved = 0;
            loading.shut();
        }
        if (powered != enough) {
            powered = enough;
            syncDataHolder.markClientSyncFieldDirty("powered");
        }
        if (moved != before) {
            syncDataHolder.markClientSyncFieldDirty("moved");
        }
        send();
    }

    private void send() {
        if (getLevel() != null && !isRemote() && loading.takeChanged()) {
            chute = loading.save(getLevel().registryAccess());
            syncDataHolder.markClientSyncFieldDirty("chute");
        }
    }

    @Override
    public void clientTick() {
        super.clientTick();
        if (seen != chute) {
            seen = chute;
            loading.load(chute, getLevel().registryAccess());
        }
        loading.tick(getLevel(), middle());
        clientTick.accept(this);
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
        BooleanSyncValue wagon = syncManager.getOrCreateSyncHandler("wagon", BooleanSyncValue.class,
                () -> new BooleanSyncValue(() -> Loading.car(getLevel(), middle()) != null));
        widgets.add(WFMuiWidgets.unformedWarning(this, syncManager));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && !wagon.getBoolValue(),
                () -> Component.translatable("wfcore.gui.rail_loader.no_wagon")));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && wagon.getBoolValue() && moved == 0 && powered,
                () -> Component.translatable("wfcore.gui.rail_loader.idle")));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && moved > 0,
                () -> Component.translatable("wfcore.gui.rail_loader.loading", moved * 20 / Loading.INTERVAL)));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && !powered,
                () -> Component.translatable("wfcore.gui.rail_loader.no_power")));
        return widgets;
    }
}

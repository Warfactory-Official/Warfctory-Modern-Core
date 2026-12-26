package com.norwood.wfcore.integration.combinedassault.rail;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.BooleanSyncValue;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.layout.Flow;

import com.norwood.wfcore.common.item.PackagedVehicleItem;
import com.norwood.wfcore.common.machine.AbstractVehicleFactoryMachine;
import com.norwood.wfcore.common.machine.IWideRenderBoundsMachine;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.wf.combinedassault.rail.RailLevel;
import com.wf.combinedassault.rail.RailTraffic;
import com.wf.combinedassault.rail.station.Hoisting;
import com.wf.combinedassault.rail.station.Mending;
import org.jetbrains.annotations.Nullable;

/** Hall over two tracks: builds cars on the first, repairs on the second, carries between them. */
public class RailShopMachine extends AbstractVehicleFactoryMachine
                             implements IWideRenderBoundsMachine, Hoisting.Machine, Mending.Machine {

    /** Set by the client. */
    static Consumer<RailShopMachine> clientTick = machine -> {};
    static Consumer<RailShopMachine> clientGone = machine -> {};

    private static final int HALF = 10;
    /** Index of the first track across the slices: x from the wall opposite the controller. */
    private static final int TRACK = 11;
    /** Ticks before the end at which the body comes down. */
    static final int LOWERING = 150;
    /** Share of the full speed on the hand chain. */
    private static final float BY_HAND = 0.25F;
    private static final int LOOK = 20, RESEND = 10;
    private static final double NEAR = 1;

    static final String[][] SLICES = slices();
    private static final BlockPos CONTROLLER = RailStationMachine.find(SLICES);

    @SaveField
    private final Hoisting hoisting = new Hoisting();
    private final Mending mending = new Mending();
    @SyncToClient
    CompoundTag shown = new CompoundTag();
    private CompoundTag seen = shown;
    private volatile boolean track;
    private boolean open;
    private boolean stocked;
    @Nullable
    private ResourceLocation building;
    /** Client; GregTech keeps the duration to the server. */
    private int progress, duration;
    @Nullable
    Object fx;

    public RailShopMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** 'P', 'G': bridges, drawn by the hoists. */
    private static String[][] slices() {
        String[][] slices = new String[2 * HALF + 1][];
        for (int k = 0; k < slices.length; k++) {
            int z = k - HALF, near = Math.floorMod(z, 5);
            boolean end = Math.abs(z) == HALF, post = near == 0;
            char[][] rows = new char[14][16];
            for (char[] row : rows) {
                Arrays.fill(row, ' ');
            }
            for (int side = 0; side <= 15; side += 15) {
                int in = side == 0 ? 1 : -1;
                rows[0][side] = 'S';
                rows[11][side] = 'T';
                rows[6][side] = 'F';
                for (int y = 1; y <= 10; y++) {
                    if (post || y == 10 && (near == 1 || near == 4)) {
                        rows[y][side] = 'F';
                    }
                }
                if (end) {
                    rows[12][side] = 'T';
                    rows[12][side + in] = 'F';
                }
            }
            if (end) {
                Arrays.fill(rows[13], 'T');
            }
            for (int deck = 1; deck <= 7; deck += 6) {
                if (Math.abs(z) <= 7) {
                    rows[2][deck] = 'V';
                }
                if (post && !end) {
                    rows[0][deck] = 'T';
                    rows[1][deck] = 'F';
                }
            }
            if (Math.abs(z) <= 1) {
                rows[1][15] = 'T';
                rows[2][15] = z == 0 ? 'C' : 'T';
            }
            int bridge = Math.abs(Math.abs(z) - 6);
            if (bridge == 1) {
                Arrays.fill(rows[12], 'P');
            } else if (bridge == 0) {
                rows[12][0] = rows[12][15] = rows[12][TRACK] = rows[13][TRACK] = 'G';
            }
            slices[k] = Arrays.stream(rows).map(String::new).toArray(String[]::new);
        }
        return slices;
    }

    @Override
    public Hoisting hoisting() {
        return hoisting;
    }

    @Override
    public Mending mending() {
        return mending;
    }

    /** Towards the second track, away from the controller. */
    @Override
    public Direction lift() {
        return getFrontFacing().getOpposite();
    }

    @Override
    public boolean assembled() {
        return isFormed();
    }

    @Override
    public Vec3 middle() {
        return Vec3.atBottomCenterOf(RailStationMachine.cell(getBlockPos(), getFrontFacing(), CONTROLLER, TRACK, 0, HALF));
    }

    List<BlockPos> machinery() {
        return RailStationMachine.machinery(SLICES, "PG", getBlockPos(), getFrontFacing(), CONTROLLER);
    }

    @Override
    public BlockPos getSpawnPos() {
        return BlockPos.containing(middle());
    }

    @Override
    public float getSpawnYaw() {
        return lift().getClockWise().toYRot();
    }

    @Override
    public AABB getClearanceBox() {
        Vec3 at = middle(), along = Vec3.atLowerCornerOf(lift().getClockWise().getNormal()).scale(HALF - 1);
        return new AABB(at.subtract(along), at.add(along)).inflate(2, 0, 2).expandTowards(0, 5, 0);
    }

    @Override
    public AABB getRenderBounds() {
        return AABB.ofSize(middle().add(0, 8, 0), 34, 18, 34);
    }

    @Nullable
    static ResourceLocation product(@Nullable GTRecipe recipe) {
        if (recipe != null) {
            for (ItemStack out : RecipeHelper.getOutputItems(recipe)) {
                ResourceLocation id = PackagedVehicleItem.getVehicleId(out);
                if (id != null) {
                    return id;
                }
            }
        }
        return null;
    }

    /** What is being built, on both sides. */
    @Nullable
    ResourceLocation building() {
        return building;
    }

    /** Client: ticks into the recipe, as last heard. */
    int progress() {
        return progress;
    }

    int duration() {
        return duration;
    }

    @Nullable
    private String refusal() {
        return !track ? "no_track" : Hoisting.car(getLevel(), middle(), lift(), 0) != null ? "track_taken" : hoisting.busy() ? "hoists_busy" : null;
    }

    @Override
    public boolean beforeWorking(@Nullable GTRecipe recipe) {
        String refusal = vehicleOutput.getStackInSlot(0).isEmpty() ? refusal() : "track_taken";
        if (refusal != null) {
            open = false;
            RecipeLogic.putFailureReason(this, recipe, Component.translatable("wfcore.gui.rail_shop." + refusal));
            return false;
        }
        return super.beforeWorking(recipe);
    }

    @Override
    public boolean isDeployBlocked(@Nullable GTRecipe recipe) {
        return product(recipe) != null && (!hoisting.landed() || Hoisting.car(getLevel(), middle(), lift(), 0) != null);
    }

    @Override
    protected boolean deploy(ServerLevel level, BlockPos pos, ItemStack vehicle) {
        if (Hoisting.car(level, middle(), lift(), 0) != null || !VehicleGate.summon(level, pos, getSpawnYaw(), PackagedVehicleItem.getVehicleId(vehicle))) {
            return false;
        }
        hoisting.built();
        return true;
    }

    /** Every server tick while formed. */
    @Override
    protected void tryDeploy() {
        super.tryDeploy();
        ServerLevel level = (ServerLevel) getLevel();
        Vec3 middle = middle();
        RecipeLogic logic = getRecipeLogic();
        ResourceLocation id = logic.isIdle() ? null : product(logic.getLastUnrolledRecipe());
        boolean turned = !Objects.equals(id, building);
        building = id;
        if (id != null) {
            AABB size = VehicleGate.footprint(id, getSpawnPos(), 0, 1);
            hoisting.build(Math.max(size.getXsize(), size.getZsize()), logic.getProgress() >= logic.getDuration() - LOWERING);
        }
        if (level.getGameTime() % LOOK == 0) {
            RailTraffic.of(level).ask(rail -> track = rail.map().nearest(middle.x, middle.y, middle.z, NEAR) != null);
            stocked = plate(true);
            boolean now = logic.isIdle() && refusal() == null;
            if (now && !open) {
                logic.markLastRecipeDirty();
                logic.updateTickSubscription();
            }
            open = now;
        }
        boolean powered = powered();
        hoisting.tick(level, middle, lift(), id != null || powered ? 1 : BY_HAND);
        if (mending.tick(level, middle, lift(), powered && stocked)) {
            stocked = plate(false);
        }
        if (powered && (id == null && hoisting.moving() || mending.working())) {
            energyContainer.removeEnergy(GTValues.VA[GTValues.LV]);
        }
        if (hoisting.moving()) {
            setChanged();
        }
        if (turned | hoisting.takeChanged() | mending.takeChanged() | id != null && logic.getProgress() % RESEND == 0) {
            setChanged();
            shown = look();
            syncDataHolder.markClientSyncFieldDirty("shown");
        }
    }

    private boolean powered() {
        if (energyContainer == null) {
            energyContainer = getEnergyContainer();
        }
        return energyContainer.getEnergyStored() >= GTValues.VA[GTValues.LV];
    }

    /** One out of the input buses. */
    private boolean plate(boolean simulate) {
        for (var handler : getCapabilitiesFlat(IO.IN, ItemRecipeCapability.CAP)) {
            if (handler instanceof NotifiableItemStackHandler bus) {
                for (int slot = 0; slot < bus.storage.getSlots(); slot++) {
                    if (bus.storage.getStackInSlot(slot).is(Mending.PLATES) && !bus.storage.extractItem(slot, 1, simulate).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void clientTick() {
        super.clientTick();
        if (seen != shown) {
            seen = shown;
            hoisting.load(shown, Hoisting.SLACK);
            mending.show(shown.getBoolean("mending"));
            building = shown.contains("building") ? ResourceLocation.parse(shown.getString("building")) : null;
            progress = shown.getInt("progress");
            duration = shown.getInt("duration");
        }
        hoisting.tickClient(getLevel(), middle());
        clientTick.accept(this);
    }

    /** Chunk packet may precede the first tick. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        shown = look();
        return super.getUpdateTag(lookup);
    }

    private CompoundTag look() {
        CompoundTag tag = hoisting.save();
        tag.putBoolean("mending", mending.working());
        if (building != null) {
            tag.putString("building", building.toString());
            tag.putInt("progress", getRecipeLogic().getProgress());
            tag.putInt("duration", getRecipeLogic().getDuration());
        }
        return tag;
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (isRemote()) {
            clientGone.accept(this);
        }
    }

    private void shift(Player player) {
        if (!isFormed()) {
            return;
        }
        ServerLevel level = (ServerLevel) getLevel();
        hoisting.shift(level, middle(), lift(), Hoisting.nearer(level, middle(), lift(), player.position()), refusal -> {
            if (refusal != Hoisting.Refusal.NONE) {
                player.displayClientMessage(refusal.text(), true);
            }
        });
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(Flow.column().coverChildren().childPadding(2).margin(4, 2)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)))
                .child(new ButtonWidget<>().size(172, 18)
                        .background(GTGuiTextures.BUTTON)
                        .overlay(Text.lang("wfcore.gui.rail_shop.shift"))
                        .syncHandler(new InteractionSyncHandler().setOnMousePressed(button -> {
                            if (!guiData.getPlayer().level().isClientSide) {
                                shift(guiData.getPlayer());
                            }
                        }))));
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = super.getWidgetsForDisplay(syncManager);
        BooleanSyncValue formed = syncManager.getOrCreateSyncHandler("isFormed", BooleanSyncValue.class, () -> new BooleanSyncValue(this::isFormed));
        line(widgets, formed::getBoolValue, syncManager, "no_track", () -> !track);
        line(widgets, formed::getBoolValue, syncManager, "moving", () -> hoisting.busy() && hoisting.step() != Hoisting.Step.BUILD);
        line(widgets, formed::getBoolValue, syncManager, "mending", mending::working);
        return widgets;
    }

    private static void line(List<IWidget> widgets, BooleanSupplier formed, PanelSyncManager syncManager, String key, BooleanSupplier when) {
        BooleanSyncValue value = syncManager.getOrCreateSyncHandler("shop_" + key.toLowerCase(Locale.ROOT), BooleanSyncValue.class, () -> new BooleanSyncValue(when));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getAsBoolean() && value.getBoolValue(), () -> Component.translatable("wfcore.gui.rail_shop." + key)));
    }
}

package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import org.jetbrains.annotations.Nullable;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.drawable.GuiTextures;
import brachy.modularui.drawable.Icon;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.BooleanSyncValue;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.StringSyncValue;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.ListWidget;
import brachy.modularui.widgets.layout.Flow;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.textfield.TextFieldWidget;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.norwood.wfcore.client.render.gltf.IAnimatedMachine;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.wflib.drone.api.DroneBattery;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.recon.api.ReconOwners;

/** Hangar of real drones, flown on charge bought with EU: paid full at launch, what is left refunded on landing. */
public abstract class DroneBaseMachine extends MultiblockControllerMachine implements IMuiMachine, IAnimatedMachine {

    static final int HANGAR = 8;
    static final long EU_PER_CHARGE = 4;
    static final long CAPACITY = 16 * EU_PER_CHARGE * (long) DroneBattery.DEFAULT_CAPACITY;
    private static final int STOCK_INTERVAL = 20;

    /** Along the front's clockwise, then up, then back to front. */
    private final String[][] slices;
    private final String machinery;
    private final BlockPos controller;

    @SaveField
    protected final NotifiableItemStackHandler hangar;
    @SaveField
    private long stored;
    @SyncToClient
    private boolean busy;
    protected String note = "";
    @Nullable
    private EnergyContainerList energy;
    protected List<BusContainer> inputs = List.of();
    protected List<BusContainer> outputs = List.of();
    @Nullable
    private TickableSubscription ticking;

    protected DroneBaseMachine(BlockEntityCreationInfo info, String[][] slices, String machinery) {
        super(info);
        this.slices = slices;
        this.machinery = machinery;
        this.controller = find(slices);
        this.hangar = attachTrait(new NotifiableItemStackHandler(HANGAR, IO.NONE).setFilter(DroneItems::is));
    }

    private static BlockPos find(String[][] slices) {
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                int x = slices[z][y].indexOf('C');
                if (x >= 0) {
                    return new BlockPos(x, y, z);
                }
            }
        }
        throw new IllegalArgumentException("no controller");
    }

    protected abstract void tickBase(ServerLevel level);

    /** Drives the model. */
    protected abstract boolean working(ServerLevel level);

    protected abstract void stop(ServerLevel level);

    protected abstract void controls(Flow column, PosGuiData data, PanelSyncManager sync);

    protected abstract void status(List<Component> lines, ServerLevel level);

    protected final BlockPos cell(int x, int y, int z) {
        Direction front = getFrontFacing();
        return getBlockPos().relative(front, x - controller.getX()).above(y - controller.getY())
                .relative(front.getClockWise(), z - controller.getZ());
    }

    @Nullable
    protected final UUID owner() {
        return ReconOwners.owningAt((ServerLevel) getLevel(), getBlockPos());
    }

    long stored() {
        return stored;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> hatches = new ArrayList<>();
        List<BusContainer> in = new ArrayList<>(), out = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.isValid(IO.IN)) {
                    handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                            .map(IEnergyContainer.class::cast).forEach(hatches::add);
                }
                for (var handler : handlers.getCapability(ItemRecipeCapability.CAP)) {
                    if (handler instanceof NotifiableItemStackHandler bus && bus.handlerIO != IO.NONE) {
                        boolean takes = bus.handlerIO == IO.OUT;
                        (takes ? out : in).add(new BusContainer(bus.storage, takes));
                    }
                }
            }
        }
        energy = new EnergyContainerList(hatches);
        inputs = List.copyOf(in);
        outputs = List.copyOf(out);
        if (!isRemote()) {
            ticking = subscribeServerTick(ticking, this::tickServer);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        energy = null;
        inputs = List.of();
        outputs = List.of();
        if (getLevel() instanceof ServerLevel level) {
            stop(level);
        }
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (getLevel() instanceof ServerLevel level) {
            stop(level);
        }
    }

    private void tickServer() {
        ServerLevel level = (ServerLevel) getLevel();
        long in = Math.min(energy.getEnergyStored(), CAPACITY - stored);
        if (in > 0) {
            energy.removeEnergy(in);
            stored += in;
            setChanged();
        }
        if (getOffsetTimer() % STOCK_INTERVAL == 0) {
            restock();
        }
        tickBase(level);
        boolean now = working(level);
        if (now != busy) {
            busy = now;
            syncDataHolder.markClientSyncFieldDirty("busy");
        }
    }

    /** Drones on the input bus move into the hangar. */
    private void restock() {
        for (BusContainer bus : inputs) {
            for (int i = 0; i < bus.getContainerSize(); i++) {
                ItemStack there = bus.getItem(i);
                if (DroneItems.is(there)) {
                    ItemStack left = ItemHandlerHelper.insertItem(hangar.storage, there.copy(), false);
                    if (left.getCount() != there.getCount()) {
                        bus.setItem(i, left);
                    }
                }
            }
        }
    }

    protected final int drones() {
        int count = 0;
        for (int i = 0; i < HANGAR; i++) {
            count += hangar.getStackInSlot(i).getCount();
        }
        return count;
    }

    /** What the stored charge puts in the air. */
    protected final int flyable() {
        return (int) Math.min(drones(), stored / cost());
    }

    private static long cost() {
        return EU_PER_CHARGE * (long) DroneBattery.DEFAULT_CAPACITY;
    }

    /** Up to {@code count} of one model, on {@code mission}. Nothing leaves the hangar before {@link #pay}. */
    protected final int crew(DroneMission mission, int count) {
        List<CompoundTag> stock = new ArrayList<>();
        ResourceLocation model = null;
        for (int i = 0; i < HANGAR; i++) {
            ItemStack there = hangar.getStackInSlot(i);
            ResourceLocation its = DroneItems.model(there);
            if (its == null || model != null && !model.equals(its)) {
                continue;
            }
            model = its;
            for (int k = 0; k < there.getCount() && stock.size() < count; k++) {
                stock.add((CompoundTag) there.copyWithCount(1).save(getLevel().registryAccess()));
            }
        }
        if (model != null) {
            mission.modelId = model;
        }
        mission.count = Math.max(1, stock.size());
        mission.stock = List.copyOf(stock);
        return stock.size();
    }

    /** Takes what {@link #crew} promised. */
    protected final void pay(DroneMission mission) {
        int left = mission.stock.size();
        for (int i = 0; i < HANGAR && left > 0; i++) {
            if (mission.modelId.equals(DroneItems.model(hangar.getStackInSlot(i)))) {
                left -= hangar.storage.extractItem(i, left, false).getCount();
            }
        }
        stored -= cost() * mission.stock.size();
        setChanged();
    }

    /** Load to the output bus, drone to the hangar, charge back to the store. Discards {@code drone}. */
    protected final void dock(DroneEntity drone) {
        stored = Math.min(CAPACITY, stored + (long) drone.battery().charge() * EU_PER_CHARGE);
        if (drone.hold().hasCargo()) {
            drone.hold().unloadTo(outputs);
        }
        for (ItemStack stack : drone.pack()) {
            ItemStack left = DroneItems.is(stack) ? ItemHandlerHelper.insertItem(hangar.storage, stack, false) : stack;
            for (BusContainer bus : outputs) {
                left = store(bus.items(), left);
            }
            if (!left.isEmpty()) {
                Containers.dropItemStack(getLevel(), drone.getX(), drone.getY(), drone.getZ(), left);
            }
        }
        setChanged();
    }

    /** Export buses refuse {@code insertItem}. */
    private static ItemStack store(IItemHandlerModifiable items, ItemStack stack) {
        for (int i = 0; i < items.getSlots() && !stack.isEmpty(); i++) {
            ItemStack there = items.getStackInSlot(i);
            if (there.isEmpty() || ItemStack.isSameItemSameComponents(there, stack)) {
                int fits = Math.min(stack.getCount(), stack.getMaxStackSize() - there.getCount());
                if (fits > 0) {
                    items.setStackInSlot(i, stack.copyWithCount(there.getCount() + fits));
                    stack = stack.copyWithCount(stack.getCount() - fits);
                }
            }
        }
        return stack;
    }

    protected final List<Container> containers() {
        List<Container> all = new ArrayList<>(inputs);
        all.addAll(outputs);
        return all;
    }

    protected final void sound(SoundEvent sound, Vec3 at) {
        getLevel().playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1, 1);
    }

    protected final void refuse(String why) {
        note = why;
        sound(WFSounds.DRONE_REFUSED.get(), Vec3.atCenterOf(getBlockPos()));
    }

    /** Client. */
    protected final void local(SoundEvent sound, Vec3 at) {
        getLevel().playLocalSound(at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1, 1, false);
    }

    protected final boolean busy() {
        return busy && isFormed() && !isRemoved();
    }

    //////////////////// model ////////////////////

    @Override
    public boolean shouldRenderModel() {
        return isFormed();
    }

    @Override
    public String getAnimState() {
        return busy ? "work" : "idle";
    }

    @Override
    public Vec3 getModelTransform() {
        return new Vec3(0.5, 0, 0.5);
    }

    @Override
    public Collection<BlockPos> getHiddenBlocks() {
        List<BlockPos> cells = new ArrayList<>();
        for (int z = 0; z < slices.length; z++) {
            for (int y = 0; y < slices[z].length; y++) {
                for (int x = 0; x < slices[z][y].length(); x++) {
                    if (machinery.indexOf(slices[z][y].charAt(x)) >= 0) {
                        cells.add(cell(x, y, z));
                    }
                }
            }
        }
        return cells;
    }

    //////////////////// screen ////////////////////

    private static final int WIDTH = WFMuiWidgets.TEXT_PANEL_WIDTH;
    private static final int BOX = 66;
    protected static final int ROW = 16;
    private static final int LINES = 6;

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData data, PanelSyncManager sync, UISettings settings) {
        ListWidget<IWidget, ?> list = new ListWidget<>();
        list.width(WIDTH - 6).height(BOX - 6).childSeparator(Icon.EMPTY_2PX).collapseDisabledChildren();
        list.children(getWidgetsForDisplay(sync));
        Flow column = Flow.column().coverChildren().childPadding(2).margin(4, 2)
                .child(new ParentWidget<>().size(WIDTH, BOX).background(GuiTextures.DISPLAY)
                        .child(list.left(3).top(3)));
        Flow slots = Flow.row().coverChildren();
        for (int i = 0; i < HANGAR; i++) {
            slots.child(new ItemSlot().slot(new ModularSlot(hangar.storage, i).slotGroup("hangar")).background(GTGuiTextures.SLOT));
        }
        sync.registerSlotGroup("hangar", HANGAR);
        column.child(slots);
        controls(column, data, sync);
        mainWidget.child(column);
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager sync) {
        List<IWidget> widgets = super.getWidgetsForDisplay(sync);
        widgets.add(WFMuiWidgets.unformedWarning(this, sync));
        BooleanSyncValue formed = sync.getOrCreateSyncHandler("isFormed", BooleanSyncValue.class,
                () -> new BooleanSyncValue(this::isFormed));
        for (int i = 0; i < LINES; i++) {
            int line = i;
            StringSyncValue text = sync.getOrCreateSyncHandler("line" + i, StringSyncValue.class,
                    () -> new StringSyncValue(() -> line(line)));
            widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && !text.getStringValue().isEmpty(),
                    () -> text.getStringValue() == null || text.getStringValue().isEmpty() ? Component.empty()
                            : Component.Serializer.fromJson(text.getStringValue(), getLevel().registryAccess())));
        }
        return widgets;
    }

    /** Server; components as JSON, so that the client's language applies. */
    private String line(int index) {
        if (!(getLevel() instanceof ServerLevel level) || !isFormed()) {
            return "";
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("wfcore.gui.drone_base.hangar", drones(), flyable()));
        lines.add(Component.translatable("wfcore.gui.drone_base.stored", FormattingUtil.formatNumbers(stored),
                FormattingUtil.formatNumbers(CAPACITY)));
        status(lines, level);
        if (!note.isEmpty()) {
            lines.add(Component.literal(note).withStyle(ChatFormatting.GOLD));
        }
        return index < lines.size() ? Component.Serializer.toJson(Component.empty().withStyle(ChatFormatting.WHITE).append(lines.get(index)),
                level.registryAccess()) : "";
    }

    protected static Flow row() {
        return Flow.row().coverChildren().childPadding(3);
    }

    protected static IWidget label(String key) {
        return Text.lang(key).asWidget();
    }

    protected final ButtonWidget<?> button(String key, int width, Runnable server) {
        return new ButtonWidget<>().size(width, ROW).background(GTGuiTextures.BUTTON).overlay(Text.lang(key))
                .syncHandler(new InteractionSyncHandler().setOnMousePressed(mouse -> {
                    if (!isRemote()) {
                        server.run();
                    }
                }));
    }

    protected static TextFieldWidget number(int width, int min, int max, IntSupplier get, IntConsumer set) {
        TextFieldWidget field = new TextFieldWidget();
        field.size(width, ROW).setNumbers(min, max);
        field.value(new IntSyncValue(get, v -> set.accept(Math.clamp(v, min, max))).allowC2S());
        return field;
    }

    protected static TextFieldWidget text(int width, Supplier<String> get, Consumer<String> set) {
        TextFieldWidget field = new TextFieldWidget();
        field.size(width, ROW);
        field.value(new StringSyncValue(get, set).allowC2S());
        return field;
    }
}

package com.norwood.wfcore.gunworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;

import com.gregtechceu.gtceu.api.GTValues;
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
import com.gregtechceu.gtceu.utils.GTUtil;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.machine.ControllerFront;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;
import com.wf.wflib.magazine.api.LoadPreset;
import com.wf.wflib.magazine.api.MagContents;
import com.wf.wflib.magazine.api.MagFill;
import com.wf.wflib.magazine.api.Magazine;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.BooleanSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import org.jetbrains.annotations.Nullable;

/** Fills any wflib magazine from loose rounds, one kind at a time. */
public class MagazinePackerMachine extends MultiblockControllerMachine implements IMuiMachine {

    public enum Status {

        NO_MAGAZINE,
        NO_ROUNDS,
        NO_POWER,
        OUTPUT_FULL,
        PACKING;

        public String key() {
            return "wfcore.packer." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** Along the front's clockwise, then up, then front to back. */
    public static final String[][] SLICES = {
            { "NNSNN", "     ", "     " },
            { "NNNNN", "MT T ", "   T " },
    };
    public static final int COLUMN = 2;
    public static final int MONITOR_SIDE = -2, MONITOR_UP = 1, MONITOR_BACK = 1;
    /** Ticks to bring the next magazine under the head. */
    public static final int SWAP = 10;
    /** From here on a belt box: loaded in the belt lane. */
    public static final int BELT = 100;
    private static final float ROUNDS_PER_TICK = 1.5F;
    private static final int IDLE_CHECK = 10, SHOW_EVERY = 4;

    @SaveField
    private final NotifiableItemStackHandler clamp;
    @SyncToClient
    private ItemStack loading = ItemStack.EMPTY;
    @SyncToClient
    private int status;
    /** Magazines finished; the last one is drawn leaving. */
    @SaveField
    @SyncToClient
    private int packed;
    @SyncToClient
    private ItemStack last = ItemStack.EMPTY;
    /** Magazines waiting in the buses, and what the next one is. */
    @SyncToClient
    private int waiting;
    @SyncToClient
    private ItemStack next = ItemStack.EMPTY;
    @SaveField
    private int swap;

    private float credit;
    private EnergyContainerList energy = new EnergyContainerList(List.of());
    @Nullable
    private CombinedInvWrapper in, out;
    @Nullable
    private TickableSubscription ticking;
    private boolean masked;
    private int seen = -1;
    private MagazineLane lane = new MagazineLane(SWAP);
    private long moved;

    public MagazinePackerMachine(BlockEntityCreationInfo info) {
        super(info);
        clamp = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.NONE));
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<IEnergyContainer> hatches = new ArrayList<>();
        List<IItemHandlerModifiable> from = new ArrayList<>(), to = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                boolean input = handlers.isValid(IO.IN);
                if (input) {
                    handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                            .map(IEnergyContainer.class::cast).forEach(hatches::add);
                }
                handlers.getCapability(ItemRecipeCapability.CAP).stream().filter(NotifiableItemStackHandler.class::isInstance)
                        .map(bus -> ((NotifiableItemStackHandler) bus).storage).forEach((input ? from : to)::add);
            }
        }
        energy = new EnergyContainerList(hatches);
        in = new CombinedInvWrapper(from.toArray(IItemHandlerModifiable[]::new));
        out = new CombinedInvWrapper(to.toArray(IItemHandlerModifiable[]::new));
        if (!isRemote()) {
            show(clamp.getStackInSlot(0));
            ticking = subscribeServerTick(ticking, this::tick);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        in = null;
        out = null;
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
        if (!isRemote()) {
            setStatus(Status.NO_MAGAZINE);
        }
    }

    //////////////////// work ////////////////////

    private void tick() {
        ItemStack held = clamp.getStackInSlot(0);
        if (held.isEmpty()) {
            if (getOffsetTimer() % IDLE_CHECK == 0 || getStatus() == Status.PACKING) {
                setStatus(fetch());
            }
            return;
        }
        MagContents contents = MagFill.contents(held);
        int free = contents.free(MagFill.magazine(held).perLink());
        if (swap == 0 && free == 0) {
            setStatus(store(held));
            return;
        }
        int tier = Math.max(GTValues.LV, GTUtil.getTierByVoltage(energy.getInputVoltage()));
        ResourceLocation round = swap > 0 ? null : roundFor(held, contents);
        if (swap == 0 && round == null) {
            setStatus(Status.NO_ROUNDS);
            return;
        }
        if (energy.getEnergyStored() < GTValues.VA[tier]) {
            setStatus(Status.NO_POWER);
            return;
        }
        energy.removeEnergy(GTValues.VA[tier]);
        setStatus(Status.PACKING);
        if (swap > 0) {
            swap--;
            return;
        }
        credit += ROUNDS_PER_TICK * (1 << tier - GTValues.LV);
        int most = (int) credit;
        credit -= most;
        ItemStack filled = held.copy();
        MagFill.fill(new BusRounds(in, most), filled, LoadPreset.of(round));
        clamp.setStackInSlot(0, filled);
        if (getOffsetTimer() % SHOW_EVERY == 0) {
            show(filled);
        }
    }

    /** Goes on with the kind on top while there is any. */
    @Nullable
    private ResourceLocation roundFor(ItemStack mag, MagContents contents) {
        BusRounds rounds = new BusRounds(in, 1);
        if (!contents.runs().isEmpty()) {
            ResourceLocation top = contents.runs().getLast().round();
            if (rounds.count(top) > 0) {
                return top;
            }
        }
        return rounds.first(MagFill.magazine(mag)::accepts);
    }

    private Status fetch() {
        int count = 0;
        for (int slot = 0; slot < in.getSlots(); slot++) {
            if (in.getStackInSlot(slot).getItem() instanceof Magazine) {
                count += in.getStackInSlot(slot).getCount();
            }
        }
        int chosen = choose();
        ItemStack taken = chosen < 0 ? ItemStack.EMPTY : in.extractItem(chosen, 1, false);
        int after = taken.isEmpty() ? -1 : choose();
        wait(count - taken.getCount(), after < 0 ? taken : in.getStackInSlot(after));
        if (taken.isEmpty()) {
            return count == 0 ? Status.NO_MAGAZINE : Status.NO_ROUNDS;
        }
        clamp.setStackInSlot(0, taken);
        swap = SWAP;
        show(taken);
        return Status.PACKING;
    }

    /** First slot with a magazine there are rounds for. */
    private int choose() {
        for (int slot = 0; slot < in.getSlots(); slot++) {
            ItemStack stack = in.getStackInSlot(slot);
            if (stack.getItem() instanceof Magazine mag) {
                MagContents contents = MagFill.contents(stack);
                if (contents.free(mag.perLink()) == 0 || roundFor(stack, contents) != null) {
                    return slot;
                }
            }
        }
        return -1;
    }

    private Status store(ItemStack mag) {
        if (!ItemHandlerHelper.insertItem(out, mag, true).isEmpty()) {
            show(mag);
            return Status.OUTPUT_FULL;
        }
        ItemHandlerHelper.insertItem(out, mag.copy(), false);
        last = mag.copy();
        packed++;
        clamp.setStackInSlot(0, ItemStack.EMPTY);
        syncDataHolder.markClientSyncFieldDirty("last");
        syncDataHolder.markClientSyncFieldDirty("packed");
        show(ItemStack.EMPTY);
        return fetch();
    }

    private void show(ItemStack stack) {
        loading = stack.copy();
        syncDataHolder.markClientSyncFieldDirty("loading");
    }

    private void wait(int count, ItemStack like) {
        if (waiting != count) {
            waiting = count;
            syncDataHolder.markClientSyncFieldDirty("waiting");
        }
        if (!like.isEmpty() && like.getItem() != next.getItem()) {
            next = like.copyWithCount(1);
            syncDataHolder.markClientSyncFieldDirty("next");
        }
    }

    private void setStatus(Status now) {
        if (status != now.ordinal()) {
            status = now.ordinal();
            ControllerFront.show(this, now == Status.PACKING, now != Status.PACKING && now != Status.NO_MAGAZINE);
            syncDataHolder.markClientSyncFieldDirty("status");
        }
    }

    public Status getStatus() {
        return Status.values()[status];
    }

    /** Under the head; empty between magazines. */
    public ItemStack getLoading() {
        return loading;
    }

    public ItemStack getLast() {
        return last;
    }

    public int getWaiting() {
        return waiting;
    }

    public int getPacked() {
        return packed;
    }

    //////////////////// client ////////////////////

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (isFormed()) {
            lane.tick(loading, isBox(loading.isEmpty() ? last : loading), last, seen >= 0 && seen != packed, next, isBox(next) ? 0 : waiting,
                    getStatus() != Status.NO_ROUNDS, getStatus() == Status.PACKING);
        } else {
            lane = new MagazineLane(SWAP);
        }
        if (seen != packed) {
            moved = seen < 0 ? Long.MIN_VALUE / 2 : getLevel().getGameTime();
            seen = packed;
        }
        if (masked != isFormed()) {
            masked = isFormed();
            if (masked) {
                RenderMaskManager.requestMask(getBlockPos(), this::getHiddenBlocks);
            } else {
                RenderMaskManager.requestUnmask(getBlockPos());
            }
        }
        MotorLoop.keep(this, WFSounds.PACKER_RUN.get(), 1, 1, 1, () -> getStatus() == Status.PACKING && !loading.isEmpty() && getAdvance(0) >= 1 ? 1 : 0);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    public MagazineLane getLane() {
        return lane;
    }

    public static boolean isBox(ItemStack stack) {
        return !stack.isEmpty() && MagFill.contents(stack).capacity(MagFill.magazine(stack).perLink()) >= BELT;
    }

    /** 0 = a magazine was just finished, 1 = the next one is in place. */
    public float getAdvance(float partialTick) {
        return Math.clamp((getLevel().getGameTime() - moved + partialTick) / SWAP, 0, 1);
    }

    /** Under the model: solid, not drawn. */
    public List<BlockPos> getHiddenBlocks() {
        List<BlockPos> hidden = new ArrayList<>();
        for (int back = 0; back < SLICES.length; back++) {
            for (int y = 0; y < SLICES[back].length; y++) {
                for (int x = 0; x < SLICES[back][y].length(); x++) {
                    if (SLICES[back][y].charAt(x) == 'T') {
                        hidden.add(cell(x - COLUMN, y, back));
                    }
                }
            }
        }
        return hidden;
    }

    public BlockPos cell(int side, int up, int back) {
        return getBlockPos().relative(getFrontFacing().getClockWise(), side).above(up).relative(getFrontFacing().getOpposite(), back);
    }

    //////////////////// screen ////////////////////

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).margin(4, 2));
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = new ArrayList<>(super.getWidgetsForDisplay(syncManager));
        BooleanSyncValue formed = syncManager.getOrCreateSyncHandler("isFormed", BooleanSyncValue.class, () -> new BooleanSyncValue(this::isFormed));
        widgets.add(WFMuiWidgets.unformedWarning(this, syncManager));
        widgets.add(WFMuiWidgets.formedLine(formed::getBoolValue, () -> Component.translatable(getStatus().key())
                .withStyle(getStatus() == Status.PACKING ? ChatFormatting.GREEN : ChatFormatting.GOLD)));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getBoolValue() && !loading.isEmpty(), () -> loading.isEmpty() ? Component.empty() :
                Component.translatable("wfcore.packer.loading", loading.getHoverName(), MagFill.contents(loading).total(),
                        MagFill.contents(loading).capacity(MagFill.magazine(loading).perLink())).withStyle(ChatFormatting.WHITE)));
        widgets.add(WFMuiWidgets.formedLine(formed::getBoolValue, () -> Component.translatable("wfcore.packer.waiting", waiting).withStyle(ChatFormatting.GRAY)));
        widgets.add(WFMuiWidgets.formedLine(formed::getBoolValue, () -> Component.translatable("wfcore.packer.packed", packed).withStyle(ChatFormatting.GRAY)));
        return widgets;
    }
}

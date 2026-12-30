package com.norwood.wfcore.power.rtg;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeHandlerList;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import org.jetbrains.annotations.Nullable;

/**
 * Multiblock energy input fed by radioisotope pellets: one amp of its tier at most, no cable connection, a buffer of
 * a few ticks.
 */
public class RtgHatchMachine extends TieredPartMachine implements IMuiMachine {

    /** Lets automation take out only what is used up. */
    private static final class PelletSlots extends NotifiableItemStackHandler {

        PelletSlots(int slots) {
            super(slots, IO.NONE, IO.BOTH);
            setFilter(stack -> stack.getItem() instanceof RtgPelletItem);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return getStackInSlot(slot).getItem() instanceof RtgPelletItem ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }
    }

    @SaveField
    public final NotifiableEnergyContainer energyContainer;
    @SaveField
    @SyncToClient
    public final NotifiableItemStackHandler pellets;
    /** Loaded ticks not yet written to the pellets. */
    @SaveField
    private int decayClock;

    @SyncToClient
    private int output;
    /** Until the next pellet is spent; 0 = none loaded. */
    @SyncToClient
    private int secondsLeft;

    @Nullable
    private TickableSubscription tick;
    @Nullable
    private RecipeHandlerList energyHandlers;

    public RtgHatchMachine(BlockEntityCreationInfo info, int tier, int slots) {
        super(info, tier);
        long voltage = GTValues.V[tier];
        energyContainer = attachTrait(NotifiableEnergyContainer.receiverContainer(voltage * RtgContent.BUFFER_TICKS.asInt(), voltage, 1));
        energyContainer.setSideInputCondition(side -> false);
        energyContainer.setCapabilityValidator(side -> false);
        pellets = attachTrait(new PelletSlots(slots));
        pellets.addChangedListener(this::refresh);
    }

    public int slots() {
        return pellets.getSlots();
    }

    public int getOutput() {
        return output;
    }

    public int getSecondsLeft() {
        return secondsLeft;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        refresh();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (getLevel() instanceof ServerLevel level) RtgSignatures.remove(level, getBlockPos());
    }

    private void refresh() {
        if (!(getLevel() instanceof ServerLevel level)) return;
        double power = 0;
        long next = Long.MAX_VALUE;
        for (int slot = 0; slot < pellets.getSlots(); slot++) {
            ItemStack stack = pellets.getStackInSlot(slot);
            if (!(stack.getItem() instanceof RtgPelletItem)) continue;
            power += RtgPelletItem.power(stack);
            next = Math.min(next, RtgPelletItem.ticksLeft(stack));
        }
        int now = (int) RtgMath.output(power, GTValues.V[getTier()]);
        int left = next == Long.MAX_VALUE ? 0 : (int) Math.ceilDiv(next, 20);
        if (now != output) {
            output = now;
            syncDataHolder.markClientSyncFieldDirty("output");
        }
        if (left != secondsLeft) {
            secondsLeft = left;
            syncDataHolder.markClientSyncFieldDirty("secondsLeft");
        }
        if (next == Long.MAX_VALUE) {
            RtgSignatures.remove(level, getBlockPos());
            if (tick != null) tick.unsubscribe();
            tick = null;
        } else {
            RtgSignatures.put(level, getBlockPos(), (float) (power * RtgContent.HEAT_PER_EU.get()));
            tick = subscribeServerTick(tick, this::run);
        }
    }

    private void run() {
        if (output > 0) energyContainer.changeEnergy(output);
        if (++decayClock >= RtgContent.DECAY_STEP.asInt()) {
            int elapsed = decayClock;
            decayClock = 0;
            decay(elapsed);
        }
    }

    private void decay(int ticks) {
        for (int slot = 0; slot < pellets.getSlots(); slot++) {
            ItemStack stack = pellets.getStackInSlot(slot);
            if (!(stack.getItem() instanceof RtgPelletItem)) continue;
            long used = (long) RtgPelletItem.used(stack) + ticks;
            ItemStack next;
            if (used >= RtgPelletItem.life(stack)) {
                next = RtgContent.SPENT_PELLET.asStack();
            } else {
                next = stack.copy();
                next.set(RtgContent.USED_TICKS, (int) used);
            }
            pellets.setStackInSlot(slot, next);
        }
    }

    @Override
    protected RecipeHandlerList getHandlerList() {
        if (energyHandlers == null) energyHandlers = RecipeHandlerList.of(IO.IN, getPaintingColor(), energyContainer);
        return energyHandlers;
    }

    @Override
    public boolean canShared(MultiblockControllerMachine controller, String substructureName) {
        return false;
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(RtgDesk.WIDTH, RtgDesk.HEIGHT).margin(4, 2).child(RtgDesk.build(this, syncManager)));
    }
}

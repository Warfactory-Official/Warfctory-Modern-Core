package com.norwood.wfcore.glyphid;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import com.wf.wflib.colony.api.GlyphidEggs;
import org.jetbrains.annotations.Nullable;

/** Stops the clocks of the eggs in it while it has power. Without, they warm up and hatch. */
public class ColdCrateMachine extends TieredEnergyMachine implements IMuiMachine {

    private static final int COLUMNS = 9, ROWS = 3, PERIOD = 20;
    private static final double REACH = 24;

    @SaveField
    final NotifiableItemStackHandler eggs;
    @SyncToClient
    private boolean cold;
    private boolean unpaid;
    @Nullable
    private TickableSubscription tick;

    public ColdCrateMachine(BlockEntityCreationInfo info, int tier) {
        super(info, tier, false);
        eggs = attachTrait(new NotifiableItemStackHandler(COLUMNS * ROWS, IO.NONE, IO.BOTH).setFilter(GlyphidEggs::is));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) tick = subscribeServerTick(tick, this::run);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tick == null) return;
        tick.unsubscribe();
        tick = null;
    }

    private void run() {
        long draw = GlyphidContent.CRATE_EU.asInt();
        if (energyContainer.getEnergyStored() < draw) unpaid = true;
        else energyContainer.changeEnergy(-draw);
        if (getOffsetTimer() % PERIOD != 0 || !(getLevel() instanceof ServerLevel level)) return;
        if (cold == unpaid) {
            cold = !unpaid;
            syncDataHolder.markClientSyncFieldDirty("cold");
            setRenderState(getRenderState().setValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS, cold ? RecipeLogic.Status.WORKING : RecipeLogic.Status.IDLE));
        }
        unpaid = false;
        long now = level.getGameTime();
        for (int slot = 0; slot < eggs.getSlots(); slot++) {
            ItemStack stack = eggs.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (GlyphidEggs.isCold(stack) != cold) {
                ItemStack next = stack.copy();
                if (cold) GlyphidEggs.chill(next, now);
                else GlyphidEggs.warm(next, now);
                eggs.storage.setStackInSlot(slot, next);
            } else if (!cold && GlyphidEggs.left(stack, now) <= 0 && level.getDifficulty() != Difficulty.PEACEFUL) {
                eggs.storage.setStackInSlot(slot, ItemStack.EMPTY);
                BlockPos front = getBlockPos().relative(getFrontFacing());
                for (int i = 0; i < stack.getCount(); i++) {
                    GlyphidEggs.hatch(level, front, GlyphidEggs.caste(stack), level.getNearestPlayer(front.getX(), front.getY(), front.getZ(), REACH, true));
                }
            }
        }
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        for (int slot = 0; slot < eggs.getSlots(); slot++) Block.popResource(getLevel(), getBlockPos(), eggs.getStackInSlot(slot));
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        SlotGroup group = new SlotGroup("eggs", COLUMNS, true);
        syncManager.registerSlotGroup(group);
        ParentWidget<?> grid = new ParentWidget<>().size(COLUMNS * 18, ROWS * 18 + 12).margin(4, 2);
        for (int i = 0; i < eggs.getSlots(); i++) {
            grid.child(new ItemSlot().slot(new ModularSlot(eggs.storage, i).filter(GlyphidEggs::is).slotGroup(group)).pos(i % COLUMNS * 18, i / COLUMNS * 18));
        }
        mainWidget.child(grid.child(Text.dynamic(() -> Component.translatable(cold ? "wfcore.glyphid.crate.cold" : "wfcore.glyphid.crate.warm").withStyle(cold ? ChatFormatting.AQUA : ChatFormatting.RED)).asWidget().pos(0, ROWS * 18 + 3)));
    }
}

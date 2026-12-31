package com.norwood.wfcore.gunworks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.mui.WFMuiWidgets;

import brachy.modularui.api.widget.IWidget;

import org.jetbrains.annotations.Nullable;

/** Recipe multiblock with a model of its own: job clock on the client, blocks under the model hidden. */
public abstract class GunworksMachine extends WorkableElectricMultiblockMachine {

    @SaveField
    @SyncToClient
    private ItemStack making = ItemStack.EMPTY;
    /** Job ticks done when the job last started, stopped or jumped, and when that was. */
    @SyncToClient
    private int from;
    @SyncToClient
    private long since;
    @SyncToClient
    private int length = 1;
    @SyncToClient
    private boolean running;

    @Nullable
    private MaintenanceHatchPartMachine maintenance;
    @Nullable
    private TickableSubscription ticking;
    private boolean masked, heard;

    protected GunworksMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** Along the front's clockwise, then up, then front to back. */
    protected abstract String[][] slices();

    /** Column of the controller. */
    protected abstract int column();

    //////////////////// work ////////////////////

    protected static ItemStack madeBy(GTRecipe recipe) {
        for (Content content : recipe.getOutputContents(ItemRecipeCapability.CAP)) {
            ItemStack[] items = ((SizedIngredient) content.content()).getItems();
            if (items.length > 0) {
                return items[0];
            }
        }
        return ItemStack.EMPTY;
    }

    protected int problems() {
        return maintenance == null ? 0 : maintenance.getNumMaintenanceProblems();
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        maintenance = null;
        for (MultiblockPartMachine part : getParts()) {
            if (part instanceof MaintenanceHatchPartMachine hatch) {
                maintenance = hatch;
            }
        }
        ticking = subscribeServerTick(ticking, this::track);
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        maintenance = null;
        if (ticking != null) {
            ticking.unsubscribe();
            ticking = null;
        }
        if (!isRemote()) {
            track();
        }
    }

    @Override
    public boolean beforeWorking(@Nullable GTRecipe recipe) {
        if (!super.beforeWorking(recipe)) {
            return false;
        }
        if (recipe != null) {
            making = madeBy(recipe).copy();
            syncDataHolder.markClientSyncFieldDirty("making");
        }
        return true;
    }

    /** {@code RecipeLogic} progress is not synced in the shipped GregTech build. */
    protected void track() {
        int done = getRecipeLogic().getProgress(), total = Math.max(1, getRecipeLogic().getDuration());
        boolean works = isFormed() && getRecipeLogic().isWorking();
        long now = getLevel().getGameTime();
        if (works != running || total != length || Math.abs(done - (running ? from + now - since : from)) > 1) {
            running = works;
            length = total;
            from = done;
            since = now;
            for (String field : new String[] { "running", "length", "from", "since" }) {
                syncDataHolder.markClientSyncFieldDirty(field);
            }
        }
    }

    /** Of the job in work; empty before the first. */
    public ItemStack getMaking() {
        return making;
    }

    public boolean isRunning() {
        return running;
    }

    /** 0 .. 1 of the job, both sides. */
    public float getJob(float partialTick) {
        return Mth.clamp(getJobTicks(partialTick) / length, 0, 1);
    }

    public float getJobTicks(float partialTick) {
        return from + (running ? getLevel().getGameTime() - since + partialTick : 0);
    }

    public int getJobLength() {
        return length;
    }

    //////////////////// client ////////////////////

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (masked != isFormed()) {
            masked = isFormed();
            if (masked) {
                RenderMaskManager.requestMask(getBlockPos(), this::getHiddenBlocks);
            } else {
                RenderMaskManager.requestUnmask(getBlockPos());
            }
        }
        if (heard) {
            hear();
        } else {
            heard = true;
        }
        remember();
    }

    /** One-shot sounds, against what {@link #remember} kept the tick before. */
    @OnlyIn(Dist.CLIENT)
    protected void hear() {}

    @OnlyIn(Dist.CLIENT)
    protected void remember() {}

    @OnlyIn(Dist.CLIENT)
    protected void play(SoundEvent sound, int up, int back, float pitch) {
        getLevel().playLocalSound(cell(0, up, back), sound, SoundSource.BLOCKS, 1, pitch, false);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    /** Under the model: solid, not drawn. */
    public List<BlockPos> getHiddenBlocks() {
        List<BlockPos> hidden = new ArrayList<>();
        String[][] slices = slices();
        for (int back = 0; back < slices.length; back++) {
            for (int y = 0; y < slices[back].length; y++) {
                for (int x = 0; x < slices[back][y].length(); x++) {
                    char c = slices[back][y].charAt(x);
                    if (c == 'T' || c == 'F') {
                        hidden.add(cell(x - column(), y, back));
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

    protected static int percent(float share) {
        return Math.round(share * 100);
    }

    protected static IWidget line(BooleanSupplier shown, Supplier<Component> text) {
        return WFMuiWidgets.conditionalLine(shown, () -> shown.getAsBoolean() ? text.get() : Component.empty());
    }
}

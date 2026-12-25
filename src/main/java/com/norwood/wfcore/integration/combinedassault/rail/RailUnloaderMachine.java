package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.wf.combinedassault.rail.station.Unloading;

/** Grabs items out of the wagon below into the output buses; the trips are {@link Unloading}. */
public class RailUnloaderMachine extends RailStationMachine implements Unloading.Machine {

    static final String[][] SLICES = {
            {"S     S   ", "F     F   ", "F     F   ", "F     F   ", "F     F   ", "F     F   ", "F     F   ", "SSSSSSS   ", "          ", "          "},
            {"          ", "          ", "          ", "          ", "          ", "          ", "F     F   ", "S     S   ", "          ", "          "},
            {"          ", "          ", "          ", "          ", "          ", "          ", "          ", "S     S   ", "          ", "          "},
            {"       BBS", "       BBF", "       BBF", "       BBF", "         F", "         F", "         F", "S     S  F", "SSSSSSSSSS", "          "},
            {"       BBG", "       BBC", "          ", "          ", "          ", "          ", "          ", "S  P      ", "   G      ", "   T      "},
            {"       BBS", "       BBF", "       BBF", "       BBF", "         F", "         F", "         F", "S     S  F", "SSSSSSSSSS", "          "},
            {"          ", "          ", "          ", "          ", "          ", "          ", "          ", "S     S   ", "          ", "          "},
            {"          ", "          ", "          ", "          ", "          ", "          ", "F     F   ", "S     S   ", "          ", "          "},
            {"S     S   ", "F     F   ", "F     F   ", "F     F   ", "F     F   ", "F     F   ", "F     F   ", "SSSSSSS   ", "          ", "          "}
    };
    /** Items per trip at LV, doubled per tier. */
    private static final int LV_LOAD = 512;
    private static final int SPEED = 2;
    private static final int TRIP_TICKS = Unloading.TRIP / SPEED;

    @SaveField
    private final Unloading unloading = new Unloading();

    public RailUnloaderMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "GPBT", IO.OUT);
    }

    @Override
    public Unloading unloading() {
        return unloading;
    }

    @Override
    protected void work(int tier) {
        powered = stored(tier, 1);
        unloading.tick(getLevel(), middle(), items, powered ? SPEED : 0, LV_LOAD << (tier - GTValues.LV));
        if (unloading.moving()) {
            spend(tier, 1);
        }
        if (!unloading.idle()) {
            setChanged();
        }
        moved = unloading.moved() * 20 / TRIP_TICKS;
    }

    /** Also on unload: the load stays in the grab until the structure is back. */
    @Override
    protected void stop() {}

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        for (ItemStack stack : unloading.empty()) {
            Block.popResource(getLevel(), getBlockPos(), stack);
        }
    }

    @Override
    protected boolean takeChanged() {
        return unloading.takeChanged();
    }

    @Override
    protected CompoundTag show() {
        return unloading.save(getLevel().registryAccess());
    }

    @Override
    protected void show(CompoundTag tag) {
        unloading.load(tag, getLevel().registryAccess());
    }

    @Override
    protected void tickModel() {
        unloading.tickClient();
    }
}

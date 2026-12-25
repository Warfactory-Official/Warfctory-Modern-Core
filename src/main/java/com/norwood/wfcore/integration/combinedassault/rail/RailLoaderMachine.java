package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.nbt.CompoundTag;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.wf.combinedassault.rail.station.Loading;

/** Items from the input buses into the wagon standing under the chute; the pour itself is {@link Loading}. */
public class RailLoaderMachine extends RailStationMachine implements Loading.Machine {

    static final String[][] SLICES = {
            {"S     S", "F     F", "F     F", "F     F", "F     F", "F     F", "F     F", "SSSSSSS", "       ", "BBBBBB ", "BBBBBB "},
            {"S     S", "      G", "       ", "F     F", "       ", "       ", "F     F", "SSGGGSS", "  BBB  ", "B    B ", "B    B "},
            {"S     S", "      G", "      P", "F     P", "      P", "      P", "F     P", "SSGPGSP", "  B B P", "B    BP", "B    BP"},
            {"S     S", "      S", "      C", "F     F", "       ", "       ", "F     F", "SSGGGSS", "  BBB  ", "B    B ", "B    B "},
            {"S     S", "F     F", "F     F", "F     F", "F     F", "F     F", "F     F", "SSSSSSS", "       ", "BBBBBB ", "BBBBBB "}
    };
    /** Items per {@link Loading#INTERVAL} at LV, doubled per tier. */
    private static final int LV_BATCH = 64;

    private final Loading loading = new Loading();

    public RailLoaderMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "GPB", IO.IN);
    }

    @Override
    public Loading loading() {
        return loading;
    }

    @Override
    protected void work(int tier) {
        loading.tick(getLevel(), middle());
        if (getOffsetTimer() % Loading.INTERVAL != 0) {
            return;
        }
        powered = stored(tier, Loading.INTERVAL);
        if (!powered) {
            moved = 0;
            loading.shut();
            return;
        }
        int items = loading.work(getLevel(), middle(), this.items, LV_BATCH << (tier - GTValues.LV));
        if (items > 0) {
            spend(tier, Loading.INTERVAL);
        }
        moved = items * 20 / Loading.INTERVAL;
    }

    @Override
    protected void stop() {
        loading.shut();
    }

    @Override
    protected boolean takeChanged() {
        return loading.takeChanged();
    }

    @Override
    protected CompoundTag show() {
        return loading.save(getLevel().registryAccess());
    }

    @Override
    protected void show(CompoundTag tag) {
        loading.load(tag, getLevel().registryAccess());
    }

    @Override
    protected void tickModel() {
        loading.tick(getLevel(), middle());
    }
}
